package dev.eds.swipe;

/** Why a swipe was rejected, in the order the checks run: the first that fails is recorded. */
public enum RejectReason {

	MALFORMED_EVENT("Malformed event", "Not JSON, or a required field is missing or has the wrong type"),
	DUPLICATE_EVENT("Duplicate event", "An event with this eventId was already processed"),
	INVALID_CARD_NUMBER("Invalid card number", "Not 12 to 19 digits, or fails the Luhn check"),
	UNKNOWN_CARD("Unknown card", "No card with this number"),
	CARD_INACTIVE("Card not active", "The card has not been activated"),
	CARD_BLOCKED("Card blocked", "The card is blocked"),
	CARD_LOST_STOLEN("Card lost or stolen", "The card was reported lost or stolen"),
	CARD_CLOSED("Card closed", "The card account is closed"),
	CARD_EXPIRED("Card expired", "The swipe is after the card's expiry month"),
	EXPIRY_MISMATCH("Expiry mismatch", "The expiry on the event is not the card's"),
	INVALID_AMOUNT("Invalid amount", "Zero, negative, or more than 2 decimal places"),
	LIMIT_EXCEEDED("Over the limit", "The amount is above the card's per-swipe limit");

	private final String label;
	private final String description;

	RejectReason(String label, String description) {
		this.label = label;
		this.description = description;
	}

	public String label() {
		return label;
	}

	public String description() {
		return description;
	}
}
