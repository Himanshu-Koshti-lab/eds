package dev.eds.card;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.eds.swipe.Outcome;
import dev.eds.swipe.SwipeRepository;
import dev.eds.web.HttpProblem;

@Service
public class CardService {

	public record CardView(long id, String last4, String network, String holder, CardStatus status, String expiry,
			boolean expired, BigDecimal txnLimit, Instant createdAt, Instant updatedAt, long approved, long rejected,
			Instant lastSwipeAt) {
	}

	public record NewCard(String cardNumber, String holder, String expiry, BigDecimal txnLimit, CardStatus status) {
	}

	public record CardChange(CardStatus status, BigDecimal txnLimit) {
	}

	private final CardRepository cards;
	private final SwipeRepository swipes;
	private final Clock clock;

	public CardService(CardRepository cards, SwipeRepository swipes, Clock clock) {
		this.cards = cards;
		this.swipes = swipes;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<CardView> list() {
		Map<Long, long[]> counts = new HashMap<>();
		Map<Long, Instant> last = new HashMap<>();
		for (Object[] row : swipes.perCard()) {
			Long id = (Long) row[0];
			long[] c = counts.computeIfAbsent(id, k -> new long[2]);
			c[row[1] == Outcome.APPROVED ? 0 : 1] += (Long) row[2];
			Instant at = (Instant) row[3];
			last.merge(id, at, (a, b) -> a.isAfter(b) ? a : b);
		}
		YearMonth now = YearMonth.now(clock);
		return cards.listAll().stream().map(c -> {
			long[] n = counts.getOrDefault(c.getId(), new long[2]);
			return new CardView(c.getId(), c.getLast4(), c.getNetwork(), c.getHolder(), c.getStatus(),
					c.getExpiry().toString(), now.isAfter(c.getExpiry()), c.getTxnLimit(), c.getCreatedAt(),
					c.getUpdatedAt(), n[0], n[1], last.get(c.getId()));
		}).toList();
	}

	@Transactional
	public void add(NewCard req) {
		String digits = Pan.normalize(req.cardNumber());
		if (digits == null || !Pan.luhn(digits)) {
			throw HttpProblem.badRequest("cardNumber must be 12 to 19 digits and pass the Luhn check");
		}
		if (cards.existsByPanHash(Pan.hash(digits))) {
			throw HttpProblem.conflict("A card ending " + Pan.last4(digits) + " with this number already exists");
		}
		String holder = req.holder() == null ? "" : req.holder().trim();
		if (holder.isEmpty() || holder.length() > 80) {
			throw HttpProblem.badRequest("holder must be 1 to 80 characters");
		}
		cards.save(new Card(digits, holder, req.status() == null ? CardStatus.ACTIVE : req.status(),
				expiry(req.expiry()), limit(req.txnLimit()), clock.instant()));
	}

	@Transactional
	public void change(long id, CardChange req) {
		Card card = cards.findById(id).orElseThrow(() -> HttpProblem.notFound("No card " + id));
		if (req.status() != null) {
			card.setStatus(req.status(), clock.instant());
		}
		if (req.txnLimit() != null) {
			card.setTxnLimit(limit(req.txnLimit()), clock.instant());
		}
	}

	/** "2029-08" or "08/29". */
	private static YearMonth expiry(String s) {
		if (s == null) {
			throw HttpProblem.badRequest("expiry is required (2029-08 or 08/29)");
		}
		try {
			if (s.matches("\\d{2}/\\d{2}")) {
				return YearMonth.of(2000 + Integer.parseInt(s.substring(3)), Integer.parseInt(s.substring(0, 2)));
			}
			return YearMonth.parse(s.trim());
		}
		catch (java.time.DateTimeException e) {
			throw HttpProblem.badRequest("expiry must look like 2029-08 or 08/29");
		}
	}

	private static BigDecimal limit(BigDecimal v) {
		if (v == null || v.signum() <= 0 || v.compareTo(new BigDecimal("1e10")) >= 0 || v.scale() > 2) {
			throw HttpProblem.badRequest("txnLimit must be above 0, below 10,000,000,000, with at most 2 decimals");
		}
		return v;
	}
}
