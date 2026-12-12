package dev.eds.swipe;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.eds.card.Card;
import dev.eds.card.CardStatus;
import dev.eds.card.Pan;

class SwipeValidatorTest {

	private static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");
	private static final String ACTIVE = "4111111111111111";
	private static final String BLOCKED = "4000000000000002";

	private final SwipeValidator validator = new SwipeValidator();
	private final Map<String, Card> cards = Map.of(
			Pan.hash(ACTIVE), new Card(ACTIVE, "A", CardStatus.ACTIVE, YearMonth.of(2029, 8), new BigDecimal("1000"), NOW),
			Pan.hash(BLOCKED), new Card(BLOCKED, "B", CardStatus.BLOCKED, YearMonth.of(2029, 8), new BigDecimal("1000"), NOW));

	private SwipeValidator.Decision check(String card, String expiry, String amount, boolean seen, Instant at) {
		var e = new SwipeEvent("e1", card, expiry, new BigDecimal(amount), "INR", "Shop", null, null, at);
		return validator.validate(e, h -> Optional.ofNullable(cards.get(h)), id -> seen, at);
	}

	private RejectReason reason(String card, String expiry, String amount) {
		return check(card, expiry, amount, false, NOW).reason();
	}

	@Test
	void approvesAGoodSwipe() {
		var d = check(ACTIVE, "08/29", "999.99", false, NOW);
		assertThat(d.outcome()).isEqualTo(Outcome.APPROVED);
		assertThat(d.last4()).isEqualTo("1111");
		assertThat(check(ACTIVE, null, "1000", false, NOW).outcome()).isEqualTo(Outcome.APPROVED);
	}

	@Test
	void rejectsWithTheFirstFailingReason() {
		assertThat(check(ACTIVE, "08/29", "10", true, NOW).reason()).isEqualTo(RejectReason.DUPLICATE_EVENT);
		assertThat(reason("4111111111111112", null, "10")).isEqualTo(RejectReason.INVALID_CARD_NUMBER);
		assertThat(reason("41111", null, "10")).isEqualTo(RejectReason.INVALID_CARD_NUMBER);
		assertThat(reason("5555555555554444", null, "10")).isEqualTo(RejectReason.UNKNOWN_CARD);
		assertThat(reason(BLOCKED, null, "10")).isEqualTo(RejectReason.CARD_BLOCKED);
		assertThat(reason(ACTIVE, "09/29", "10")).isEqualTo(RejectReason.EXPIRY_MISMATCH);
		assertThat(reason(ACTIVE, null, "0")).isEqualTo(RejectReason.INVALID_AMOUNT);
		assertThat(reason(ACTIVE, null, "-5")).isEqualTo(RejectReason.INVALID_AMOUNT);
		assertThat(reason(ACTIVE, null, "1.001")).isEqualTo(RejectReason.INVALID_AMOUNT);
		assertThat(reason(ACTIVE, null, "1000.01")).isEqualTo(RejectReason.LIMIT_EXCEEDED);
	}

	@Test
	void expiresAfterTheExpiryMonth() {
		assertThat(check(ACTIVE, null, "10", false, Instant.parse("2029-08-31T23:59:59Z")).outcome())
			.isEqualTo(Outcome.APPROVED);
		assertThat(check(ACTIVE, null, "10", false, Instant.parse("2029-09-01T00:00:00Z")).reason())
			.isEqualTo(RejectReason.CARD_EXPIRED);
	}
}
