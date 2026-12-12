package dev.eds.swipe;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SwipeService {

	private final SwipeRepository swipes;

	public SwipeService(SwipeRepository swipes) {
		this.swipes = swipes;
	}

	/** Newest first; `beforeId` pages back. */
	@Transactional(readOnly = true)
	public List<SwipeView> search(Outcome outcome, RejectReason reason, Long cardId, String last4, Long beforeId,
			int limit) {
		return swipes.search(outcome, reason, cardId, last4, beforeId, PageRequest.of(0, limit))
			.stream()
			.map(SwipeView::of)
			.toList();
	}

	@Transactional
	public void clear() {
		swipes.deleteEverything();
	}
}
