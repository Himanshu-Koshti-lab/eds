package dev.eds.card;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/**
 * Made-up test cards (Luhn-valid numbers, not real accounts), seeded into an empty database. A mix of states, so test
 * events show every kind of rejection. Hawkeye's Generate Events (Card swipe preset) has the same list: keep the two the
 * same.
 */
public final class TestCards {

	public record TestCard(String number, String holder, CardStatus status, YearMonth expiry, BigDecimal limit) {

		/** "MM/YY", as printed on the card. */
		public String printedExpiry() {
			return String.format("%02d/%02d", expiry.getMonthValue(), expiry.getYear() % 100);
		}
	}

	public static final List<TestCard> ALL = List.of(
			card("411111111111111", "Test Holder 01", CardStatus.ACTIVE, "2029-08", 100_000),
			card("400000000000000", "Test Holder 02", CardStatus.ACTIVE, "2028-03", 50_000),
			card("424242424242424", "Test Holder 03", CardStatus.ACTIVE, "2030-11", 200_000),
			card("555555555555444", "Test Holder 04", CardStatus.ACTIVE, "2029-01", 75_000),
			card("510510510510510", "Test Holder 05", CardStatus.ACTIVE, "2027-12", 25_000),
			card("222300004840001", "Test Holder 06", CardStatus.ACTIVE, "2031-06", 150_000),
			card("608000000000000", "Test Holder 07", CardStatus.ACTIVE, "2028-09", 10_000),
			card("378282246310005", "Test Holder 08", CardStatus.ACTIVE, "2026-06", 60_000), // expired
			card("401288888888188", "Test Holder 09", CardStatus.INACTIVE, "2030-02", 50_000),
			card("460000000000000", "Test Holder 10", CardStatus.BLOCKED, "2029-04", 50_000),
			card("520000000000000", "Test Holder 11", CardStatus.LOST_STOLEN, "2029-07", 80_000),
			card("652150000012345", "Test Holder 12", CardStatus.CLOSED, "2028-10", 40_000));

	private TestCards() {
	}

	/** 15 digits + the Luhn check digit = a 16-digit number. */
	private static TestCard card(String body, String holder, CardStatus status, String expiry, long limit) {
		return new TestCard(body + Pan.checkDigit(body), holder, status, YearMonth.parse(expiry), BigDecimal.valueOf(limit));
	}
}
