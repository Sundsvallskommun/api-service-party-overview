package se.sundsvall.partyoverview.integration.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class UuidUtilTest {

	@ParameterizedTest
	@ValueSource(strings = {
		"6f1c2c4e-9a51-4c8e-8f0e-6b5f3f9d2a10", "6F1C2C4E-9A51-4C8E-8F0E-6B5F3F9D2A10", "00000000-0000-0000-0000-000000000000"
	})
	void acceptsAUuidWith36CharactersInAnyCase(final String value) {
		assertThat(UuidUtil.isUuid(value)).isTrue();
	}

	/**
	 * UUID.fromString takes 1-2-3-4-5, and 36 characters that it reads as another UUID: a sign, or a hyphen in the wrong
	 * place. Jackson takes a UUID in base64.
	 */
	@ParameterizedTest
	@ValueSource(strings = {
		"", "1-2-3-4-5", "bxwsTppRTI6PDmtfP50qEA==", "bxwsTppRTI6PDmtfP50qEA", "zzzzzzzz-zzzz-zzzz-zzzz-zzzzzzzzzzzz",
		"6f1c2c4e9a514c8e8f0e6b5f3f9d2a10----", "{6f1c2c4e-9a51-4c8e-8f0e-6b5f3f9d2a}", "+f1c2c4e-9a51-4c8e-8f0e-6b5f3f9d2a10",
		"6f1c2c4e0-a51-4c8e-8f0e-6b5f3f9d2a10"
	})
	void refusesAnythingElse(final String value) {
		assertThat(UuidUtil.isUuid(value)).isFalse();
	}

	@Test
	void refusesNull() {
		assertThat(UuidUtil.isUuid(null)).isFalse();
	}
}
