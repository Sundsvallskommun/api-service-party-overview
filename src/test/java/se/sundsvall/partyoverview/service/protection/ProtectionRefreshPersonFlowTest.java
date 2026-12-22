package se.sundsvall.partyoverview.service.protection;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.stream.Stream;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.aop.framework.Advised;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.AddressType;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.integration.exception.BadRequestProblem;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.model.RegistryAnswer;

import static java.sql.Connection.TRANSACTION_READ_COMMITTED;
import static java.time.temporal.ChronoUnit.MICROS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POPULATION_REGISTRATION_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.SEPARATE_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.PROTECTED_REGISTRATION;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;
import static se.sundsvall.partyoverview.service.message.MessageTestData.MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OWNER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P1;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P2;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P3;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P4;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOLE_TRADER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOURCE;

/**
 * The nightly check's passes over {@code registry_person}: the rows that nothing points at or that are missing, and
 * the persons that are looked up in Citizen (§5.4).
 */
@ExtendWith(OutputCaptureExtension.class)
class ProtectionRefreshPersonFlowTest extends AbstractProtectionRefreshFlowTest {

	@Test
	void aCustomerWhosePersonIsUnknownGetsTheRegistryLevelAndCitizensValues() {
		final var p1 = privateCustomer(P1, UNKNOWN);
		insertRegistryPerson(P1, UNKNOWN);
		citizens.put(P1, new Citizen(P1, PROTECTED_REGISTRATION, "N", "J", null, List.of()));
		final var before = Instant.now();

		run();

		assertThat(registryPerson(P1))
			.containsEntry("protection", "PROTECTED_REGISTRATION")
			.containsEntry("classified", "N")
			.containsEntry("protected_nr", "J");
		assertThat(instant(registryPerson(P1).get("checked"))).isBetween(before.minusMillis(1), Instant.now());
		assertThat(customer(P1)).containsEntry("protection_level", "PROTECTED_REGISTRATION");
		assertThat(logRows(MUNICIPALITY_ID, P1)).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("outcome", "PROTECTION_CHANGED")
			.containsEntry("channel", "SCHEDULER")
			.containsEntry("protection_level", "PROTECTED_REGISTRATION"));
		assertThat(marks()).containsOnly(entry(p1, false));
		assertThat(transactionActiveOnCalls).containsOnly(false);
	}

	/**
	 * Citizen answers 400 for every call with P1. The first batch, with P1 and P2, is split, so that P2 and P3 are still
	 * checked, and only P1 fails and is named.
	 */
	@Test
	void aPersonThatCitizenAnswers400ForIsNamedAndTheOthersAreChecked(final CapturedOutput output) {
		Stream.of(P1, P2, P3).forEach(partyId -> privateCustomer(partyId, UNKNOWN));
		insertRegistryPersonWithId("00000000-0000-4000-8000-000000000001", P1, UNKNOWN);
		insertRegistryPersonWithId("00000000-0000-4000-8000-000000000002", P2, UNKNOWN);
		insertRegistryPersonWithId("00000000-0000-4000-8000-000000000003", P3, UNKNOWN);
		Stream.of(P1, P2, P3).forEach(partyId -> citizenLevels.put(partyId, NONE));
		citizenFailures.put(P1, new BadRequestProblem("citizen answered 400 Bad Request"));

		assertThatThrownBy(this::run).hasMessage("Failures in the nightly check: 1. What failed is tried again in the next run. Failed partyIds: " + P1);

		assertThat(registryPerson(P1)).containsEntry("checked", null);
		Stream.of(P2, P3).forEach(partyId -> assertThat(registryPerson(partyId)).containsEntry("protection", "NONE"));
		assertThat(citizenCalls).extracting(CitizenCall::partyIds).containsExactly(Set.of(P1, P2), Set.of(P1), Set.of(P2), Set.of(P3));
		assertThat(output)
			.contains("A person (partyId " + P1 + ") in the nightly check's pass over persons failed (citizen answered 400 Bad Request) and is skipped until the next run")
			.doesNotContain(P2, P3);
	}

	/**
	 * P1 and P2 are in the same batch but in different municipalities. A 4xx other than 400 for P1's municipality is not
	 * split and names nobody, and P2 is still checked.
	 */
	@Test
	void another4xxSkipsOnlyTheMunicipalitysPersonsInTheBatch(final CapturedOutput output) {
		Stream.of(P1, P2).forEach(partyId -> privateCustomer(partyId, UNKNOWN));
		insertRegistryPersonWithId("00000000-0000-4000-8000-000000000001", P1, UNKNOWN);
		insertRegistryPersonWithId("00000000-0000-4000-8000-000000000002", P2, UNKNOWN);
		jdbcTemplate.update("update registry_person set municipality_id = ? where party_id = ?", OTHER_MUNICIPALITY_ID, P2);
		Stream.of(P1, P2).forEach(partyId -> citizenLevels.put(partyId, NONE));
		citizenFailures.put(P1, new ClientProblem(BAD_GATEWAY, "citizen answered 404 Not Found"));

		assertThatThrownBy(this::run).hasMessage("Failures in the nightly check: 1. What failed is tried again in the next run");

		assertThat(registryPerson(P1)).containsEntry("checked", null);
		assertThat(registryPerson(P2)).containsEntry("protection", "NONE");
		assertThat(citizenCalls).hasSize(2);
		assertThat(output)
			.contains("A batch in the nightly check's pass over persons failed (citizen answered 404 Not Found) and is skipped until the next run")
			.doesNotContain(P1, P2);
	}

	/**
	 * The rows are read in id order, so P1 and P2 are in the first batch and P3 in the second. Citizen does not answer for
	 * the first batch, whose rows are left as they are and are checked in the next run.
	 */
	@Test
	void aBatchThatCitizenDoesNotAnswerForIsLeftAsItIsAndTheOtherBatchesRun(final CapturedOutput output) {
		Stream.of(P1, P2, P3).forEach(partyId -> privateCustomer(partyId, UNKNOWN));
		insertRegistryPersonWithId("00000000-0000-4000-8000-000000000001", P1, UNKNOWN);
		insertRegistryPersonWithId("00000000-0000-4000-8000-000000000002", P2, UNKNOWN);
		insertRegistryPersonWithId("00000000-0000-4000-8000-000000000003", P3, UNKNOWN);
		Stream.of(P1, P2, P3).forEach(partyId -> citizenLevels.put(partyId, NONE));
		citizenFailures.put(P1, new ServerProblem(BAD_GATEWAY, "5xx"));

		run();

		Stream.of(P1, P2).forEach(partyId -> {
			assertThat(registryPerson(partyId)).containsEntry("protection", "UNKNOWN").containsEntry("checked", null);
			assertThat(customer(partyId)).containsEntry("protection_level", "UNKNOWN");
		});
		assertThat(registryPerson(P3)).containsEntry("protection", "NONE");
		assertThat(customer(P3)).containsEntry("protection_level", "NONE");
		assertThat(output)
			.contains("Citizen did not answer in the nightly check's pass over persons. Lookups concerned: 2. They are made again in the next run")
			.doesNotContain(P1, P2, "batch in the nightly check");

		citizenFailures.clear();
		citizenCalls.clear();
		run();

		assertThat(citizenAskedFor()).containsExactlyInAnyOrder(P1, P2, P3);
		Stream.of(P1, P2).forEach(partyId -> assertThat(customer(partyId)).containsEntry("protection_level", "NONE"));
	}

	/**
	 * Every row whose {@code checked} is missing or older than the run's start is looked up, with one call per
	 * municipality of the rows in each batch.
	 */
	@Test
	void citizenIsCalledOncePerMunicipalityInEachBatchWithTheRowsMunicipality() {
		privateCustomer(P1, NONE);
		insertRegistryPersonWithId("00000000-0000-4000-8000-000000000001", P1, NONE);
		insertEngagement(insertCustomer(OTHER_MUNICIPALITY_ID, P2, "PRIVATE", NONE, P2), "errand-p2");
		insertRegistryPersonWithId("00000000-0000-4000-8000-000000000002", P2, NONE);
		jdbcTemplate.update("update registry_person set municipality_id = ? where party_id = ?", OTHER_MUNICIPALITY_ID, P2);
		setChecked(P2, Instant.now().minus(Duration.ofDays(1)));
		privateCustomer(P3, NONE);
		insertRegistryPersonWithId("00000000-0000-4000-8000-000000000003", P3, NONE);
		setChecked(P3, Instant.now().minus(Duration.ofMinutes(1)));
		Stream.of(P1, P2, P3).forEach(partyId -> citizenLevels.put(partyId, NONE));

		run();

		assertThat(citizenCalls).containsExactlyInAnyOrder(
			new CitizenCall(MUNICIPALITY_ID, Set.of(P1)),
			new CitizenCall(OTHER_MUNICIPALITY_ID, Set.of(P2)),
			new CitizenCall(MUNICIPALITY_ID, Set.of(P3)));
	}

	/**
	 * The person's customers in two municipalities and the sole trader the person owns are locked in partyId order, in a
	 * transaction with READ COMMITTED, and get the new level.
	 */
	@Test
	void theCustomersThatPointAtThePersonAreLockedInPartyIdOrderAndGetTheNewLevel() {
		final var customers = List.of(privateCustomer(OWNER, NONE), insertCustomer(OTHER_MUNICIPALITY_ID, OWNER, "PRIVATE", NONE, OWNER),
			insertCompany(SOLE_TRADER, OWNER, false));
		insertEngagement(customers.get(1), "errand-other");
		insertEngagement(customers.get(2), "errand-sole-trader");
		setNameFromASource(customers.get(2), "Firman");
		jdbcTemplate.update("insert into enterprise_profile (customer_id, content_hash, created, fetched) values (?, 'stored', now(6), now(6))", customers.get(2));
		insertRegistryPerson(OWNER, NONE);
		citizenLevels.put(OWNER, SECRECY_MARKING);
		final var locked = Collections.synchronizedList(new ArrayList<String>());
		final var isolation = Collections.synchronizedList(new ArrayList<Object>());
		final MethodInterceptor recordLocks = invocation -> {
			if ("findForUpdateByMunicipalityIdAndPartyId".equals(invocation.getMethod().getName())) {
				locked.add(invocation.getArguments()[1] + "/" + invocation.getArguments()[0]);
				isolation.add(TransactionSynchronizationManager.getCurrentTransactionIsolationLevel());
				isolation.add(jdbcTemplate.queryForObject("select @@tx_isolation", String.class));
			}
			return invocation.proceed();
		};
		final var advised = (Advised) customerRepository;
		advised.addAdvice(0, recordLocks);
		try {
			run();
		} finally {
			advised.removeAdvice(recordLocks);
		}

		assertThat(locked).containsExactly(OWNER + "/" + MUNICIPALITY_ID, OWNER + "/" + OTHER_MUNICIPALITY_ID, SOLE_TRADER + "/" + MUNICIPALITY_ID);
		assertThat(isolation).containsOnly(TRANSACTION_READ_COMMITTED, "READ-COMMITTED");
		assertThat(customer(OWNER)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(customer(OTHER_MUNICIPALITY_ID, OWNER)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(customer(SOLE_TRADER)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(logRows(OTHER_MUNICIPALITY_ID, OWNER)).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("outcome", "PROTECTION_CHANGED")
			.containsEntry("channel", "SCHEDULER"));
		assertThat(outcomes(OWNER)).containsExactly("PROTECTION_CHANGED");
		assertThat(outcomes(SOLE_TRADER)).containsExactly("PROTECTION_CHANGED");
		assertThat(marks()).containsOnly(entry(customers.get(0), false), entry(customers.get(1), false), entry(customers.get(2), false));
	}

	/**
	 * Another transaction holds the lock on the person's customer in another municipality, and then locks the person's
	 * row. The nightly check waits for the customer before it locks the row, so the two do not deadlock.
	 */
	@Test
	void theCustomersAreLockedBeforeThePersonsRow(final CapturedOutput output) throws Exception {
		privateCustomer(P1, NONE);
		final var otherCustomer = insertCustomer(OTHER_MUNICIPALITY_ID, P1, "PRIVATE", NONE, P1);
		insertEngagement(otherCustomer, "errand-other");
		insertRegistryPerson(P1, NONE);
		citizenLevels.put(P1, SECRECY_MARKING);

		final var release = new CountDownLatch(1);
		final var holder = holdLock(LOCK_CUSTOMER, otherCustomer, release,
			() -> jdbcTemplate.queryForList("select party_id from registry_person where party_id = ? for update", P1));
		try {
			final var refresh = CompletableFuture.runAsync(this::run);
			awaitWaiting(WAITS_FOR_A_CUSTOMER, 1);
			release.countDown();
			holder.get(30, SECONDS);
			refresh.get(30, SECONDS);
		} finally {
			release.countDown();
		}

		assertThat(output).doesNotContain("The transaction failed");
		assertThat(customer(P1)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(customer(OTHER_MUNICIPALITY_ID, P1)).containsEntry("protection_level", "SECRECY_MARKING");
	}

	/**
	 * The customer's level does not match the person's row, and Citizen's answer leaves the row as it is.
	 */
	@Test
	void aCustomerWhoseLevelDoesNotMatchThePersonsRowGetsTheRightLevel() {
		privateCustomer(P1, SECRECY_MARKING);
		insertRegistryPerson(P1, NONE);
		setChecked(P1, Instant.now().minus(Duration.ofDays(1)));
		citizenLevels.put(P1, NONE);

		run();

		assertThat(registryPerson(P1)).containsEntry("protection", "NONE");
		assertThat(customer(P1)).containsEntry("protection_level", "NONE");
		assertThat(outcomes(P1)).containsExactly("PROTECTION_CHANGED");
	}

	/**
	 * The newer check is written first. The older one changes neither the person's row nor the customer's level.
	 */
	@Test
	void twoChecksWrittenInReverseOrderGiveTheLevelOfTheLaterCall() {
		privateCustomer(P1, UNKNOWN);
		insertRegistryPerson(P1, UNKNOWN);
		final var older = OffsetDateTime.now().minusSeconds(10).truncatedTo(MICROS);
		final var newer = older.plusSeconds(1);
		final var context = LogContext.scheduler(REQUEST_ID);

		write(context, new PersonAnswer(P1, MUNICIPALITY_ID, new RegistryAnswer(SECRECY_MARKING, null, null, newer), null));
		write(context, new PersonAnswer(P1, MUNICIPALITY_ID, new RegistryAnswer(NONE, null, null, older), null));

		assertThat(registryPerson(P1)).containsEntry("protection", "SECRECY_MARKING");
		assertThat(instant(registryPerson(P1).get("checked"))).isEqualTo(newer.toInstant());
		assertThat(customer(P1)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(outcomes(P1)).containsExactly("PROTECTION_CHANGED");
	}

	/**
	 * P1 has neither name nor address and becomes protected. P2 has a name and an address from a message. P3's level
	 * does not change. The sole trader never gets its owner's name or address.
	 */
	@Test
	void aPrivateCustomerWithoutNameAndAddressGetsThemFromCitizen() {
		final var p1 = privateCustomer(P1, NONE);
		insertRegistryPerson(P1, NONE);
		citizens.put(P1, new Citizen(P1, SECRECY_MARKING, null, null, "Anna Andersson", List.of(address(POPULATION_REGISTRATION_ADDRESS, "Storgatan 1"))));
		final var p2 = privateCustomer(P2, NONE);
		setNameFromASource(p2, "Bertil från meddelandet");
		insertAddress(p2, POSTAL_ADDRESS, "Box 9");
		final var p2SourceModified = customer(P2).get("name_address_source_modified");
		insertRegistryPerson(P2, NONE);
		citizens.put(P2, new Citizen(P2, NONE, null, null, "Bertil Bertilsson", List.of(address(POPULATION_REGISTRATION_ADDRESS, "Vägen 2"))));
		final var p3 = privateCustomer(P3, NONE);
		insertRegistryPerson(P3, NONE);
		citizens.put(P3, new Citizen(P3, NONE, null, null, "Cecilia Carlsson", List.of()));
		final var soleTrader = insertCompany(SOLE_TRADER, OWNER, false);
		insertEngagement(soleTrader, "errand-sole-trader");
		insertRegistryPerson(OWNER, NONE);
		citizens.put(OWNER, new Citizen(OWNER, NONE, null, null, "Ägaren", List.of(address(POPULATION_REGISTRATION_ADDRESS, "Hemvägen 1"))));
		final var before = Instant.now();

		run();

		assertThat(customer(P1))
			.containsEntry("name", "Anna Andersson")
			.containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(instant(customer(P1).get("name_address_source_modified"))).isBetween(before.minusMillis(1), Instant.now());
		assertThat(customerAddresses(P1)).containsExactly("POPULATION_REGISTRATION_ADDRESS:Storgatan 1");
		assertThat(logRows(MUNICIPALITY_ID, P1)).extracting(row -> row.get("outcome") + ":" + row.get("channel"))
			.containsExactlyInAnyOrder("PROTECTION_CHANGED:SCHEDULER", "NAME_ADDRESS_FILLED:SCHEDULER");
		assertThat(customer(P2))
			.containsEntry("name", "Bertil från meddelandet")
			.containsEntry("name_address_source_modified", p2SourceModified);
		assertThat(customerAddresses(P2)).containsExactly("POPULATION_REGISTRATION_ADDRESS:Vägen 2", "POSTAL_ADDRESS:Box 9");
		assertThat(outcomes(P2)).containsExactly("CITIZEN_ADDRESS_UPDATED");
		assertThat(customer(P3)).containsEntry("name", "Cecilia Carlsson");
		assertThat(outcomes(P3)).containsExactly("NAME_ADDRESS_FILLED");
		assertThat(customer(SOLE_TRADER)).containsEntry("name", null);
		assertThat(customerAddresses(SOLE_TRADER)).isEmpty();
		assertThat(outcomes(SOLE_TRADER)).isEmpty();
		assertThat(marks()).contains(entry(p1, false), entry(p2, false), entry(p3, false));
	}

	static Stream<Arguments> citizenAddresses() {
		return Stream.of(
			arguments("a new separate address replaces the population registration address", POPULATION_REGISTRATION_ADDRESS, List.of(address(SEPARATE_ADDRESS, "Box 1")),
				List.of("POSTAL_ADDRESS:Box 9", "SEPARATE_ADDRESS:Box 1"), List.of("CITIZEN_ADDRESS_UPDATED")),
			arguments("a removed separate address gives the population registration address back", SEPARATE_ADDRESS,
				List.of(address(POPULATION_REGISTRATION_ADDRESS, "Gamla vägen 1")), List.of("POPULATION_REGISTRATION_ADDRESS:Gamla vägen 1", "POSTAL_ADDRESS:Box 9"), List.of("CITIZEN_ADDRESS_UPDATED")),
			arguments("a person without an address gives a customer without one from Citizen", POPULATION_REGISTRATION_ADDRESS, List.of(), List.of("POSTAL_ADDRESS:Box 9"), List.of("CITIZEN_ADDRESS_UPDATED")),
			arguments("an unchanged address gives no row", POPULATION_REGISTRATION_ADDRESS, List.of(address(POPULATION_REGISTRATION_ADDRESS, "Gamla vägen 1")),
				List.of("POPULATION_REGISTRATION_ADDRESS:Gamla vägen 1", "POSTAL_ADDRESS:Box 9"), List.of()),
			// The person's status is unknown without a record
			arguments("a person without a record changes no address", POPULATION_REGISTRATION_ADDRESS, null, List.of("POPULATION_REGISTRATION_ADDRESS:Gamla vägen 1",
				"POSTAL_ADDRESS:Box 9"), List.of("PROTECTION_CHANGED")));
	}

	/**
	 * The customer has a name and an address from a message, which are kept, and an address from Citizen.
	 */
	@ParameterizedTest(name = "{0}")
	@MethodSource("citizenAddresses")
	void aPrivateCustomersAddressFromCitizenFollowsTheAnswer(final String description, final AddressType stored, final List<AddressEmbeddable> answer,
		final List<String> expected, final List<String> outcomes) {
		final var p1 = privateCustomer(P1, NONE);
		setNameFromASource(p1, "Anna från meddelandet");
		insertAddress(p1, POSTAL_ADDRESS, "Box 9");
		insertAddress(p1, stored, stored == SEPARATE_ADDRESS ? "Box 1" : "Gamla vägen 1");
		final var sourceModified = customer(P1).get("name_address_source_modified");
		insertRegistryPerson(P1, NONE);
		if (answer != null) {
			citizens.put(P1, new Citizen(P1, NONE, null, null, "Anna Andersson", answer));
		}

		run();

		assertThat(customerAddresses(P1)).containsExactlyElementsOf(expected);
		assertThat(customer(P1))
			.containsEntry("name", "Anna från meddelandet")
			.containsEntry("name_address_source_modified", sourceModified);
		assertThat(logRows(MUNICIPALITY_ID, P1)).extracting(row -> row.get("outcome") + ":" + row.get("channel"))
			.containsExactlyElementsOf(outcomes.stream().map(outcome -> outcome + ":SCHEDULER").toList());
		assertThat(marks()).hasSize(outcomes.size());
	}

	/**
	 * The sole trader becomes protected through its owner. Its name, address, contact rows and profile are kept as they
	 * are.
	 */
	@Test
	void aCustomerThatBecomesProtectedKeepsWhatItHas() {
		final var soleTrader = insertCompany(SOLE_TRADER, OWNER, false);
		insertEngagement(soleTrader, "errand-sole-trader");
		setNameFromASource(soleTrader, "Firman");
		insertAddress(soleTrader, POSTAL_ADDRESS, "Box 3");
		jdbcTemplate.update("insert into enterprise_profile (customer_id, content_hash, created, fetched) values (?, 'stored', now(6), now(6))", soleTrader);
		jdbcTemplate.update("""
			insert into contact (id, customer_id, source, contact_type, name, version, created)
			values (uuid(), ?, ?, 'CUSTOMER', 'Firman', 0, now(6))
			""", soleTrader, SOURCE);
		insertContact(soleTrader, SOURCE, P4);
		insertRegistryPerson(P4, NONE);
		citizenLevels.put(P4, NONE);
		insertRegistryPerson(OWNER, NONE);
		citizens.put(OWNER, new Citizen(OWNER, SECRECY_MARKING, null, null, "Ägaren", List.of()));
		final var customerBefore = customer(SOLE_TRADER);
		final var contactsBefore = contacts(SOLE_TRADER);
		final var profileBefore = profile(SOLE_TRADER);

		run();

		final var customerAfter = customer(SOLE_TRADER);
		assertThat(customerAfter)
			.containsEntry("protection_level", "SECRECY_MARKING")
			.containsEntry("name", customerBefore.get("name"))
			.containsEntry("name_address_source_modified", customerBefore.get("name_address_source_modified"));
		assertThat(customerAddresses(SOLE_TRADER)).containsExactly("POSTAL_ADDRESS:Box 3");
		assertThat(contacts(SOLE_TRADER)).isEqualTo(contactsBefore);
		assertThat(profile(SOLE_TRADER)).isEqualTo(profileBefore);
		assertThat(outcomes(SOLE_TRADER)).containsExactly("PROTECTION_CHANGED");
		assertThat(marks()).containsOnly(entry(soleTrader, false));
	}

	/**
	 * P2 has no customer and no contact row. P3 is only a contact person from REST at P1. P4's customer and the contact
	 * row that points at OWNER have no rows, which are created and checked in the same run.
	 */
	@Test
	void unreferencedRowsAreDeletedAndMissingRowsCreatedBeforeThePersonsAreLookedUp() {
		final var p1 = privateCustomer(P1, NONE);
		insertRegistryPerson(P1, NONE);
		insertRegistryPerson(P2, NONE);
		insertContact(p1, "REST", P3);
		insertRegistryPerson(P3, NONE);
		privateCustomer(P4, NONE);
		insertContact(p1, SOURCE, OWNER);
		Stream.of(P1, P2, P3, P4, OWNER).forEach(partyId -> citizenLevels.put(partyId, NONE));

		run();

		assertThat(registryPerson(P1)).isNotNull();
		assertThat(registryPerson(P2)).isNull();
		assertThat(registryPerson(P3)).containsEntry("protection", "NONE");
		assertThat(registryPerson(P4)).containsEntry("protection", "NONE");
		assertThat(registryPerson(OWNER)).containsEntry("protection", "NONE");
		assertThat(customer(P4)).containsEntry("protection_level", "NONE");
		// The customer is UNKNOWN from when the row is created until the person is checked
		assertThat(logRows(MUNICIPALITY_ID, P4)).extracting(row -> row.get("protection_level")).containsExactlyInAnyOrder("UNKNOWN", "NONE");
		assertThat(citizenAskedFor()).containsExactlyInAnyOrder(P1, P3, P4, OWNER);
	}

	/**
	 * The flags are longer than their columns, which they are shortened to, and the batch does not fail.
	 */
	@Test
	void citizensValuesLongerThanTheColumnsAreShortenedAndLogged(final CapturedOutput output) {
		privateCustomer(P1, NONE);
		insertRegistryPerson(P1, NONE);
		citizens.put(P1, new Citizen(P1, SECRECY_MARKING, "J".repeat(40), null, null, List.of()));

		run();

		assertThat(registryPerson(P1))
			.containsEntry("classified", "J".repeat(32))
			.containsEntry("protection", "SECRECY_MARKING");
		assertThat(customer(P1)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(output)
			.contains("Citizen's classified has 40 characters and is shortened to 32")
			.doesNotContain(P1, "batch in the nightly check");
	}

	/**
	 * Writes an answer as the nightly check does, in a transaction of its own.
	 */
	private void write(final LogContext context, final PersonAnswer answer) {
		deadlockRetry.execute(() -> {
			protectionRefreshWriter.writePersons(context, List.of(answer));
			return null;
		});
	}

	/**
	 * Inserts a private customer that has an engagement, so that the cleanup keeps it.
	 *
	 * @return the customer's id
	 */
	private String privateCustomer(final String partyId, final ProtectionLevel level) {
		final var id = insertCustomer(MUNICIPALITY_ID, partyId, "PRIVATE", level, partyId);
		insertEngagement(id, "errand-" + partyId);
		return id;
	}
}
