package dev.eds.generator;

/** What kind of event the generator writes: one valid kind, and one for each way an event can be rejected. */
public enum Scenario {
	VALID, MALFORMED_EVENT, DUPLICATE_EVENT, INVALID_CARD_NUMBER, UNKNOWN_CARD, CARD_INACTIVE, CARD_BLOCKED,
	CARD_LOST_STOLEN, CARD_CLOSED, CARD_EXPIRED, EXPIRY_MISMATCH, INVALID_AMOUNT, LIMIT_EXCEEDED
}
