package dev.eds.swipe;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import dev.eds.web.HttpProblem;

@RestController
@RequestMapping("/api/swipes")
public class SwipeController {

	private final SwipeService service;

	public SwipeController(SwipeService service) {
		this.service = service;
	}

	/** Processed swipes, newest first, filtered by outcome, reason, card id or last four digits. */
	@GetMapping
	List<SwipeView> list(@RequestParam(required = false) Outcome outcome,
			@RequestParam(required = false) RejectReason reason, @RequestParam(required = false) Long cardId,
			@RequestParam(required = false) String last4, @RequestParam(required = false) Long before,
			@RequestParam(defaultValue = "100") int limit) {
		if (limit < 1 || limit > 500) {
			throw HttpProblem.badRequest("limit must be 1 to 500");
		}
		if (last4 != null && !last4.isBlank() && !last4.matches("\\d{4}")) {
			throw HttpProblem.badRequest("last4 must be 4 digits");
		}
		return service.search(outcome, reason, cardId, last4 == null || last4.isBlank() ? null : last4, before, limit);
	}
}
