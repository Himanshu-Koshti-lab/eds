package dev.eds;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import dev.eds.auth.Role;
import dev.eds.auth.UserStore;
import dev.eds.card.TestCards;
import dev.eds.web.HttpProblem;
import dev.eds.generator.EventFactory;
import dev.eds.generator.Scenario;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Events through a real single-broker Kafka into PostgreSQL (both in Docker), read back over the HTTP API. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class EdsIntegrationTest {

	@Container
	static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.2.0");

	/** The same PostgreSQL major version PGaas runs (CloudNativePG, 17); Flyway builds the schema. */
	@Container
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

	static final String ADMIN_PASSWORD = "admin-test-password";
	static final String VIEWER_PASSWORD = "viewer-test-password";

	@DynamicPropertySource
	static void props(DynamicPropertyRegistry r) {
		r.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
		r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
		r.add("spring.datasource.username", POSTGRES::getUsername);
		r.add("spring.datasource.password", POSTGRES::getPassword);
		r.add("eds.topic.replication-factor", () -> "1");
		r.add("eds.auth.admin-password", () -> ADMIN_PASSWORD);
		r.add("eds.auth.viewer-password", () -> VIEWER_PASSWORD);
	}

	@LocalServerPort
	int port;

	@Autowired
	JsonMapper json;

	@Autowired
	KafkaTemplate<String, String> kafka;

	@Autowired
	UserStore users;

	private ApiClient admin;

	@Test
	void heimdallAccountsGetALoginWithoutAPassword() {
		String name = users.heimdallSignIn("sub-rhea", "Rhea.Winter@admin.com", "rhea", Role.admin);
		assertThat(name).isEqualTo("rhea.winter@admin.com");
		assertThat(users.isHeimdall(name)).isTrue();
		assertThat(users.verify(name, "!")).isEmpty(); // no password matches, not even the marker
		assertThatThrownBy(() -> users.setPassword(name, "a-long-enough-password")).isInstanceOf(HttpProblem.class);
		// The role follows the lists at every sign-in; the name stays.
		assertThat(users.heimdallSignIn("sub-rhea", "other@admin.com", null, Role.viewer)).isEqualTo(name);
		assertThat(users.role(name)).contains(Role.viewer);
		// A password login keeps its name.
		assertThatThrownBy(() -> users.heimdallSignIn("sub-x", "admin", null, Role.viewer)).isInstanceOf(HttpProblem.class);
		users.forgetHeimdall("sub-rhea");
		assertThat(users.exists(name)).isFalse();
	}

	private JsonNode get(String path) throws Exception {
		var res = admin.get(path);
		assertThat(res.status()).as(path + " → " + res.body()).isEqualTo(200);
		return res.body();
	}

	private int post(String path) throws Exception {
		return admin.post(path, null).status();
	}

	@Test
	void validatesEventsAndCountsReasons() throws Exception {
		admin = new ApiClient(port, json);
		assertThat(admin.login("admin", ADMIN_PASSWORD).status()).isEqualTo(200);
		assertThat(get("/api/cards").size()).isEqualTo(TestCards.ALL.size());

		var card = TestCards.ALL.getFirst();
		String good = """
				{"eventId":"it-1","cardNumber":"%s","expiry":"%s","amount":100,"currency":"INR","merchant":"Shop"}"""
			.formatted(card.number(), card.printedExpiry());
		kafka.send("card-swipes", "k1", good);
		kafka.send("card-swipes", "k1", good); // same eventId again
		kafka.send("card-swipes", "k2", "{broken");
		// Every kind of rejection, built as Hawkeye's Generate Events builds them.
		var events = new EventFactory(json, java.time.Clock.systemUTC());
		for (Scenario s : Scenario.values()) {
			if (s != Scenario.VALID && s != Scenario.DUPLICATE_EVENT) {
				var e = events.build(s);
				kafka.send("card-swipes", e.key(), e.value());
			}
		}

		await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(get("/api/stats?minutes=0").get("total").asLong()).isEqualTo(14));
		JsonNode stats = get("/api/stats?minutes=0");
		assertThat(stats.get("approved").asLong()).isEqualTo(1);
		assertThat(stats.get("rejected").asLong()).isEqualTo(13);
		var reasons = new java.util.HashMap<String, Long>();
		stats.get("reasons").forEach(r -> reasons.put(r.get("reason").asString(), r.get("count").asLong()));
		assertThat(reasons).containsEntry("MALFORMED_EVENT", 2L)
			.containsEntry("DUPLICATE_EVENT", 1L)
			.containsEntry("CARD_BLOCKED", 1L)
			.containsEntry("CARD_EXPIRED", 1L)
			.containsEntry("LIMIT_EXCEEDED", 1L)
			.hasSize(12);

		JsonNode rejected = get("/api/swipes?outcome=REJECTED&reason=DUPLICATE_EVENT");
		assertThat(rejected.size()).isEqualTo(1);
		assertThat(rejected.get(0).get("eventId").asString()).isEqualTo("it-1");
		// No full card number anywhere in the API.
		assertThat(get("/api/swipes?limit=500").toString()).doesNotContain(card.number());

		JsonNode timeline = get("/api/stats/timeline?minutes=60");
		long sum = 0;
		for (JsonNode b : timeline.get("buckets")) {
			sum += b.get("approved").asLong() + b.get("rejected").asLong();
		}
		assertThat(sum).isEqualTo(14);

		await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(get("/api/consumer").get("lag").asLong()).isZero());
	}

	@Test
	void signInAndRoles() throws Exception {
		var anonymous = new ApiClient(port, json);
		assertThat(anonymous.get("/api/stats").status()).isEqualTo(401);
		assertThat(anonymous.get("/actuator/health").status()).isEqualTo(200);
		assertThat(anonymous.login("admin", "wrong-password-here").status()).isEqualTo(401);
		// Plain-text passwords are refused.
		assertThat(anonymous.post("/api/auth/login", java.util.Map.of("username", "admin", "password", ADMIN_PASSWORD)).status())
			.isEqualTo(400);

		var viewer = new ApiClient(port, json);
		var me = viewer.login("viewer", VIEWER_PASSWORD);
		assertThat(me.status()).isEqualTo(200);
		assertThat(me.body().get("role").asString()).isEqualTo("viewer");
		assertThat(viewer.get("/api/stats").status()).isEqualTo(200);
		assertThat(viewer.get("/api/cards").status()).isEqualTo(200);
		assertThat(viewer.patch("/api/cards/1", java.util.Map.of("status", "BLOCKED")).status()).isEqualTo(403);
		assertThat(viewer.post("/api/consumer/pause", null).status()).isEqualTo(403);
		assertThat(viewer.get("/api/users").status()).isEqualTo(403);

		var a = new ApiClient(port, json);
		assertThat(a.login("admin", ADMIN_PASSWORD).status()).isEqualTo(200);
		assertThat(a.get("/api/users").body().size()).isEqualTo(2);
		// A change without the CSRF header is refused even when signed in.
		var noCsrf = java.net.http.HttpClient.newBuilder().cookieHandler(new java.net.CookieManager()).build();
		assertThat(noCsrf.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://localhost:" + port + "/api/consumer/pause"))
			.POST(java.net.http.HttpRequest.BodyPublishers.noBody()).build(), java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode())
			.isIn(401, 403);
		// The last admin cannot be demoted.
		assertThat(a.change("PUT", "/api/users/admin/role", java.util.Map.of("role", "viewer")).status()).isEqualTo(409);

		// Add a login, sign in with it, delete it: its session ends.
		assertThat(a.createUser("ops.viewer", "ops-viewer-password", "viewer").status()).isEqualTo(201);
		var ops = new ApiClient(port, json);
		assertThat(ops.login("ops.viewer", "ops-viewer-password").status()).isEqualTo(200);
		assertThat(ops.changePassword("ops-viewer-password", "ops-viewer-password-2").status()).isEqualTo(204);
		assertThat(ops.get("/api/auth/me").status()).isEqualTo(200);
		assertThat(new ApiClient(port, json).login("ops.viewer", "ops-viewer-password-2").status()).isEqualTo(200);
		assertThat(a.change("DELETE", "/api/users/ops.viewer", null).status()).isEqualTo(204);
		assertThat(ops.get("/api/auth/me").status()).isEqualTo(401);

		assertThat(viewer.post("/api/auth/logout", null).status()).isEqualTo(204);
		assertThat(viewer.get("/api/stats").status()).isEqualTo(401);
	}
}
