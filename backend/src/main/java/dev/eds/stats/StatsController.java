package dev.eds.stats;

import java.util.Arrays;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import dev.eds.swipe.RejectReason;
import dev.eds.swipe.SwipeService;
import dev.eds.web.HttpProblem;

@RestController
@RequestMapping("/api")
public class StatsController {

	private final StatsService stats;
	private final SwipeService swipes;

	public StatsController(StatsService stats, SwipeService swipes) {
		this.stats = stats;
		this.swipes = swipes;
	}

	/** Totals, rejection rate and reasons over the last `minutes` (0 = everything). */
	@GetMapping("/stats")
	StatsService.Summary summary(@RequestParam(defaultValue = "60") int minutes) {
		return stats.summary(window(minutes));
	}

	@GetMapping("/stats/timeline")
	StatsService.Timeline timeline(@RequestParam(defaultValue = "60") int minutes) {
		return stats.timeline(window(minutes));
	}

	/** Forgets every processed swipe (cards stay). Kafka is not touched: the events are still on the topic. */
	@DeleteMapping("/stats")
	ResponseEntity<Void> clear() {
		swipes.clear();
		return ResponseEntity.noContent().build();
	}

	public record ReasonInfo(RejectReason reason, String label, String description) {
	}

	@GetMapping("/reasons")
	List<ReasonInfo> reasons() {
		return Arrays.stream(RejectReason.values()).map(r -> new ReasonInfo(r, r.label(), r.description())).toList();
	}

	private static int window(int minutes) {
		if (minutes < 0 || minutes > 60 * 24 * 90) {
			throw HttpProblem.badRequest("minutes must be 0 (all) to 129600 (90 days)");
		}
		return minutes;
	}
}
