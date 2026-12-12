package dev.eds.generator;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dev/generator")
public class GeneratorController {

	private final GeneratorService service;

	public GeneratorController(GeneratorService service) {
		this.service = service;
	}

	@GetMapping
	GeneratorService.Status status() {
		return service.status();
	}

	@PostMapping("/start")
	GeneratorService.Status start(@RequestBody GeneratorService.Settings settings) {
		return service.start(settings);
	}

	@PostMapping("/stop")
	GeneratorService.Status stop() {
		return service.stop();
	}

	@PostMapping("/send")
	GeneratorService.Status send(@RequestParam Scenario scenario, @RequestParam(defaultValue = "1") int count) {
		return service.send(scenario, count);
	}
}
