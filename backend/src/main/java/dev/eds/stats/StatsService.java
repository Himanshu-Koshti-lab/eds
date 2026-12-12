package dev.eds.stats;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.eds.card.CardRepository;
import dev.eds.card.CardStatus;
import dev.eds.swipe.Outcome;
import dev.eds.swipe.RejectReason;
import dev.eds.swipe.SwipeRepository;

/** Counts for the dashboard, computed from the swipe table. */
@Service
@Transactional(readOnly = true)
public class StatsService {

	/** Bucket sizes in minutes; the smallest that keeps the timeline at most MAX_BUCKETS bars wins. */
	private static final int[] BUCKETS = { 1, 5, 15, 30, 60, 180, 360, 720, 1440 };
	private static final int MAX_BUCKETS = 120;

	public record ReasonCount(RejectReason reason, String label, String description, long count) {
	}

	public record Amount(String currency, BigDecimal amount) {
	}

	public record Summary(Instant since, Instant now, long total, long approved, long rejected, double rejectionRate,
			List<Amount> approvedAmount, List<ReasonCount> reasons, long cards, long activeCards, Instant firstAt,
			Instant lastAt, long lastMinute) {
	}

	public record Bucket(Instant start, long approved, long rejected) {
	}

	public record Timeline(int bucketMinutes, List<Bucket> buckets) {
	}

	private final SwipeRepository swipes;
	private final CardRepository cards;
	private final Clock clock;

	public StatsService(SwipeRepository swipes, CardRepository cards, Clock clock) {
		this.swipes = swipes;
		this.cards = cards;
		this.clock = clock;
	}

	/** @param minutes the window; 0 = since the first swipe */
	public Summary summary(int minutes) {
		Instant now = clock.instant();
		Instant since = minutes > 0 ? now.minus(Duration.ofMinutes(minutes)) : Instant.EPOCH;
		Map<Outcome, Long> byOutcome = new EnumMap<>(Outcome.class);
		for (Object[] row : swipes.countByOutcome(since)) {
			byOutcome.put((Outcome) row[0], (Long) row[1]);
		}
		long approved = byOutcome.getOrDefault(Outcome.APPROVED, 0L);
		long rejected = byOutcome.getOrDefault(Outcome.REJECTED, 0L);
		long total = approved + rejected;

		List<ReasonCount> reasons = new ArrayList<>();
		for (Object[] row : swipes.countByReason(since)) {
			RejectReason r = (RejectReason) row[0];
			reasons.add(new ReasonCount(r, r.label(), r.description(), (Long) row[1]));
		}
		reasons.sort(Comparator.comparingLong(ReasonCount::count).reversed());

		List<Amount> amounts = swipes.approvedAmount(since)
			.stream()
			.filter(row -> row[0] != null && row[1] != null)
			.map(row -> new Amount((String) row[0], ((BigDecimal) row[1]).setScale(2, java.math.RoundingMode.HALF_UP)))
			.sorted(Comparator.comparing(Amount::amount).reversed())
			.toList();

		long lastMinute = 0;
		for (Object[] row : swipes.countByOutcome(now.minusSeconds(60))) {
			lastMinute += (Long) row[1];
		}
		return new Summary(minutes > 0 ? since : swipes.firstProcessedAt(), now, total, approved, rejected,
				total == 0 ? 0 : (double) rejected / total, amounts, reasons, cards.count(),
				cards.countByStatus(CardStatus.ACTIVE), swipes.firstProcessedAt(), swipes.lastProcessedAt(), lastMinute);
	}

	/** Approved and rejected per bucket, oldest first, with empty buckets filled in. */
	public Timeline timeline(int minutes) {
		Instant now = clock.instant();
		long nowMinute = now.getEpochSecond() / 60;
		int span = minutes;
		if (span <= 0) {
			Instant first = swipes.firstProcessedAt();
			span = first == null ? 60 : (int) Math.max(60, nowMinute - first.getEpochSecond() / 60 + 1);
		}
		final int spanMinutes = span;
		int bucket = Arrays.stream(BUCKETS).filter(b -> spanMinutes / b <= MAX_BUCKETS).findFirst().orElse(1440);
		// Buckets line up on multiples of their size, so a bar always means the same clock interval.
		long last = nowMinute - Math.floorMod(nowMinute, bucket);
		long first = last - (long) ((spanMinutes - 1) / bucket) * bucket;
		int n = (int) ((last - first) / bucket) + 1;
		long[] approved = new long[n];
		long[] rejected = new long[n];
		for (Object[] row : swipes.timeline(first)) {
			int i = (int) (((Long) row[0] - first) / bucket);
			if (i < 0 || i >= n) {
				continue;
			}
			if (row[1] == Outcome.APPROVED) {
				approved[i] += (Long) row[2];
			}
			else {
				rejected[i] += (Long) row[2];
			}
		}
		List<Bucket> out = new ArrayList<>(n);
		for (int i = 0; i < n; i++) {
			out.add(new Bucket(Instant.ofEpochSecond((first + (long) i * bucket) * 60), approved[i], rejected[i]));
		}
		return new Timeline(bucket, out);
	}
}
