package se.sundsvall.partyoverview.service.message;

import generated.se.sundsvall.partyoverview.PartyType;
import generated.se.sundsvall.partyoverview.Protection;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.partyoverview.integration.IntegrationOutageException;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity;
import se.sundsvall.partyoverview.integration.legalentity.model.Officer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.service.message.MessageTestData.COMPANY;
import static se.sundsvall.partyoverview.service.message.MessageTestData.MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.ORGANIZATION_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_ORGANIZATION_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OWNER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P1;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P4;
import static se.sundsvall.partyoverview.service.message.MessageTestData.PERSONAL_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOLE_TRADER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOLE_TRADER_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.UNKNOWN_PERSONAL_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.enterpriseParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.legalEntity;
import static se.sundsvall.partyoverview.service.message.MessageTestData.legalIdParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.privateParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.update;

/**
 * The acceptance criteria of the message flow for company customers: the ownership of a sole trader, the profile and
 * the officers from LegalEntity, and the failures when LegalEntity or Citizen does not answer.
 */
@ExtendWith(OutputCaptureExtension.class)
class MessageFlowEnterpriseTest extends AbstractMessageFlowTest {

	private static final String OTHER_COMPANY = "3f2b1c4d-0000-4000-8000-0000000000c3";
	private static final String LONG_FUNCTION = "Ledamot, verkställande direktör och extern firmatecknare i bolaget";

	@Test
	void aNewCompanyGetsItsProfileAndOfficers(final CapturedOutput output) {
		legalEntities.put(COMPANY, legalEntity(COMPANY, ORGANIZATION_NUMBER));
		personPartyIds.put(PERSONAL_NUMBER, P4);
		enterprisePartyIds.put(OTHER_ORGANIZATION_NUMBER, OTHER_COMPANY);
		citizenLevels.put(P4, SECRECY_MARKING);
		officers.put(ORGANIZATION_NUMBER, List.of(
			new Officer("Anna Andersson", "Styrelseledamot", PERSONAL_NUMBER, "PERSONNUMMER"),
			new Officer("Revisorn AB", "Revisor", OTHER_ORGANIZATION_NUMBER, "organisationsnummer"),
			new Officer("Carl Carlsson", "Suppleant", "X-123", "UTLANDSKT_ID"),
			new Officer("Dina Dahl", LONG_FUNCTION, UNKNOWN_PERSONAL_NUMBER, "PERSONNUMMER")));

		final var messageId = handle(update(1, enterpriseParty(COMPANY, "APPLICANT")));

		assertThat(customer(COMPANY)).satisfies(row -> {
			assertThat(row.get("party_type")).isEqualTo("ENTERPRISE");
			assertThat(row.get("registry_party_id")).isNull();
			assertThat(row.get("registry_party_unknown")).isEqualTo(false);
			assertThat(row.get("protection_level")).isEqualTo("NONE");
		});
		assertThat(profile(COMPANY)).satisfies(row -> {
			assertThat(row.get("legal_form_code")).isEqualTo("49");
			assertThat(row.get("employee_size_name")).isEqualTo("200–499 anställda");
			assertThat(row.get("content_hash")).asString().hasSize(64);
			assertThat(row.get("fetched")).isNotNull();
		});
		assertThat(officerRows(COMPANY)).containsExactly(
			Map.of("name", "Anna Andersson", "role", "Styrelseledamot", "party_id", P4, "registry_party_id", P4, "fallback_protection", ""),
			Map.of("name", "Carl Carlsson", "role", "Suppleant", "party_id", "", "registry_party_id", "", "fallback_protection", "UNVERIFIED"),
			Map.of("name", "Dina Dahl", "role", LONG_FUNCTION.substring(0, 64), "party_id", "", "registry_party_id", "",
				"fallback_protection", "UNVERIFIED"),
			Map.of("name", "Revisorn AB", "role", "Revisor", "party_id", OTHER_COMPANY, "registry_party_id", "", "fallback_protection", "NONE"));
		assertThat(registryPerson(P4).get("protection")).isEqualTo("SECRECY_MARKING");
		assertThat(customer(P4)).isNull();
		assertThat(outcomes(COMPANY, messageId)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "ENGAGEMENT_CREATED");
		assertNoNumberIsStored(PERSONAL_NUMBER.substring(2), ORGANIZATION_NUMBER, OTHER_ORGANIZATION_NUMBER, UNKNOWN_PERSONAL_NUMBER.substring(2));
		assertThat(output).doesNotContain(PERSONAL_NUMBER.substring(2), ORGANIZATION_NUMBER, OTHER_ORGANIZATION_NUMBER, UNKNOWN_PERSONAL_NUMBER.substring(2), COMPANY,
			OTHER_COMPANY, P4, "Anna Andersson", "Revisorn AB", "Styrelseledamot", "Övriga aktiebolag", "info@foretaget.se");
	}

	/**
	 * The owner's personal identity number with 10 and with 12 digits.
	 */
	@ParameterizedTest
	@ValueSource(strings = {
		SOLE_TRADER_NUMBER, PERSONAL_NUMBER
	})
	void aSoleTraderFromTheMessageGetsItsOwnerAndIsAnotherCustomerThanTheOwner(final String soleTraderNumber) {
		enterprisePartyIds.put(soleTraderNumber, SOLE_TRADER);
		personPartyIds.put(PERSONAL_NUMBER, OWNER);
		legalEntities.put(SOLE_TRADER, legalEntity(SOLE_TRADER, soleTraderNumber));
		citizenLevels.put(OWNER, SECRECY_MARKING);

		handle(update(1, legalIdParty(PartyType.ENTERPRISE, soleTraderNumber, "APPLICANT"), privateParty(OWNER, "APPLICANT")));

		assertThat(customer(SOLE_TRADER)).satisfies(row -> {
			assertThat(row.get("registry_party_id")).isEqualTo(OWNER);
			assertThat(row.get("registry_party_unknown")).isEqualTo(false);
			assertThat(row.get("protection_level")).isEqualTo("SECRECY_MARKING");
		});
		assertThat(customer(OWNER)).satisfies(row -> {
			assertThat(row.get("registry_party_id")).isEqualTo(OWNER);
			assertThat(row.get("protection_level")).isEqualTo("SECRECY_MARKING");
		});
		assertThat(profile(SOLE_TRADER)).isNotNull();
		assertThat(officerRows(SOLE_TRADER)).isEmpty();
		verify(legalEntityIntegration, never()).getOfficers(anyString(), anyString());
		assertNoNumberIsStored(SOLE_TRADER_NUMBER);
	}

	@Test
	void aSoleTraderFromLegalEntityGetsItsOwner() {
		personPartyIds.put(PERSONAL_NUMBER, OWNER);
		legalEntities.put(SOLE_TRADER, legalEntity(SOLE_TRADER, PERSONAL_NUMBER));
		citizenLevels.put(OWNER, NONE);

		handle(update(1, enterpriseParty(SOLE_TRADER, "APPLICANT")));

		assertThat(customer(SOLE_TRADER).get("registry_party_id")).isEqualTo(OWNER);
		assertThat(customer(SOLE_TRADER).get("protection_level")).isEqualTo("NONE");
		assertThat(customer(OWNER)).isNull();
		assertThat(registryPerson(OWNER)).isNotNull();
	}

	static Stream<Arguments> unknownOwnerships() {
		return Stream.of(
			arguments("LegalEntity does not answer", null, new ServerProblem(BAD_GATEWAY, "5xx"), null),
			arguments("LegalEntity does not know the company", null, null, null),
			arguments("the kind is unknown", legalEntity(COMPANY, null), null, null),
			arguments("Citizen does not know the owner", legalEntity(COMPANY, SOLE_TRADER_NUMBER), null, null),
			arguments("Citizen does not answer for the owner", legalEntity(COMPANY, SOLE_TRADER_NUMBER), null, new IntegrationOutageException("no answer")));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("unknownOwnerships")
	void aCompanyWhoseOwnershipCannotBeToldIsUnknown(final String description, final LegalEntity legalEntity, final RuntimeException legalEntityFailure,
		final RuntimeException citizenFailure) {
		if (legalEntity != null) {
			legalEntities.put(COMPANY, legalEntity);
		}
		if (legalEntityFailure != null) {
			doThrow(legalEntityFailure).when(legalEntityIntegration).getLegalEntity(MUNICIPALITY_ID, COMPANY);
		}
		if (citizenFailure != null) {
			doThrow(citizenFailure).when(citizenIntegration).getPartyIds(anyString(), anyCollection());
		}

		handle(update(1, enterpriseParty(COMPANY, "APPLICANT")));

		assertThat(customer(COMPANY)).satisfies(row -> {
			assertThat(row.get("registry_party_id")).isNull();
			assertThat(row.get("registry_party_unknown")).isEqualTo(true);
			assertThat(row.get("protection_level")).isEqualTo("UNKNOWN");
		});
	}

	@Test
	void theNumberInTheMessageTellsASoleTraderWhenLegalEntityDoesNotAnswer() {
		enterprisePartyIds.put(ORGANIZATION_NUMBER, COMPANY);
		enterprisePartyIds.put(SOLE_TRADER_NUMBER, SOLE_TRADER);
		personPartyIds.put(PERSONAL_NUMBER, OWNER);
		citizenLevels.put(OWNER, NONE);
		doThrow(new IntegrationOutageException("no answer")).when(legalEntityIntegration).getLegalEntity(anyString(), anyString());

		handle(update(1, legalIdParty(PartyType.ENTERPRISE, ORGANIZATION_NUMBER, "APPLICANT"), legalIdParty(PartyType.ENTERPRISE, SOLE_TRADER_NUMBER, "APPLICANT")));

		assertThat(customer(COMPANY)).satisfies(row -> {
			assertThat(row.get("registry_party_id")).isNull();
			assertThat(row.get("registry_party_unknown")).isEqualTo(false);
			assertThat(row.get("protection_level")).isEqualTo("NONE");
		});
		assertThat(customer(SOLE_TRADER).get("registry_party_id")).isEqualTo(OWNER);
		assertThat(profile(COMPANY)).isNull();
		assertThat(profile(SOLE_TRADER)).isNull();
	}

	@Test
	void noAnswerForTheOfficersGivesACustomerWithoutProfile() {
		legalEntities.put(COMPANY, legalEntity(COMPANY, ORGANIZATION_NUMBER));
		doThrow(new ServerProblem(BAD_GATEWAY, "5xx")).when(legalEntityIntegration).getOfficers(MUNICIPALITY_ID, ORGANIZATION_NUMBER);

		handle(update(1, enterpriseParty(COMPANY, "APPLICANT")));

		assertThat(customer(COMPANY).get("registry_party_unknown")).isEqualTo(false);
		assertThat(profile(COMPANY)).isNull();
		assertThat(officerRows(COMPANY)).isEmpty();
	}

	@Test
	void aProtectedCompanyGetsItsProfileAndKeepsItWhenItBecomesProtected() {
		legalEntities.put(COMPANY, legalEntity(COMPANY, ORGANIZATION_NUMBER));
		legalEntities.put(OTHER_COMPANY, legalEntity(OTHER_COMPANY, OTHER_ORGANIZATION_NUMBER));

		handle(update(1, enterpriseParty(COMPANY, "APPLICANT").withProtection(Protection.SECRECY_MARKING), enterpriseParty(OTHER_COMPANY, "APPLICANT")));
		assertThat(customer(COMPANY).get("protection_level")).isEqualTo("SECRECY_MARKING");
		assertThat(profile(COMPANY)).isNotNull();

		handle(update(2, enterpriseParty(COMPANY, "APPLICANT"), enterpriseParty(OTHER_COMPANY, "APPLICANT").withProtection(Protection.SECRECY_MARKING)));
		assertThat(customer(OTHER_COMPANY).get("protection_level")).isEqualTo("SECRECY_MARKING");
		assertThat(profile(OTHER_COMPANY)).isNotNull();
		verify(legalEntityIntegration).getLegalEntity(MUNICIPALITY_ID, OTHER_COMPANY);
	}

	@Test
	void aCompanyContactIsCheckedAsACompanyAndNotAskedForInCitizensBatch() {
		@SuppressWarnings("unchecked")
		final ArgumentCaptor<Collection<String>> asked = ArgumentCaptor.forClass(Collection.class);
		legalEntities.put(COMPANY, legalEntity(COMPANY, ORGANIZATION_NUMBER));
		legalEntities.put(SOLE_TRADER, legalEntity(SOLE_TRADER, SOLE_TRADER_NUMBER));
		personPartyIds.put(PERSONAL_NUMBER, OWNER);
		citizenLevels.put(OWNER, NONE);

		handle(update(1, privateParty(P1, "APPLICANT"), enterpriseParty(COMPANY, "CONTACT"), enterpriseParty(SOLE_TRADER, "CONTACT")));

		assertThat(contacts(P1)).extracting(row -> row.get("party_id") + ":" + row.get("registry_party_id") + ":" + row.get("fallback_protection"))
			.containsExactlyInAnyOrder(COMPANY + ":null:NONE", SOLE_TRADER + ":" + OWNER + ":null");
		verify(legalEntityIntegration, never()).getOfficers(anyString(), anyString());
		verify(citizenIntegration).getCitizens(eq(MUNICIPALITY_ID), asked.capture());
		assertThat(asked.getValue()).containsExactlyInAnyOrder(P1, OWNER);
		assertThat(registryPerson(COMPANY)).isNull();
		assertThat(registryPerson(SOLE_TRADER)).isNull();
		assertThat(registryPerson(OWNER)).isNotNull();
	}

	private Map<String, Object> profile(final String partyId) {
		final var rows = jdbcTemplate.queryForList("select p.* from enterprise_profile p join customer c on c.id = p.customer_id where c.municipality_id = ? and c.party_id = ?",
			MUNICIPALITY_ID, partyId);
		return rows.isEmpty() ? null : rows.getFirst();
	}

	/**
	 * @return the officers' rows by name, with an empty string for a missing value
	 */
	private List<Map<String, Object>> officerRows(final String partyId) {
		return jdbcTemplate.queryForList("""
			select c.name, c.role, coalesce(c.party_id, '') party_id, coalesce(c.registry_party_id, '') registry_party_id,
			coalesce(c.fallback_protection, '') fallback_protection
			from contact c join customer cu on cu.id = c.customer_id
			where cu.municipality_id = ? and cu.party_id = ? and c.source = 'LEGAL_ENTITY' and c.engagement_id is null and c.contact_type = 'CONTACT_PERSON'
			order by c.name
			""", MUNICIPALITY_ID, partyId);
	}
}
