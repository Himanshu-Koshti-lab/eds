package dev.eds.swipe;

import java.math.BigDecimal;
import java.time.Instant;

/** A swipe as the API returns it. */
public record SwipeView(long id, String eventId, Long cardId, String last4, String merchant, String merchantCategory,
		String terminalId, BigDecimal amount, String currency, Instant eventTime, Instant processedAt, Outcome outcome,
		RejectReason reason, String reasonLabel, String detail, int partition, long offset) {

	static SwipeView of(Swipe s) {
		return new SwipeView(s.getId(), s.getEventId(), s.getCardId(), s.getLast4(), s.getMerchant(),
				s.getMerchantCategory(), s.getTerminalId(),
				money(s.getAmount()),
				s.getCurrency(), s.getEventTime(), s.getProcessedAt(), s.getOutcome(), s.getReason(),
				s.getReason() == null ? null : s.getReason().label(), s.getDetail(), s.getKafkaPartition(),
				s.getKafkaOffset());
	}

	/** 1250.0000 → 1250.00, 0.1250 → 0.125 (stored with 4 decimals, shown with at least 2). */
	static BigDecimal money(BigDecimal a) {
		if (a == null) {
			return null;
		}
		BigDecimal s = a.stripTrailingZeros();
		return s.scale() < 2 ? s.setScale(2) : s;
	}
}
