package dev.eds.publish;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import dev.eds.config.EdsProperties;
import dev.eds.swipe.Swipe;
import dev.eds.swipe.SwipeRepository;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publishes approved swipes to the topic ERS granted (card-swipes-approved), from the outbox: the swipe table itself.
 *
 * A swipe is saved first (by the swipe listener, in its own transaction) and published afterwards: oldest first, in
 * batches, and marked published only once Kafka acknowledged every record of the batch (acks=all). So nothing approved
 * is lost when EDS stops between the two, and nothing is published that was not saved. A stop after Kafka's
 * acknowledgement and before the mark sends that batch again: consumers drop repeats by swipeId.
 *
 * Nothing goes out unless ERS says EDS's producer registration is approved ({@link ErsRegistration}).
 */
@Service
public class ApprovedPublisher {

	private static final Logger log = LoggerFactory.getLogger(ApprovedPublisher.class);

	/** What the UI shows. */
	public record Status(String state, String topic, String event, Integer version, Long registration, long backlog,
			long published, Instant lastPublishedAt, String error, Instant checkedAt) {
	}

	private final SwipeRepository swipes;
	private final KafkaTemplate<String, String> kafka;
	private final ErsRegistration ers;
	private final EdsProperties.Publish config;
	private final TransactionTemplate tx;
	private final JsonMapper json;
	private final Clock clock;
	private final AtomicLong published = new AtomicLong();
	private volatile Instant lastPublishedAt;
	private volatile String error;

	ApprovedPublisher(SwipeRepository swipes, KafkaTemplate<String, String> kafka, ErsRegistration ers,
			EdsProperties props, TransactionTemplate tx, JsonMapper json, Clock clock) {
		this.swipes = swipes;
		this.kafka = kafka;
		this.ers = ers;
		this.config = props.publish();
		this.tx = tx;
		this.json = json;
		this.clock = clock;
	}

	/** Sends batch after batch while there is a backlog, then waits intervalMs. */
	@Scheduled(initialDelay = 2000, fixedDelayString = "${eds.publish.interval-ms:500}")
	public void run() {
		try {
			while (publishBatch() == config.batch()) {
				// A full batch: there may be more.
			}
			error = null;
		}
		catch (Exception e) {
			// Database or Kafka unavailable: the swipes stay in the outbox and go out on a later round.
			if (!java.util.Objects.equals(error, e.getMessage())) {
				log.warn("Publishing approved swipes failed, retrying every {} ms: {}", config.intervalMs(), e.getMessage());
			}
			error = e.getMessage();
		}
	}

	/** @return how many swipes this round sent. */
	int publishBatch() throws Exception {
		var grant = ers.grant();
		if (grant == null) {
			return 0;
		}
		List<Swipe> batch = swipes.unpublished(PageRequest.of(0, config.batch()));
		if (batch.isEmpty()) {
			return 0;
		}
		var allowed = grant.fields().stream().map(ErsRegistration.Field::name).toList();
		var sends = new ArrayList<CompletableFuture<SendResult<String, String>>>();
		var ids = new ArrayList<Long>();
		for (Swipe s : batch) {
			Map<String, Object> event = event(s, allowed);
			var missing = grant.fields().stream().filter(f -> f.required() && event.get(f.name()) == null)
				.map(ErsRegistration.Field::name).toList();
			if (!missing.isEmpty()) {
				// Cannot happen for an approved swipe; never block the outbox on one row.
				log.error("Swipe {} not published: missing {}", s.getId(), missing);
				ids.add(s.getId());
				continue;
			}
			var record = new ProducerRecord<String, String>(grant.topic(), null, s.getEventId(), json.writeValueAsString(event));
			grant.headers().forEach((k, v) -> record.headers().add(new RecordHeader(k, v.getBytes(StandardCharsets.UTF_8))));
			sends.add(kafka.send(record));
			ids.add(s.getId());
		}
		// Every record acknowledged before any is marked; one failure and the whole batch is sent again later.
		CompletableFuture.allOf(sends.toArray(CompletableFuture[]::new)).get(30, TimeUnit.SECONDS);
		Instant now = clock.instant();
		tx.executeWithoutResult(t -> swipes.markPublished(ids, now));
		published.addAndGet(sends.size());
		if (!sends.isEmpty()) {
			lastPublishedAt = now;
		}
		return batch.size();
	}

	/** card-swipe-approved v1, only the fields EDS registered to send; absent values are left out. */
	static Map<String, Object> event(Swipe s, List<String> allowed) {
		var all = new LinkedHashMap<String, Object>();
		all.put("swipeId", String.valueOf(s.getId()));
		all.put("eventId", s.getEventId());
		all.put("cardLast4", s.getLast4());
		all.put("amount", s.getAmount() == null ? null : new java.math.BigDecimal(s.getAmount().stripTrailingZeros().toPlainString()));
		all.put("currency", s.getCurrency());
		all.put("merchant", s.getMerchant());
		all.put("merchantCategory", s.getMerchantCategory());
		all.put("terminalId", s.getTerminalId());
		all.put("swipedAt", s.getEventTime() == null ? null : s.getEventTime().toString());
		all.put("approvedAt", s.getProcessedAt().toString());
		var out = new LinkedHashMap<String, Object>();
		all.forEach((k, v) -> {
			if (v != null && allowed.contains(k)) {
				out.put(k, v);
			}
		});
		return out;
	}

	public Status status() {
		var g = ers.grant();
		long backlog;
		String err = error;
		try {
			backlog = swipes.unpublishedCount();
		}
		catch (RuntimeException e) {
			backlog = -1;
			err = "database unavailable";
		}
		return new Status(ers.state().name(), g == null ? null : g.topic(), g == null ? null : g.event(),
				g == null ? null : g.version(), g == null ? null : g.registration(), backlog, published.get(),
				lastPublishedAt, err != null ? err : ers.error(), ers.checkedAt());
	}
}
