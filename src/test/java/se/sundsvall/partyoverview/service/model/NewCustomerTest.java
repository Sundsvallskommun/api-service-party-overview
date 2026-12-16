package se.sundsvall.partyoverview.service.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;

class NewCustomerTest {

	private static final String PARTY_ID = "81471222-5798-11e9-ae24-57fa13b361e1";

	@Test
	void aPersonWithoutAnswersPointsAtItself() {
		assertThat(NewCustomer.withoutAnswers(PARTY_ID, PRIVATE)).isEqualTo(new NewCustomer(PARTY_ID, false, null));
	}

	@Test
	void aCompanyWithoutAnswersHasAnUnknownRegistryParty() {
		assertThat(NewCustomer.withoutAnswers(PARTY_ID, ENTERPRISE)).isEqualTo(new NewCustomer(null, true, null));
	}
}
