package dev.eds.generator;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import dev.eds.config.EdsProperties;
import dev.eds.web.HttpProblem;
import jakarta.annotation.PreDestroy;

/**
 * The test generator: writes swipe events to the topic at a steady rate, `invalidPercent` of them built to be
 * rejected (a random kind each). Development only (eds.generator.enabled); nothing is kept across restarts.
 */
@Service
public class GeneratorService {

	private static final Logger log = LoggerFactory.getLogger(GeneratorService.class);

	public record Settings(int rate, int invalidPercent) {
	}

	public record Status(boolean enabled, boolean running, int maxRate, Integer rate, Integer invalidPercent,
			Instant startedAt, long sent, long failed, String lastError) {
	}

	private static final Scenario[] BAD = java.util.Arrays.stream(Scenario.values())
		.filter(s -> s != Scenario.VALID)
		.toArray(Scenario[]::new);

	private final EdsProperties props;
	private final KafkaTemplate<String, String> kafka;
	private final EventFactory events;
	private final Clock clock;
	private final AtomicLong sent = new AtomicLong();
	private final AtomicLong failed = new AtomicLong();
	private volatile String lastError;
	private volatile Thread worker;
	private volatile Settings settings;
	private volatile Instant startedAt;

	public GeneratorService(EdsProperties props, KafkaTemplate<String, String> kafka, EventFactory events, Clock clock) {
		this.props = props;
		this.kafka = kafka;
		this.events = events;
		this.clock = clock;
	}

	public Status status() {
		Settings s = settings;
		return new Status(props.generator().enabled(), worker != null, props.generator().maxRate(),
				s == null ? null : s.rate(), s == null ? null : s.invalidPercent(), startedAt, sent.get(), failed.get(),
				lastError);
	}

	public synchronized Status start(Settings s) {
		requireEnabled();
		if (s.rate() < 1 || s.rate() > props.generator().maxRate()) {
			throw HttpProblem.badRequest("rate must be 1 to " + props.generator().maxRate() + " events per second");
		}
		if (s.invalidPercent() < 0 || s.invalidPercent() > 100) {
			throw HttpProblem.badRequest("invalidPercent must be 0 to 100");
		}
		stop();
		settings = s;
		startedAt = clock.instant();
		sent.set(0);
		failed.set(0);
		lastError = null;
		worker = Thread.ofVirtual().name("eds-generator").start(() -> loop(s));
		log.info("Generator started: {}/s, {}% invalid", s.rate(), s.invalidPercent());
		return status();
	}

	public synchronized Status stop() {
		Thread t = worker;
		worker = null;
		if (t != null) {
			t.interrupt();
			try {
				t.join(2000);
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			log.info("Generator stopped after {} events", sent.get());
		}
		return status();
	}

	/** Sends `count` events of one kind right away (the "Send one" buttons). */
	public Status send(Scenario scenario, int count) {
		requireEnabled();
		if (count < 1 || count > 1000) {
			throw HttpProblem.badRequest("count must be 1 to 1000");
		}
		for (int i = 0; i < count; i++) {
			publish(scenario);
		}
		kafka.flush();
		return status();
	}

	private void loop(Settings s) {
		long interval = 1_000_000_000L / s.rate();
		long next = System.nanoTime();
		while (!Thread.currentThread().isInterrupted()) {
			var rnd = ThreadLocalRandom.current();
			publish(rnd.nextInt(100) < s.invalidPercent() ? BAD[rnd.nextInt(BAD.length)] : Scenario.VALID);
			next += interval;
			long wait = next - System.nanoTime();
			if (wait > 0) {
				LockSupport.parkNanos(wait);
			}
			else if (wait < -1_000_000_000L) {
				next = System.nanoTime(); // fell more than a second behind (Kafka slow): don't burst to catch up
			}
		}
	}

	private void publish(Scenario scenario) {
		var e = events.build(scenario);
		kafka.send(props.topic().name(), e.key(), e.value()).whenComplete((r, ex) -> {
			if (ex == null) {
				sent.incrementAndGet();
			}
			else {
				failed.incrementAndGet();
				lastError = ex.getMessage();
			}
		});
	}

	private void requireEnabled() {
		if (!props.generator().enabled()) {
			throw new HttpProblem(HttpStatus.FORBIDDEN,
					"The generator is off on this server: start EDS with EDS_DEV_GENERATOR=true to use it");
		}
	}

	@PreDestroy
	void shutdown() {
		stop();
	}
}
