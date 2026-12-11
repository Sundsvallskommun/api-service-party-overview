package se.sundsvall.partyoverview.integration.legalentity.model;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity.Kind.COMPANY;
import static se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity.Kind.SOLE_TRADER;
import static se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity.Kind.UNKNOWN;

class LegalEntityTest {

	@ParameterizedTest
	@ValueSource(strings = {
		"191212121212", "1212121212"
	})
	void isASoleTraderWhenTheNumberIsAPersonalIdentityNumber(final String organizationNumber) {
		assertThat(company(organizationNumber).kind()).isEqualTo(SOLE_TRADER);
	}

	@Test
	void isACompanyWhenTheNumberIsAnotherOrganizationNumber() {
		assertThat(company("5563793586").kind()).isEqualTo(COMPANY);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"121212-1212", "556379-3586", "19121212-1212", "1212121213", "5563793587", "165563793586", " 5563793586"
	})
	@NullAndEmptySource
	void isUnknownWhenTheNumberIsMissingOrHasAnotherFormatOrAWrongCheckDigit(final String organizationNumber) {
		assertThat(company(organizationNumber).kind()).isEqualTo(UNKNOWN);
	}

	private static LegalEntity company(final String organizationNumber) {
		return new LegalEntity("442530dc-97c7-48af-945f-6c2b7b1b5a10", organizationNumber, "Firman", List.of(), null);
	}
}
