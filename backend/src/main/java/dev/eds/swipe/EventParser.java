package dev.eds.swipe;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeParseException;

import org.springframework.stereotype.Component;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** JSON text → SwipeEvent, or a short reason it is malformed (the raw payload is never echoed: it holds a card number). */
@Component
public class EventParser {

	public sealed interface Result {
	}

	public record Parsed(SwipeEvent event) implements Result {
	}

	public record Malformed(String problem, String eventId) implements Result {
	}

	private final JsonMapper json;

	public EventParser(JsonMapper json) {
		this.json = json;
	}

	public Result parse(String text) {
		if (text == null || text.isBlank()) {
			return new Malformed("empty event", null);
		}
		JsonNode root;
		try {
			root = json.readTree(text);
		}
		catch (JacksonException e) {
			return new Malformed("not valid JSON", null);
		}
		if (root == null || !root.isObject()) {
			return new Malformed("not a JSON object", null);
		}
		String eventId = text(root, "eventId");
		try {
			if (eventId == null || eventId.isBlank()) {
				throw new Problem("eventId is missing");
			}
			if (eventId.length() > 64) {
				throw new Problem("eventId is longer than 64 characters");
			}
			String card = required(root, "cardNumber");
			BigDecimal amount = amount(root);
			String currency = required(root, "currency").toUpperCase();
			if (!currency.matches("[A-Z]{3}")) {
				throw new Problem("currency must be a 3-letter code");
			}
			String merchant = required(root, "merchant");
			return new Parsed(new SwipeEvent(eventId, card, optional(root, "expiry", 5), amount, currency,
					cut(merchant, 100), optional(root, "merchantCategory", 8), optional(root, "terminalId", 32),
					timestamp(root)));
		}
		catch (Problem p) {
			return new Malformed(p.getMessage(), eventId == null ? null : cut(eventId, 64));
		}
	}

	private static String text(JsonNode root, String field) {
		JsonNode n = root.get(field);
		return n != null && n.isString() ? n.asString().trim() : null;
	}

	private static String required(JsonNode root, String field) {
		String v = text(root, field);
		if (v == null || v.isEmpty()) {
			throw new Problem(field + " is missing or not a string");
		}
		return v;
	}

	private static String optional(JsonNode root, String field, int max) {
		JsonNode n = root.get(field);
		if (n == null || n.isNull()) {
			return null;
		}
		if (!n.isString()) {
			throw new Problem(field + " must be a string");
		}
		String v = n.asString().trim();
		if (v.length() > max) {
			throw new Problem(field + " is longer than " + max + " characters");
		}
		return v.isEmpty() ? null : v;
	}

	private static BigDecimal amount(JsonNode root) {
		JsonNode n = root.get("amount");
		if (n == null || n.isNull()) {
			throw new Problem("amount is missing");
		}
		if (n.isNumber()) {
			return n.decimalValue();
		}
		if (n.isString()) {
			try {
				return new BigDecimal(n.asString().trim());
			}
			catch (NumberFormatException e) {
				throw new Problem("amount is not a number");
			}
		}
		throw new Problem("amount is not a number");
	}

	private static Instant timestamp(JsonNode root) {
		String v = optional(root, "timestamp", 40);
		if (v == null) {
			return null;
		}
		try {
			return Instant.parse(v);
		}
		catch (DateTimeParseException e) {
			throw new Problem("timestamp is not ISO-8601 (2026-12-12T10:15:00Z)");
		}
	}

	private static String cut(String s, int max) {
		return s.length() <= max ? s : s.substring(0, max);
	}

	private static final class Problem extends RuntimeException {

		Problem(String message) {
			super(message, null, false, false);
		}
	}
}
