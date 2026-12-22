package se.sundsvall.partyoverview.integration.util;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class EmployeeSizeUtilTest {

	@ParameterizedTest
	@CsvSource(value = {
		"0|0", "8|8", "' 12 '|12", "07|7"
	}, delimiter = '|')
	void aNumberIsTheSize(final String code, final int expected) {
		assertThat(EmployeeSizeUtil.sizeOf(code)).isEqualTo(expected);
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {
		" ", "Okänt", "1-4", "99999999999"
	})
	void aMissingSizeOrOneThatIsNoNumberIsSmallerThanEverySize(final String code) {
		assertThat(EmployeeSizeUtil.sizeOf(code)).isEqualTo(Integer.MIN_VALUE);
	}
}
