package dev.eds.card;

import java.time.Clock;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;

import dev.eds.config.EdsProperties;

/**
 * Seeds the test cards into an empty card table (eds.seed-cards). Runs once every bean exists, which is before the
 * Kafka listener starts: the first events never meet an empty card table.
 */
@Component
public class CardSeeder implements SmartInitializingSingleton {

	private static final Logger log = LoggerFactory.getLogger(CardSeeder.class);

	private final CardRepository cards;
	private final EdsProperties props;
	private final Clock clock;

	public CardSeeder(CardRepository cards, EdsProperties props, Clock clock) {
		this.cards = cards;
		this.props = props;
		this.clock = clock;
	}

	@Override
	public void afterSingletonsInstantiated() {
		if (!props.seedCards() || cards.count() > 0) {
			return;
		}
		Instant now = clock.instant();
		cards.saveAll(TestCards.ALL.stream()
			.map(t -> new Card(t.number(), t.holder(), t.status(), t.expiry(), t.limit(), now))
			.toList());
		log.info("Seeded {} test cards", TestCards.ALL.size());
	}
}
