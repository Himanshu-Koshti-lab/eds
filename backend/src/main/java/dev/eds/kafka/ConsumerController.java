package dev.eds.kafka;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/consumer")
public class ConsumerController {

	private final ConsumerService service;

	public ConsumerController(ConsumerService service) {
		this.service = service;
	}

	@GetMapping
	ConsumerStatus status() {
		return service.status();
	}

	/** Stops reading (events wait on the topic, lag grows) until resumed. */
	@PostMapping("/pause")
	ConsumerStatus pause() {
		service.pause();
		return service.status();
	}

	@PostMapping("/resume")
	ConsumerStatus resume() {
		service.resume();
		return service.status();
	}
}
