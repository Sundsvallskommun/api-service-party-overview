package se.sundsvall.partyoverview.service.util;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class PhoneNumberUtilTest {

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"070-123 45 67    | 0701234567",
		"0701234567       | 0701234567",
		"+46 70 123 45 67 | 0701234567",
		"+46701234567     | 0701234567",
		"0046701234567    | 0701234567",
		"(060) 19 10 00   | 060191000",
		"+4570123456      | 4570123456",
		"+358401234567    | 358401234567",
		"0045123456       | 0045123456",
		"060 46 12 34     | 060461234",
		"no number        | ''"
	})
	void normalize(final String phoneNumber, final String expected) {
		assertThat(PhoneNumberUtil.normalize(phoneNumber)).isEqualTo(expected);
	}
}
