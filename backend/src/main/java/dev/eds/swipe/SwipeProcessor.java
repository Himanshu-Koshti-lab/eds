package dev.eds.swipe;

import java.time.Clock;
import java.time.Instant;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.eds.card.CardRepository;

/** Parses, validates and records one Kafka record. */
@Service
public class SwipeProcessor {

	private final EventParser parser;
	private final SwipeValidator validator;
	private final CardRepository cards;
	private final SwipeRepository swipes;
	private final Clock clock;

	public SwipeProcessor(EventParser parser, SwipeValidator validator, CardRepository cards, SwipeRepository swipes,
			Clock clock) {
		this.parser = parser;
		this.validator = validator;
		this.cards = cards;
		this.swipes = swipes;
		this.clock = clock;
	}

	/** @return the stored swipe, or null when this record was already processed (a redelivery after a restart). */
	@Transactional
	public Swipe process(ConsumerRecord<String, String> record) {
		if (swipes.existsByTopicAndKafkaPartitionAndKafkaOffset(record.topic(), record.partition(), record.offset())) {
			return null;
		}
		Instant now = clock.instant();
		Swipe swipe = new Swipe(record.topic(), record.partition(), record.offset(), now);
		switch (parser.parse(record.value())) {
			case EventParser.Malformed m -> swipe.eventId(m.eventId())
				.outcome(Outcome.REJECTED, RejectReason.MALFORMED_EVENT, m.problem());
			case EventParser.Parsed p -> {
				SwipeEvent e = p.event();
				Instant at = e.timestamp() != null ? e.timestamp()
						: record.timestamp() > 0 ? Instant.ofEpochMilli(record.timestamp()) : now;
				var d = validator.validate(e, cards::findByPanHash, swipes::existsByEventId, at);
				swipe.event(e, at)
					.card(d.card() == null ? null : d.card().getId(), d.last4())
					.outcome(d.outcome(), d.reason(), d.detail());
			}
		}
		return swipes.save(swipe);
	}
}
