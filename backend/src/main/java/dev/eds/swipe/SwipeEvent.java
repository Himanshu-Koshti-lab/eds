package dev.eds.swipe;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A card swipe event as it arrives on the topic, e.g.
 *
 * <pre>
 * {"eventId": "7f0c…", "cardNumber": "4111111111111111", "expiry": "08/29", "amount": 1250.00, "currency": "INR",
 *  "merchant": "Corner Grocery", "merchantCategory": "5411", "terminalId": "T-1001", "timestamp": "2026-12-12T10:15:00Z"}
 * </pre>
 *
 * expiry, merchantCategory, terminalId and timestamp are optional; the record's Kafka timestamp stands in for a missing
 * timestamp.
 */
public record SwipeEvent(String eventId, String cardNumber, String expiry, BigDecimal amount, String currency,
		String merchant, String merchantCategory, String terminalId, Instant timestamp) {
}
