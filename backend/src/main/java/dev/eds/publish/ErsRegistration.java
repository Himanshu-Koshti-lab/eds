package dev.eds.publish;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import dev.eds.config.EdsProperties;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * EDS's producer registration in ERS: whether EDS may publish approved swipes, and where. ERS is asked at start-up
 * and every checkSeconds (GET /api/v1/registration with EDS's key); it is never on the path of a single swipe. A 401
 * means the registration was revoked or the key replaced: publishing stops until ERS approves again.
 */
@Component
public class ErsRegistration {

	private static final Logger log = LoggerFactory.getLogger(ErsRegistration.class);

	/** What ERS granted: the topic, the headers to put on every record and the fields EDS registered to send. */
	public record Grant(long registration, String event, int version, String topic, Map<String, String> headers,
			List<Field> fields) {
	}

	public record Field(String name, String type, boolean required) {
	}

	/** NO_KEY: EDS_ERS_KEY not set. DENIED: ERS refused the key (revoked, replaced, unknown). */
	public enum State {
		NO_KEY, CHECKING, APPROVED, DENIED, NOT_DIRECT, UNREACHABLE
	}

	private final EdsProperties.Publish config;
	private final JsonMapper json;
	private final Clock clock;
	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

	private volatile Grant grant;
	private volatile State state;
	private volatile String error;
	private volatile Instant checkedAt;

	ErsRegistration(EdsProperties props, JsonMapper json, Clock clock) {
		this.config = props.publish();
		this.json = json;
		this.clock = clock;
		this.state = blank(config.ersKey()) ? State.NO_KEY : State.CHECKING;
	}

	/** The grant while ERS says approved; null otherwise. */
	public Grant grant() {
		return grant;
	}

	public State state() {
		return state;
	}

	public String error() {
		return error;
	}

	public Instant checkedAt() {
		return checkedAt;
	}

	@Scheduled(initialDelay = 0, fixedDelayString = "${eds.publish.check-seconds:60}", timeUnit = java.util.concurrent.TimeUnit.SECONDS)
	public void check() {
		if (blank(config.ersKey())) {
			set(State.NO_KEY, null, null);
			return;
		}
		try {
			var request = HttpRequest.newBuilder(URI.create(config.ersUrl().replaceAll("/+$", "") + "/api/v1/registration"))
				.timeout(Duration.ofSeconds(10))
				.header("Authorization", "Bearer " + config.ersKey().strip())
				.header("Accept", "application/json")
				.GET()
				.build();
			var res = http.send(request, HttpResponse.BodyHandlers.ofString());
			if (res.statusCode() == 401 || res.statusCode() == 403) {
				set(State.DENIED, null, "ERS refused the key (" + res.statusCode() + "): the registration was revoked or "
						+ "the key replaced");
				return;
			}
			if (res.statusCode() != 200) {
				// ERS down or broken: keep the last grant. An approval is not withdrawn because ERS restarts.
				keep("ERS answered " + res.statusCode());
				return;
			}
			JsonNode me = json.readTree(res.body());
			if (!"PRODUCER".equals(me.path("direction").asString()) || !"DIRECT".equals(me.path("delivery").asString())) {
				set(State.NOT_DIRECT, null, "The key belongs to a " + me.path("delivery").asString() + " "
						+ me.path("direction").asString() + " registration: EDS needs a DIRECT PRODUCER one");
				return;
			}
			var headers = new LinkedHashMap<String, String>();
			me.path("headers").properties().forEach(e -> headers.put(e.getKey(), e.getValue().asString()));
			var fields = me.path("fields").valueStream()
				.map(f -> new Field(f.path("name").asString(), f.path("type").asString(), f.path("required").asBoolean()))
				.toList();
			var g = new Grant(me.path("registration").asLong(), me.path("event").asString(), me.path("version").asInt(),
					me.path("topic").asString(), Map.copyOf(headers), fields);
			if (grant == null || !g.equals(grant)) {
				log.info("ERS: registration {} approved: publishing {} v{} to {}", g.registration(), g.event(), g.version(),
						g.topic());
			}
			set(State.APPROVED, g, null);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		catch (Exception e) {
			keep("ERS at " + config.ersUrl() + " unreachable: " + e.getMessage());
		}
	}

	private void keep(String why) {
		error = why;
		checkedAt = clock.instant();
		if (grant == null) {
			state = State.UNREACHABLE;
		}
		log.warn("{}{}", why, grant == null ? "" : " (still publishing with the last approval)");
	}

	private void set(State s, Grant g, String why) {
		if (s != State.APPROVED && state == State.APPROVED) {
			log.warn("ERS: publishing stopped: {}", why);
		}
		state = s;
		grant = g;
		error = why;
		checkedAt = clock.instant();
	}

	private static boolean blank(String s) {
		return s == null || s.isBlank();
	}
}
