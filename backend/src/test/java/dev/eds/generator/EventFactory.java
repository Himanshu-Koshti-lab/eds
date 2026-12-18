package dev.eds.generator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.YearMonth;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import dev.eds.card.CardStatus;
import dev.eds.card.Pan;
import dev.eds.card.TestCards;
import dev.eds.card.TestCards.TestCard;
import tools.jackson.databind.json.JsonMapper;

/**
 * Test events from the seeded test cards, one per {@link Scenario}: the integration test sends one of each kind of
 * rejection. Development event generation moved to Hawkeye (Generate Events → Card swipe preset), which builds the same
 * events.
 */
public class EventFactory {

	/** key, JSON value */
	public record Event(String key, String value) {
	}

	private record Merchant(String name, String mcc) {
	}

	private static final List<Merchant> MERCHANTS = List.of(new Merchant("Corner Grocery", "5411"),
			new Merchant("City Fuel", "5541"), new Merchant("Cafe Mocha", "5814"), new Merchant("Metro Pharmacy", "5912"),
			new Merchant("Book Nook", "5942"), new Merchant("Rail Tickets", "4112"), new Merchant("Electro Mart", "5732"),
			new Merchant("Movie Plex", "7832"), new Merchant("Style Studio", "5651"), new Merchant("Quick Bites", "5812"));

	private final JsonMapper json;
	private final Clock clock;
	private final Deque<String> recentIds = new ArrayDeque<>();

	public EventFactory(JsonMapper json, Clock clock) {
		this.json = json;
		this.clock = clock;
	}

	public Event build(Scenario s) {
		var rnd = ThreadLocalRandom.current();
		TestCard card = switch (s) {
			case CARD_INACTIVE -> byStatus(CardStatus.INACTIVE);
			case CARD_BLOCKED -> byStatus(CardStatus.BLOCKED);
			case CARD_LOST_STOLEN -> byStatus(CardStatus.LOST_STOLEN);
			case CARD_CLOSED -> byStatus(CardStatus.CLOSED);
			case CARD_EXPIRED -> TestCards.ALL.stream().filter(c -> expired(c)).findFirst().orElse(usable());
			default -> usable();
		};
		String number = card.number();
		if (s == Scenario.INVALID_CARD_NUMBER) {
			// Same digits, wrong check digit.
			char last = number.charAt(number.length() - 1);
			number = number.substring(0, number.length() - 1) + (char) ('0' + (last - '0' + 1) % 10);
		}
		else if (s == Scenario.UNKNOWN_CARD) {
			String body = "4" + String.format("%014d", rnd.nextLong(100_000_000_000_000L));
			number = body + Pan.checkDigit(body);
		}

		Merchant m = MERCHANTS.get(rnd.nextInt(MERCHANTS.size()));
		BigDecimal cap = card.limit().min(BigDecimal.valueOf(20_000));
		BigDecimal amount = BigDecimal.valueOf(rnd.nextDouble(20, cap.doubleValue())).setScale(2, RoundingMode.HALF_UP);
		if (s == Scenario.INVALID_AMOUNT) {
			amount = rnd.nextBoolean() ? BigDecimal.ZERO : amount.negate();
		}
		else if (s == Scenario.LIMIT_EXCEEDED) {
			amount = card.limit().add(BigDecimal.valueOf(rnd.nextInt(1, 5000)));
		}
		String expiry = card.printedExpiry();
		if (s == Scenario.EXPIRY_MISMATCH) {
			expiry = printed(card.expiry().plusYears(1));
		}
		String eventId = UUID.randomUUID().toString();
		if (s == Scenario.DUPLICATE_EVENT) {
			synchronized (recentIds) {
				if (!recentIds.isEmpty()) {
					eventId = recentIds.peekLast();
				}
			}
		}
		else {
			remember(eventId);
		}

		Map<String, Object> e = new LinkedHashMap<>();
		e.put("eventId", eventId);
		e.put("cardNumber", number);
		e.put("expiry", expiry);
		e.put("amount", amount);
		e.put("currency", "INR");
		e.put("merchant", m.name());
		e.put("merchantCategory", m.mcc());
		e.put("terminalId", "T-" + (1000 + rnd.nextInt(40)));
		e.put("timestamp", clock.instant().toString());
		if (s == Scenario.MALFORMED_EVENT) {
			if (rnd.nextBoolean()) {
				// Cut off mid-way: not JSON.
				String text = json.writeValueAsString(e);
				return new Event(eventId, text.substring(0, text.length() / 2));
			}
			e.remove(rnd.nextBoolean() ? "amount" : "merchant");
		}
		// The key keeps one card's swipes on one partition (in order), without the card number in the key.
		String key = Pan.normalize(number) == null ? eventId : Pan.hash(Pan.normalize(number)).substring(0, 16);
		return new Event(key, json.writeValueAsString(e));
	}

	private void remember(String id) {
		synchronized (recentIds) {
			recentIds.addLast(id);
			if (recentIds.size() > 50) {
				recentIds.removeFirst();
			}
		}
	}

	private TestCard usable() {
		var ok = TestCards.ALL.stream().filter(c -> c.status() == CardStatus.ACTIVE && !expired(c)).toList();
		return ok.get(ThreadLocalRandom.current().nextInt(ok.size()));
	}

	private TestCard byStatus(CardStatus status) {
		return TestCards.ALL.stream().filter(c -> c.status() == status).findFirst().orElseGet(this::usable);
	}

	private boolean expired(TestCard c) {
		return YearMonth.now(clock).isAfter(c.expiry());
	}

	private static String printed(YearMonth ym) {
		return String.format("%02d/%02d", ym.getMonthValue(), ym.getYear() % 100);
	}
}
