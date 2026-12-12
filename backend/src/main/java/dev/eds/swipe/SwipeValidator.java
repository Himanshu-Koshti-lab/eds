package dev.eds.swipe;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

import org.springframework.stereotype.Component;

import dev.eds.card.Card;
import dev.eds.card.Pan;

/**
 * The checks a parsed swipe goes through, in order; the first failure is the reason it is rejected. No database
 * access of its own: the caller passes look-ups, so the rules are easy to test.
 */
@Component
public class SwipeValidator {

	public record Decision(Outcome outcome, RejectReason reason, String detail, Card card, String last4) {

		static Decision reject(RejectReason reason, String detail, Card card, String last4) {
			return new Decision(Outcome.REJECTED, reason, detail, card, last4);
		}
	}

	/**
	 * @param cardByHash finds a card by the SHA-256 of its number
	 * @param eventIdSeen true when an earlier swipe already has this eventId
	 * @param at when the swipe happened (expiry is checked against it)
	 */
	public Decision validate(SwipeEvent e, Function<String, Optional<Card>> cardByHash, Predicate<String> eventIdSeen,
			Instant at) {
		String digits = Pan.normalize(e.cardNumber());
		String last4 = digits == null ? null : Pan.last4(digits);

		if (eventIdSeen.test(e.eventId())) {
			return Decision.reject(RejectReason.DUPLICATE_EVENT, "eventId " + e.eventId() + " was seen before", null, last4);
		}
		if (digits == null || !Pan.luhn(digits)) {
			return Decision.reject(RejectReason.INVALID_CARD_NUMBER,
					digits == null ? "not 12 to 19 digits" : "fails the Luhn check", null, last4);
		}
		Optional<Card> found = cardByHash.apply(Pan.hash(digits));
		if (found.isEmpty()) {
			return Decision.reject(RejectReason.UNKNOWN_CARD, "no card ending " + last4, null, last4);
		}
		Card card = found.get();
		switch (card.getStatus()) {
			case ACTIVE -> {
			}
			case INACTIVE -> {
				return Decision.reject(RejectReason.CARD_INACTIVE, "card is INACTIVE", card, last4);
			}
			case BLOCKED -> {
				return Decision.reject(RejectReason.CARD_BLOCKED, "card is BLOCKED", card, last4);
			}
			case LOST_STOLEN -> {
				return Decision.reject(RejectReason.CARD_LOST_STOLEN, "card is LOST_STOLEN", card, last4);
			}
			case CLOSED -> {
				return Decision.reject(RejectReason.CARD_CLOSED, "card is CLOSED", card, last4);
			}
		}
		YearMonth swipeMonth = YearMonth.from(at.atZone(ZoneOffset.UTC));
		if (swipeMonth.isAfter(card.getExpiry())) {
			return Decision.reject(RejectReason.CARD_EXPIRED, "expired " + card.getExpiry(), card, last4);
		}
		if (e.expiry() != null && !e.expiry().equals(printed(card.getExpiry()))) {
			return Decision.reject(RejectReason.EXPIRY_MISMATCH, "event says " + e.expiry(), card, last4);
		}
		BigDecimal amount = e.amount();
		if (amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
			return Decision.reject(RejectReason.INVALID_AMOUNT, "amount " + amount.toPlainString(), card, last4);
		}
		if (amount.compareTo(card.getTxnLimit()) > 0) {
			return Decision.reject(RejectReason.LIMIT_EXCEEDED,
					amount.toPlainString() + " > limit " + card.getTxnLimit().toPlainString(), card, last4);
		}
		return new Decision(Outcome.APPROVED, null, null, card, last4);
	}

	/** 2029-08 → "08/29" */
	static String printed(YearMonth ym) {
		return String.format("%02d/%02d", ym.getMonthValue(), ym.getYear() % 100);
	}
}
