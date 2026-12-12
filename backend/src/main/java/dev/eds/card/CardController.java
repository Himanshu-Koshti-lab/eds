package dev.eds.card;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cards")
public class CardController {

	private final CardService service;

	public CardController(CardService service) {
		this.service = service;
	}

	@GetMapping
	List<CardService.CardView> list() {
		return service.list();
	}

	/** The number is hashed on arrival; the response never contains it. */
	@PostMapping
	ResponseEntity<Void> add(@RequestBody CardService.NewCard req) {
		service.add(req);
		return ResponseEntity.noContent().build();
	}

	/** Change the status (activate, block, report lost…) and/or the per-swipe limit. */
	@PatchMapping("/{id}")
	ResponseEntity<Void> change(@PathVariable long id, @RequestBody CardService.CardChange req) {
		service.change(id, req);
		return ResponseEntity.noContent().build();
	}
}
