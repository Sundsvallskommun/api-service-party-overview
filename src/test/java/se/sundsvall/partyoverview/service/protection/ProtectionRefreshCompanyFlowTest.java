package se.sundsvall.partyoverview.service.protection;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.stubbing.Answer;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.integration.exception.IntegrationOutageException;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity;
import se.sundsvall.partyoverview.integration.legalentity.model.Officer;

import static java.time.temporal.ChronoUnit.MICROS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POPULATION_REGISTRATION_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.VISITING_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;
import static se.sundsvall.partyoverview.service.message.MessageTestData.COMPANY;
import static se.sundsvall.partyoverview.service.message.MessageTestData.MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.ORGANIZATION_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_ORGANIZATION_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OWNER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P1;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P4;
import static se.sundsvall.partyoverview.service.message.MessageTestData.PERSONAL_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.PROFILE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOLE_TRADER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOLE_TRADER_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.legalEntity;

/**
 * The nightly check's pass over the company customers, which are looked up in LegalEntity (§5.4, §5.5).
 */
@ExtendWith(OutputCaptureExtension.class)
class ProtectionRefreshCompanyFlowTest extends AbstractProtectionRefreshFlowTest {

	private static final String C3 = "3f2b1c4d-0000-4000-8000-0000000000c3";
	private static final String C4 = "3f2b1c4d-0000-4000-8000-0000000000c4";
	private static final String C5 = "3f2b1c4d-0000-4000-8000-0000000000c5";
	private static final String C6 = "3f2b1c4d-0000-4000-8000-0000000000c6";
	private static final String C7 = "3f2b1c4d-0000-4000-8000-0000000000c7";
	private static final String C8 = "3f2b1c4d-0000-4000-8000-0000000000c8";
	private static final String C9 = "3f2b1c4d-0000-4000-8000-0000000000c9";
	private static final String C10 = "3f2b1c4d-0000-4000-8000-0000000000d0";
	private static final Duration DAY = Duration.ofDays(1);

	/**
	 * The companies are read in batches of two, on a night when the run starts at 01:00. The backoff is counted in nights,
	 * so a 404 a few minutes into the run seven nights ago has passed. A private customer is never looked up in
	 * LegalEntity.
	 */
	@Test
	void theCompaniesAreSelectedByOwnershipProfileNameAndTheBackoffAfter404() {
		final var now = LocalDate.of(2026, 12, 17).atTime(1, 0).atZone(STOCKHOLM).toInstant();
		setClock(now);
		company(C3, true);
		setLegalEntityNotFoundChecked(company(C4, true), now.minus(DAY.multipliedBy(8)));
		setLegalEntityNotFoundChecked(company(C10, true), now.minus(DAY.multipliedBy(7)).plus(Duration.ofMinutes(5)));
		setNameFromASource(company(C5, false), "Utan profil AB");
		insertProfile(company(C6, false));
		setLegalEntityNotFoundChecked(company(C7, true), now.minus(DAY.multipliedBy(6)));
		final var noProfileInTheBackoff = company(C8, false);
		setNameFromASource(noProfileInTheBackoff, "Utan profil AB");
		setLegalEntityNotFoundChecked(noProfileInTheBackoff, now.minus(DAY.multipliedBy(6)));
		final var complete = company(C9, false);
		setNameFromASource(complete, "Komplett AB");
		insertProfile(complete);
		insertEngagement(insertCustomer(MUNICIPALITY_ID, P1, "PRIVATE", NONE, P1), "errand-p1");
		insertRegistryPerson(P1, NONE);
		citizenLevels.put(P1, NONE);

		run();

		Stream.of(C3, C4, C5, C6, C10).forEach(partyId -> verify(legalEntityIntegration).getLegalEntity(MUNICIPALITY_ID, partyId));
		Stream.of(C7, C8, C9, P1).forEach(partyId -> verify(legalEntityIntegration, never()).getLegalEntity(MUNICIPALITY_ID, partyId));
		assertThat(transactionActiveOnCalls).containsOnly(false);
	}

	@Test
	void everyCompanyIsLookedUpAlsoWhenThereAreMoreThanABatch() {
		final var partyIds = IntStream.rangeClosed(1, 5).mapToObj("3f2b1c4d-0000-4000-8000-2000000000%02d"::formatted).toList();
		partyIds.forEach(partyId -> {
			company(partyId, true);
			legalEntities.put(partyId, legalEntity(partyId, ORGANIZATION_NUMBER));
		});

		run();

		partyIds.forEach(partyId -> assertThat(customer(partyId)).containsEntry("registry_party_unknown", false));
	}

	/**
	 * The time of the 404 is when the call started.
	 */
	@Test
	void a404GivesLegalEntityNotFoundCheckedA5xxLeavesItAndAnAnswerClearsIt(final CapturedOutput output) {
		final var eightDaysAgo = Instant.now().minus(DAY.multipliedBy(8)).truncatedTo(MICROS);
		company(C3, true);
		setLegalEntityNotFoundChecked(company(C4, true), eightDaysAgo);
		setLegalEntityNotFoundChecked(company(COMPANY, true), eightDaysAgo);
		legalEntities.put(COMPANY, legalEntity(COMPANY, ORGANIZATION_NUMBER));
		doThrow(new ServerProblem(BAD_GATEWAY, "5xx")).when(legalEntityIntegration).getLegalEntity(MUNICIPALITY_ID, C4);
		final var before = Instant.now().truncatedTo(MICROS);

		run();

		assertThat(instant(customer(C3).get("legal_entity_not_found_checked"))).isBetween(before, Instant.now());
		assertThat(customer(C3)).containsEntry("registry_party_unknown", true);
		assertThat(instant(customer(C4).get("legal_entity_not_found_checked"))).isEqualTo(eightDaysAgo);
		assertThat(customer(C4)).containsEntry("registry_party_unknown", true);
		assertThat(customer(COMPANY))
			.containsEntry("legal_entity_not_found_checked", null)
			.containsEntry("registry_party_unknown", false);
		assertThat(output)
			.contains("LegalEntity did not answer in the nightly check's pass over companies. Lookups concerned: 1. They are made again in the next run",
				"The nightly check wrote LegalEntity's answers for 1 company customers, and marked 1 that LegalEntity does not know")
			.doesNotContain(C4);
	}

	/**
	 * LegalEntity always answers 400 for one company. The other companies, of which one at least is in the same batch of
	 * two, are still looked up and written.
	 */
	@Test
	void aCompanyThatLegalEntityAnswers400ForIsSkippedAndTheOthersAreWritten(final CapturedOutput output) {
		Stream.of(C3, C4, COMPANY).forEach(partyId -> {
			company(partyId, true);
			legalEntities.put(partyId, legalEntity(partyId, ORGANIZATION_NUMBER));
		});
		doThrow(new ClientProblem(BAD_GATEWAY, "legalentity answered 400 Bad Request")).when(legalEntityIntegration).getLegalEntity(MUNICIPALITY_ID, C3);

		assertThatThrownBy(this::run).hasMessage("Failures in the nightly check: 1. What failed is tried again in the next run. Failed partyIds: " + C3);

		assertThat(customer(C3)).containsEntry("registry_party_unknown", true);
		Stream.of(C4, COMPANY).forEach(partyId -> assertThat(customer(partyId)).containsEntry("registry_party_unknown", false));
		assertThat(output)
			.contains("A company (partyId " + C3 + ") in the nightly check's pass over companies failed (legalentity answered 400 Bad Request) and is skipped until the next run")
			.doesNotContain(C4, COMPANY);
	}

	/**
	 * The sole trader's 404 is recent, so LegalEntity is not called, but its owner is checked in Citizen.
	 */
	@Test
	void aSoleTraderInTheBackoffGetsNoProfileButItsOwnerIsChecked() {
		setLegalEntityNotFoundChecked(insertCompany(SOLE_TRADER, OWNER, false), Instant.now().minus(DAY));
		insertEngagement(customerId(SOLE_TRADER), "errand-sole-trader");
		insertRegistryPerson(OWNER, UNKNOWN);
		citizenLevels.put(OWNER, SECRECY_MARKING);

		run();

		verify(legalEntityIntegration, never()).getLegalEntity(MUNICIPALITY_ID, SOLE_TRADER);
		assertThat(profile(SOLE_TRADER)).isNull();
		assertThat(registryPerson(OWNER)).containsEntry("protection", "SECRECY_MARKING");
		assertThat(customer(SOLE_TRADER)).containsEntry("protection_level", "SECRECY_MARKING");
	}

	/**
	 * The sole trader gets its owner, whose row is created and checked in the same run, and the other company is known to
	 * have no owner in the population register. Neither is selected again.
	 */
	@Test
	void aCompanyWithUnknownOwnershipGetsItsOwnershipAndProfileAndIsNotSelectedAgain() {
		final var soleTrader = company(SOLE_TRADER, true);
		final var company = company(COMPANY, true);
		legalEntities.put(SOLE_TRADER, legalEntity(SOLE_TRADER, SOLE_TRADER_NUMBER));
		legalEntities.put(COMPANY, legalEntity(COMPANY, ORGANIZATION_NUMBER));
		personPartyIds.put(PERSONAL_NUMBER, OWNER);
		citizenLevels.put(OWNER, SECRECY_MARKING);

		run();

		assertThat(customer(SOLE_TRADER))
			.containsEntry("registry_party_id", OWNER)
			.containsEntry("registry_party_unknown", false)
			.containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(registryPerson(OWNER)).containsEntry("protection", "SECRECY_MARKING");
		assertThat(profile(SOLE_TRADER)).isNotNull();
		assertThat(outcomes(SOLE_TRADER)).containsExactlyInAnyOrder("NAME_ADDRESS_FILLED", "PROFILE_UPDATED", "PROTECTION_CHANGED");
		assertThat(customer(COMPANY))
			.containsEntry("registry_party_id", null)
			.containsEntry("registry_party_unknown", false)
			.containsEntry("protection_level", "NONE");
		assertThat(profile(COMPANY)).isNotNull();
		assertThat(outcomes(COMPANY)).containsExactlyInAnyOrder("NAME_ADDRESS_FILLED", "PROFILE_UPDATED", "PROTECTION_CHANGED");
		assertThat(marks()).containsOnly(entry(soleTrader, false), entry(company, false));
		assertThat(transactionActiveOnCalls).containsOnly(false);

		clearInvocations(legalEntityIntegration);
		run();

		verify(legalEntityIntegration, never()).getLegalEntity(anyString(), anyString());
		assertThat(outcomes(SOLE_TRADER)).hasSize(3);
		assertThat(outcomes(COMPANY)).hasSize(3);
	}

	/**
	 * The company is protected by a source, which the profile does not change. The officer's person gets a row, which is
	 * checked in the same run.
	 */
	@Test
	void aProtectedCompanyWithoutProfileGetsItsProfile() {
		final var company = company(COMPANY, false);
		setNameFromASource(company, "Företaget AB");
		jdbcTemplate.update("insert into customer_asserted_protection (id, customer_id, source, protection, created) values (uuid(), ?, ?, 'SECRECY_MARKING', now(6))",
			company, SOURCE);
		jdbcTemplate.update("update customer set protection_level = 'SECRECY_MARKING' where id = ?", company);
		legalEntities.put(COMPANY, legalEntity(COMPANY, ORGANIZATION_NUMBER));
		officers.put(ORGANIZATION_NUMBER, List.of(new Officer("Anna Andersson", "Styrelseledamot", PERSONAL_NUMBER, "PERSONNUMMER")));
		personPartyIds.put(PERSONAL_NUMBER, P4);
		citizenLevels.put(P4, NONE);

		run();

		assertThat(profile(COMPANY)).isNotNull();
		assertThat(officerRows(COMPANY)).singleElement().satisfies(row -> assertThat(row).containsEntry("registry_party_id", P4));
		assertThat(registryPerson(P4)).containsEntry("protection", "NONE");
		assertThat(customer(COMPANY))
			.containsEntry("protection_level", "SECRECY_MARKING")
			.containsEntry("name", "Företaget AB");
		assertThat(logRows(MUNICIPALITY_ID, COMPANY)).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("outcome", "PROFILE_UPDATED")
			.containsEntry("channel", "SCHEDULER"));
		assertThat(marks()).containsOnly(entry(company, false));
	}

	@ParameterizedTest(name = "{0} does not answer")
	@ValueSource(strings = {
		"LegalEntity", "Citizen"
	})
	void aCompanyGetsNoProfileWhenTheOfficersCannotBeLookedUpAndIsSelectedAgainTheNextNight(final String integration, final CapturedOutput output) {
		setNameFromASource(company(COMPANY, false), "Företaget AB");
		legalEntities.put(COMPANY, legalEntity(COMPANY, ORGANIZATION_NUMBER));
		officers.put(ORGANIZATION_NUMBER, List.of(new Officer("Anna Andersson", "Styrelseledamot", PERSONAL_NUMBER, "PERSONNUMMER")));
		personPartyIds.put(PERSONAL_NUMBER, P4);
		citizenLevels.put(P4, NONE);
		if ("LegalEntity".equals(integration)) {
			doThrow(new ServerProblem(BAD_GATEWAY, "5xx")).doAnswer(officersAnswer()).when(legalEntityIntegration).getOfficers(MUNICIPALITY_ID, ORGANIZATION_NUMBER);
		} else {
			doThrow(new IntegrationOutageException("no answer")).doAnswer(partyIdsAnswer()).when(citizenIntegration).getPartyIds(anyString(), anyCollection());
		}

		run();

		assertThat(profile(COMPANY)).isNull();
		assertThat(outcomes(COMPANY)).isEmpty();
		assertThat(customer(COMPANY)).containsEntry("legal_entity_not_found_checked", null);
		assertThat(output).contains(integration + " did not answer in the nightly check's pass over companies. Lookups concerned: 1.");

		run();

		assertThat(profile(COMPANY)).isNotNull();
		assertThat(outcomes(COMPANY)).containsExactly("PROFILE_UPDATED");
	}

	/**
	 * A company gets the name and addresses from LegalEntity when it has none, and a sole trader gets its own, never its
	 * owner's from Citizen. A company that has a name from a message keeps it.
	 */
	@Test
	void aCompanyWithoutNameGetsNameAndAddressesFromLegalEntity() {
		final var company = company(COMPANY, false);
		insertProfile(company);
		legalEntities.put(COMPANY, new LegalEntity(COMPANY, ORGANIZATION_NUMBER, "Företaget AB",
			List.of(address(POSTAL_ADDRESS, "Box 1"), address(VISITING_ADDRESS, "Storgatan 1")), PROFILE));
		setNameFromASource(company(C3, false), "Namnet från meddelandet");
		legalEntities.put(C3, new LegalEntity(C3, OTHER_ORGANIZATION_NUMBER, "LegalEntitys namn", List.of(address(POSTAL_ADDRESS, "Box 2")), PROFILE));
		final var soleTrader = insertCompany(SOLE_TRADER, OWNER, false);
		insertEngagement(soleTrader, "errand-sole-trader");
		insertProfile(soleTrader);
		insertRegistryPerson(OWNER, NONE);
		legalEntities.put(SOLE_TRADER, new LegalEntity(SOLE_TRADER, SOLE_TRADER_NUMBER, "Firman", List.of(address(VISITING_ADDRESS, "Torget 1")), PROFILE));
		citizens.put(OWNER, new Citizen(OWNER, NONE, null, null, "Ägaren", List.of(address(POPULATION_REGISTRATION_ADDRESS, "Hemvägen 1"))));

		run();

		assertThat(customer(COMPANY)).containsEntry("name", "Företaget AB");
		assertThat(customer(COMPANY).get("name_address_source_modified")).isNotNull();
		assertThat(customerAddresses(COMPANY)).containsExactly("POSTAL_ADDRESS:Box 1", "VISITING_ADDRESS:Storgatan 1");
		assertThat(logRows(MUNICIPALITY_ID, COMPANY)).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("outcome", "NAME_ADDRESS_FILLED")
			.containsEntry("channel", "SCHEDULER"));
		assertThat(customer(C3)).containsEntry("name", "Namnet från meddelandet");
		assertThat(customerAddresses(C3)).isEmpty();
		assertThat(outcomes(C3)).containsExactly("PROFILE_UPDATED");
		assertThat(customer(SOLE_TRADER)).containsEntry("name", "Firman");
		assertThat(customerAddresses(SOLE_TRADER)).containsExactly("VISITING_ADDRESS:Torget 1");
		assertThat(outcomes(SOLE_TRADER)).containsExactly("NAME_ADDRESS_FILLED");
	}

	/**
	 * The clock is set on the company's night and on the night before. The company's first run fetches the missing
	 * profile, and the refetch only moves {@code fetched}, since the profile is unchanged.
	 */
	@Test
	void aProfileIsFetchedAgainOnItsNightOnlyWhileTheChangeQueueIsNotConfigured() {
		final var company = company(COMPANY, false);
		setNameFromASource(company, "Företaget AB");
		legalEntities.put(COMPANY, legalEntity(COMPANY, ORGANIZATION_NUMBER));
		final var withoutQueue = service("");
		run(withoutQueue);
		final var stored = profile(COMPANY);
		final var night = nightOf(company);

		setClock(night.minusDays(1).atTime(1, 0).atZone(STOCKHOLM).toInstant());
		clearInvocations(legalEntityIntegration);
		run(withoutQueue);
		verify(legalEntityIntegration, never()).getLegalEntity(MUNICIPALITY_ID, COMPANY);

		setClock(night.atTime(1, 0).atZone(STOCKHOLM).toInstant());
		run();
		verify(legalEntityIntegration, never()).getLegalEntity(MUNICIPALITY_ID, COMPANY);

		run(withoutQueue);
		verify(legalEntityIntegration).getLegalEntity(MUNICIPALITY_ID, COMPANY);
		assertThat(profile(COMPANY))
			.containsEntry("content_hash", stored.get("content_hash"))
			.doesNotContainEntry("fetched", stored.get("fetched"));
		assertThat(outcomes(COMPANY)).containsExactly("PROFILE_UPDATED");
	}

	/**
	 * @return the company's next night to fetch its profile again, after today
	 */
	private LocalDate nightOf(final String customerId) {
		return Stream.iterate(LocalDate.now(STOCKHOLM).plusDays(1), date -> date.plusDays(1))
			.filter(date -> ProtectionRefreshService.isRefetchNight(customerId, date, properties.profileRefreshDays()))
			.findFirst()
			.orElseThrow();
	}

	/**
	 * Inserts a company that has an engagement, so that the cleanup keeps it.
	 *
	 * @return the customer's id
	 */
	private String company(final String partyId, final boolean registryPartyUnknown) {
		final var id = insertCompany(partyId, null, registryPartyUnknown);
		insertEngagement(id, "errand-" + partyId);
		return id;
	}

	private void insertProfile(final String customerId) {
		jdbcTemplate.update("insert into enterprise_profile (customer_id, content_hash, created, fetched) values (?, 'stored', now(6), now(6))", customerId);
	}

	private Answer<Object> officersAnswer() {
		return invocation -> officers.getOrDefault(invocation.<String>getArgument(1), List.of());
	}

	private Answer<Object> partyIdsAnswer() {
		return invocation -> {
			final Collection<String> numbers = invocation.getArgument(1);
			final var answer = new LinkedHashMap<String, String>();
			numbers.stream().filter(personPartyIds::containsKey).forEach(number -> answer.put(number, personPartyIds.get(number)));
			return answer;
		};
	}
}
