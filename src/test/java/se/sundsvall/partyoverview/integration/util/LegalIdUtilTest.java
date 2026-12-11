package se.sundsvall.partyoverview.integration.util;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;

class LegalIdUtilTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 9);

	@ParameterizedTest
	@ValueSource(strings = {
		"191212121212", // Tolvan Tolvansson, the Swedish Tax Agency's test person
		"201212121212",
		"198112189876"
	})
	void acceptsAPersonalIdentityNumberWithTwelveDigitsAsPrivate(final String legalId) {
		assertThat(LegalIdUtil.isValid(PRIVATE, legalId)).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"191212121213", // Wrong check digit
		"1212121212", // Ten digits
		"5563793586", // An organization number
		"181212121212", // Not 19 or 20
		"19121212121", // Eleven digits
		"1912121212121",
		"19121212-1212",
		"19121212121a",
		" 191212121212",
		"５５６３７９３５８６" // Digits that are not ASCII
	})
	@NullAndEmptySource
	void rejectsAnythingElseAsPrivate(final String legalId) {
		assertThat(LegalIdUtil.isValid(PRIVATE, legalId)).isFalse();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"5563793586", // SCA Forest Products
		"2120000142", // Sundsvalls kommun
		"1212121212", // A sole trader, with the owner's number with ten digits
		"191212121212" // A sole trader, with the owner's number with twelve digits
	})
	void acceptsAnOrganizationNumberOrASoleTradersNumberAsEnterprise(final String legalId) {
		assertThat(LegalIdUtil.isValid(ENTERPRISE, legalId)).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"5563793587", // Wrong check digit
		"556379358", // Nine digits
		"55637935861",
		"556379-3586",
		"191212121213" // A sole trader's number with a wrong check digit
	})
	@NullAndEmptySource
	void rejectsAnythingElseAsEnterprise(final String legalId) {
		assertThat(LegalIdUtil.isValid(ENTERPRISE, legalId)).isFalse();
	}

	@Test
	void rejectsAnOrganizationNumberWithARightCheckDigitButTheWrongFormat() {
		// The first digit 4 is not used in organization numbers, and the third digit 6 makes it no personal identity number
		final var legalId = withCheckDigit("456379358");

		assertThat(LegalIdUtil.isValid(ENTERPRISE, legalId)).isFalse();
		assertThat(LegalIdUtil.isValid(ENTERPRISE, withCheckDigit("556379358"))).isTrue();
	}

	@Test
	void rejectsAMissingPartyType() {
		assertThat(LegalIdUtil.isValid(null, "191212121212")).isFalse();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"191212121212", "1212121212", "0001011234", "9912311234"
	})
	void recognizesAPersonalIdentityNumber(final String number) {
		assertThat(LegalIdUtil.isPersonalIdentityNumber(number)).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"5563793586", "2120000142", "121212121", "18121212121212", "121212121a"
	})
	@NullAndEmptySource
	void recognizesWhatIsNotAPersonalIdentityNumber(final String number) {
		assertThat(LegalIdUtil.isPersonalIdentityNumber(number)).isFalse();
	}

	@ParameterizedTest(name = "{0} on {1} is {2}")
	@CsvSource({
		// Born today gives the current century, and born tomorrow the previous one
		"2612091234, 2026-12-09, 202612091234",
		"2612101234, 2026-12-09, 192612101234",
		"1212121212, 2026-12-09, 201212121212",
		"2701011234, 2026-12-09, 192701011234",
		// A coordination number, whose day is 60 more
		"2612691234, 2026-12-09, 202612691234",
		"2612701234, 2026-12-09, 192612701234",
		// The turn of a century
		"0001011234, 2000-01-01, 200001011234",
		"0001021234, 2000-01-01, 190001021234",
		"9912311234, 2000-01-01, 199912311234",
		// A day that does not exist still gets a century
		"2602301234, 2026-12-09, 202602301234"
	})
	void givesATenDigitNumberTheCenturyThatMakesThePersonYoungerThanOneHundred(final String number, final LocalDate today, final String expected) {
		assertThat(LegalIdUtil.toTwelveDigits(number, today)).isEqualTo(expected);
	}

	@Test
	void keepsATwelveDigitNumber() {
		assertThat(LegalIdUtil.toTwelveDigits("191212121212", TODAY)).isEqualTo("191212121212");
	}

	@Test
	void doesNotPutTheNumberInTheExceptionWhenItIsNoPersonalIdentityNumber() {
		assertThatThrownBy(() -> LegalIdUtil.toTwelveDigits("5563793586", TODAY))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessage("Not a personal identity number")
			.hasNoCause();
	}

	@Test
	void requiresToday() {
		assertThatThrownBy(() -> LegalIdUtil.toTwelveDigits("1212121212", null))
			.isInstanceOf(NullPointerException.class);
	}

	@ParameterizedTest
	@CsvSource({
		"191212121212, 1212121212",
		"1212121212, 1212121212",
		"5563793586, 5563793586"
	})
	void givesTheTenDigitForm(final String legalId, final String expected) {
		assertThat(LegalIdUtil.toTenDigits(legalId)).isEqualTo(expected);
	}

	/**
	 * Adds the check digit by the Luhn algorithm to nine digits.
	 */
	private static String withCheckDigit(final String nineDigits) {
		var sum = 0;
		for (var i = 0; i < nineDigits.length(); i++) {
			final var product = (nineDigits.charAt(i) - '0') * (i % 2 == 0 ? 2 : 1);
			sum += product / 10 + product % 10;
		}
		return nineDigits + (10 - sum % 10) % 10;
	}
}
