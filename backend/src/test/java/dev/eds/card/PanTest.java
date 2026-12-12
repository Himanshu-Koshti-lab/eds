package dev.eds.card;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PanTest {

	@Test
	void normalizesAndChecksLuhn() {
		assertThat(Pan.normalize("4111 1111-1111 1111")).isEqualTo("4111111111111111");
		assertThat(Pan.normalize("4111x")).isNull();
		assertThat(Pan.normalize("12345")).isNull();
		assertThat(Pan.luhn("4111111111111111")).isTrue();
		assertThat(Pan.luhn("4111111111111112")).isFalse();
		assertThat(Pan.checkDigit("411111111111111")).isEqualTo('1');
	}

	@Test
	void everyTestCardIsLuhnValidAndUnique() {
		assertThat(TestCards.ALL).allSatisfy(c -> assertThat(Pan.luhn(c.number())).isTrue());
		assertThat(TestCards.ALL.stream().map(c -> c.number()).distinct()).hasSize(TestCards.ALL.size());
	}

	@Test
	void networkAndMask() {
		assertThat(Pan.network("4111111111111111")).isEqualTo("VISA");
		assertThat(Pan.network("5555555555554444")).isEqualTo("MASTERCARD");
		assertThat(Pan.mask("1111")).isEqualTo("•••• 1111");
	}
}
