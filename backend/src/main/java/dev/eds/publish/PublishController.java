package dev.eds.publish;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Where approved swipes go, whether ERS allows it, and how many wait in the outbox. */
@RestController
public class PublishController {

	private final ApprovedPublisher publisher;

	PublishController(ApprovedPublisher publisher) {
		this.publisher = publisher;
	}

	@GetMapping("/api/publish")
	ApprovedPublisher.Status status() {
		return publisher.status();
	}
}
