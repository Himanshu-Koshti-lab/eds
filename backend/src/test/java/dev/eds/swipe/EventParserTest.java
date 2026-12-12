package dev.eds.swipe;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

class EventParserTest {

	private final EventParser parser = new EventParser(JsonMapper.builder().build());

	@Test
	void parsesAFullEvent() {
		var r = parser.parse("""
				{"eventId":"e1","cardNumber":"4111111111111111","expiry":"08/29","amount":12.5,"currency":"inr",
				 "merchant":"Shop","merchantCategory":"5411","terminalId":"T-1","timestamp":"2026-12-12T10:00:00Z"}""");
		assertThat(r).isInstanceOf(EventParser.Parsed.class);
		var e = ((EventParser.Parsed) r).event();
		assertThat(e.amount()).isEqualByComparingTo(new BigDecimal("12.5"));
		assertThat(e.currency()).isEqualTo("INR");
		assertThat(e.timestamp()).isNotNull();
	}

	@Test
	void amountMayBeAString() {
		var r = parser.parse("""
				{"eventId":"e1","cardNumber":"4111111111111111","amount":"99.99","currency":"INR","merchant":"Shop"}""");
		assertThat(r).isInstanceOf(EventParser.Parsed.class);
	}

	@Test
	void malformedKeepsTheEventIdWhenThereIsOne() {
		assertThat(parser.parse("{not json")).isEqualTo(new EventParser.Malformed("not valid JSON", null));
		assertThat(parser.parse("[1,2]")).isInstanceOf(EventParser.Malformed.class);
		var m = (EventParser.Malformed) parser.parse("""
				{"eventId":"e9","cardNumber":"4111111111111111","currency":"INR","merchant":"Shop"}""");
		assertThat(m.problem()).isEqualTo("amount is missing");
		assertThat(m.eventId()).isEqualTo("e9");
		var bad = (EventParser.Malformed) parser.parse("""
				{"eventId":"e9","cardNumber":"4111111111111111","amount":1,"currency":"RUPEES","merchant":"Shop"}""");
		assertThat(bad.problem()).contains("currency");
	}
}
