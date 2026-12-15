package se.sundsvall.partyoverview.service.message;

import generated.se.sundsvall.partyoverview.ObjectMessage;
import generated.se.sundsvall.partyoverview.Party;
import generated.se.sundsvall.partyoverview.PartyType;
import generated.se.sundsvall.partyoverview.Protection;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static generated.se.sundsvall.partyoverview.AddressType.POSTAL_ADDRESS;
import static generated.se.sundsvall.partyoverview.AddressType.VISITING_ADDRESS;
import static generated.se.sundsvall.partyoverview.ContactChannelType.EMAIL;
import static generated.se.sundsvall.partyoverview.ContactChannelType.PHONE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.COMPANY;
import static se.sundsvall.partyoverview.service.message.MessageTestData.MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OBJECT_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.ORGANIZATION_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_OBJECT_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_ORGANIZATION_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P1;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P2;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P3;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P4;
import static se.sundsvall.partyoverview.service.message.MessageTestData.PERSONAL_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOLE_TRADER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.UNKNOWN_PERSONAL_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.address;
import static se.sundsvall.partyoverview.service.message.MessageTestData.channel;
import static se.sundsvall.partyoverview.service.message.MessageTestData.customerDelete;
import static se.sundsvall.partyoverview.service.message.MessageTestData.customerUpdate;
import static se.sundsvall.partyoverview.service.message.MessageTestData.legalEntity;
import static se.sundsvall.partyoverview.service.message.MessageTestData.legalIdParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.partyWithoutId;
import static se.sundsvall.partyoverview.service.message.MessageTestData.privateParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.update;

/**
 * The acceptance criteria of the {@code CUSTOMER} messages: the version guard, the customer's own contact rows and
 * protection from the sources, the deletion of the customer and of the person's contact rows at other customers, and
 * the messages that are ignored.
 */
@ExtendWith(OutputCaptureExtension.class)
class MessageFlowCustomerTest extends AbstractMessageFlowTest {

	/**
	 * Each cell of the version matrix for a customer, which an errand has created. An active row is reached with an
	 * {@code UPDATE} with version 5 whose party has only a legalId, and the message under test has the partyId it maps
	 * to. A deleted row is reached with a {@code DELETE} with version 5, after which the errand creates the customer again.
	 */
	static Stream<Arguments> versionGuard() {
		return Stream.of(
			arguments("missing", "UPDATE", 1, 1L, false, "CUSTOMER_UPDATED"),
			arguments("missing", "DELETE", 1, 1L, true, "CUSTOMER_DELETED"),
			arguments("active", "UPDATE", 4, 5L, false, "STALE_MESSAGE_IGNORED"),
			arguments("active", "UPDATE", 5, 5L, false, "CUSTOMER_UPDATED"),
			arguments("active", "UPDATE", 6, 6L, false, "CUSTOMER_UPDATED"),
			arguments("active", "DELETE", 4, 5L, false, "STALE_MESSAGE_IGNORED"),
			arguments("active", "DELETE", 5, 5L, true, "CUSTOMER_DELETED"),
			arguments("deleted", "UPDATE", 5, 5L, true, "STALE_MESSAGE_IGNORED"),
			arguments("deleted", "UPDATE", 6, 6L, false, "CUSTOMER_UPDATED"),
			arguments("deleted", "DELETE", 4, 5L, true, "STALE_MESSAGE_IGNORED"),
			arguments("deleted", "DELETE", 5, 5L, true, "CUSTOMER_DELETED"),
			arguments("deleted", "DELETE", 6, 6L, true, "CUSTOMER_DELETED"));
	}

	@ParameterizedTest(name = "{0} row, {1} with version {2}")
	@MethodSource("versionGuard")
	void appliesTheVersionGuardKeyedOnThePartyId(final String stored, final String operation, final long version, final long storedVersion,
		final boolean storedDeleted, final String expectedOutcome) {
		citizenLevels.put(P1, NONE);
		personPartyIds.put(PERSONAL_NUMBER, P1);
		handle(update(1, privateParty(P1, "APPLICANT")));
		if (!"missing".equals(stored)) {
			handle(customerUpdate(5, legalIdParty(PartyType.PRIVATE, PERSONAL_NUMBER)));
		}
		if ("deleted".equals(stored)) {
			handle(customerDelete(5, privateParty(P1)));
			handle(update(2, privateParty(P1, "APPLICANT")));
		}

		final var messageId = handle("UPDATE".equals(operation) ? customerUpdate(version, privateParty(P1)) : customerDelete(version, privateParty(P1)));

		assertThat(outcomes(P1, messageId)).containsExactly(expectedOutcome);
		if ("CUSTOMER_DELETED".equals(expectedOutcome)) {
			assertThat(customer(P1)).isNull();
		} else {
			assertThat(customer(P1)).isNotNull();
		}
		assertThat(sourceObject(SOURCE, P1))
			.containsEntry("object_type", "CUSTOMER")
			.containsEntry("version", storedVersion)
			.containsEntry("deleted", storedDeleted);
	}

	@Test
	void eachSourceHasItsOwnVersion() {
		handle(customerUpdate(5, privateParty(P1)));

		final var messageId = handle(OTHER_SOURCE, customerUpdate(1, privateParty(P1)));

		assertThat(outcomes(P1, messageId)).containsExactly("CUSTOMER_UPDATED");
		assertThat(sourceObject(SOURCE, P1)).containsEntry("version", 5L);
		assertThat(sourceObject(OTHER_SOURCE, P1)).containsEntry("version", 1L);
	}

	@Test
	void anUpdateCreatesTheCustomerAndIsLogged() {
		citizenLevels.put(P1, NONE);

		final var messageId = handle(customerUpdate(1, privateParty(P1).withName(" Anna ")
			.withAddresses(new ArrayList<>(List.of(address(POSTAL_ADDRESS, "Post 1"))))
			.withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "anna@x.se"))))));

		assertThat(customer(P1))
			.containsEntry("party_type", "PRIVATE")
			.containsEntry("name", "Anna")
			.containsEntry("registry_party_id", P1)
			.containsEntry("protection_level", "NONE");
		assertThat(customerAddresses(P1)).containsExactly("POSTAL_ADDRESS:Post 1");
		assertThat(ownContacts(P1)).containsExactly(SOURCE + " MY_NS CUSTOMER [EMAIL:anna@x.se]");
		assertThat(registryPerson(P1)).containsEntry("protection", "NONE");
		assertThat(logRows(MUNICIPALITY_ID, P1)).extracting(row -> row.get("outcome")).containsExactlyInAnyOrder("CUSTOMER_CREATED", "CUSTOMER_UPDATED");
		assertThat(logRows(MUNICIPALITY_ID, P1)).allSatisfy(row -> {
			assertThat(row)
				.containsEntry("message_id", messageId)
				.containsEntry("request_id", REQUEST_ID)
				.containsEntry("channel", "MESSAGE")
				.containsEntry("source", SOURCE)
				.containsEntry("object_type", "CUSTOMER")
				.containsEntry("object_id", null)
				.containsEntry("operation", "UPDATE")
				.containsEntry("source_version", 1L);
		});
		assertThat(marks()).containsOnlyKeys(customerId(P1));
	}

	@Test
	void aNewCompanyIsLookedUpLikeAnyNewCustomer() {
		enterprisePartyIds.put(ORGANIZATION_NUMBER, COMPANY);
		legalEntities.put(COMPANY, legalEntity(COMPANY, ORGANIZATION_NUMBER));

		handle(customerUpdate(1, legalIdParty(PartyType.ENTERPRISE, ORGANIZATION_NUMBER).withName("Företaget AB")));

		assertThat(customer(COMPANY))
			.containsEntry("party_type", "ENTERPRISE")
			.containsEntry("name", "Företaget AB")
			.containsEntry("registry_party_id", null)
			.containsEntry("registry_party_unknown", false)
			.containsEntry("protection_level", "NONE");
		assertThat(jdbcTemplate.queryForObject("select count(*) from enterprise_profile where customer_id = ?", Integer.class, customerId(COMPANY))).isEqualTo(1);
		assertNoNumberIsStored(ORGANIZATION_NUMBER);
	}

	/**
	 * The customer has a contact row on its engagement, an own row from the other source without namespace, a contact
	 * person from REST and an officer from LegalEntity.
	 */
	@Test
	void anUpdateReplacesOnlyTheSourcesOwnContactRow() {
		handle(update(1, privateParty(P1, "APPLICANT").withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "errand@x.se"))))));
		handle(OTHER_SOURCE, customerUpdate(1, privateParty(P1).withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "other@x.se"))))).withNamespace(null));
		insertContact(customerId(P1), "REST", P2);
		insertContact(customerId(P1), "LEGAL_ENTITY", P3);
		handle(customerUpdate(1, privateParty(P1).withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "a@x.se"))))));
		final var kept = List.of(OTHER_SOURCE + " null CUSTOMER [EMAIL:other@x.se]", "REST null CONTACT_PERSON []", "LEGAL_ENTITY null CONTACT_PERSON []");

		handle(customerUpdate(2, privateParty(P1).withContactChannels(new ArrayList<>(List.of(channel(PHONE, "070"), channel(EMAIL, "b@x.se"))))));

		assertThat(ownContacts(P1)).containsExactlyInAnyOrderElementsOf(concat(kept, SOURCE + " MY_NS CUSTOMER [EMAIL:b@x.se, PHONE:070]"));
		assertThat(contacts(P1)).filteredOn(row -> row.get("engagement_id") != null).singleElement().satisfies(row -> {
			assertThat(row).containsEntry("source", SOURCE);
			assertThat(channels(row.get("id"))).containsExactly("EMAIL:errand@x.se");
		});

		handle(customerUpdate(3, privateParty(P1)));

		assertThat(ownContacts(P1)).containsExactlyInAnyOrderElementsOf(kept);
		assertThat(contacts(P1)).filteredOn(row -> row.get("engagement_id") != null).hasSize(1);
	}

	@Test
	void theOwnContactRowGetsTheMessagesNamespaceOrIsGlobal() {
		handle(customerUpdate(1, privateParty(P1).withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "anna@x.se"))))));
		assertThat(ownContacts(P1)).containsExactly(SOURCE + " MY_NS CUSTOMER [EMAIL:anna@x.se]");

		handle(customerUpdate(2, privateParty(P1).withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "anna@x.se"))))).withNamespace(null));
		assertThat(ownContacts(P1)).containsExactly(SOURCE + " null CUSTOMER [EMAIL:anna@x.se]");
	}

	@Test
	void thePartyIsTheCustomerWhateverItsRoles() {
		citizenLevels.put(P1, NONE);

		handle(customerUpdate(1, privateParty(P1, "CONTACT", "UNKNOWN_ROLE")));

		assertThat(customer(P1)).containsEntry("party_type", "PRIVATE");
		assertThat(partyRoles("UNKNOWN_ROLE")).isEmpty();
	}

	@Test
	void theNewestNameAndAddressesWin() {
		handle(customerUpdate(2, privateParty(P1).withName("Name 2").withAddresses(new ArrayList<>(List.of(address(POSTAL_ADDRESS, "Post 2"))))));

		handle(OTHER_SOURCE, customerUpdate(1, privateParty(P1).withName("Older").withAddresses(new ArrayList<>(List.of(address(POSTAL_ADDRESS, "Old"))))));
		assertThat(customer(P1)).containsEntry("name", "Name 2");
		assertThat(customerAddresses(P1)).containsExactly("POSTAL_ADDRESS:Post 2");

		handle(customerUpdate(3, privateParty(P1).withName("Name 3").withAddresses(new ArrayList<>(List.of(address(VISITING_ADDRESS, "Besök 3"))))));
		assertThat(customer(P1)).containsEntry("name", "Name 3");
		assertThat(customerAddresses(P1)).containsExactly("VISITING_ADDRESS:Besök 3");
	}

	@Test
	void theSourcesProtectionIsSavedAndAProtectedCustomerGetsTheMessagesData() {
		citizenLevels.put(P1, NONE);

		final var messageId = handle(customerUpdate(1, privateParty(P1).withName("Anna").withProtection(Protection.PROTECTED_REGISTRATION)
			.withAddresses(new ArrayList<>(List.of(address(POSTAL_ADDRESS, "Post 1"))))
			.withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "anna@x.se"))))));

		assertThat(customer(P1))
			.containsEntry("protection_level", "PROTECTED_REGISTRATION")
			.containsEntry("name", "Anna");
		assertThat(assertedProtections(P1)).containsExactly(SOURCE + ":PROTECTED_REGISTRATION");
		assertThat(customerAddresses(P1)).containsExactly("POSTAL_ADDRESS:Post 1");
		assertThat(ownContacts(P1)).containsExactly(SOURCE + " MY_NS CUSTOMER [EMAIL:anna@x.se]");
		assertThat(registryPerson(P1)).containsEntry("protection", "NONE");
		assertThat(outcomes(P1, messageId)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "CUSTOMER_UPDATED", "PROTECTION_CHANGED");
		assertThat(logRows(MUNICIPALITY_ID, P1)).filteredOn(row -> "PROTECTION_CHANGED".equals(row.get("outcome"))).singleElement()
			.satisfies(row -> assertThat(row).containsEntry("protection_level", "PROTECTED_REGISTRATION"));
	}

	@Test
	void anUpdateWithoutProtectionRemovesOnlyTheSourcesRow() {
		citizenLevels.put(P1, NONE);
		handle(customerUpdate(1, privateParty(P1).withProtection(Protection.SECRECY_MARKING)));
		handle(OTHER_SOURCE, customerUpdate(1, privateParty(P1).withProtection(Protection.PROTECTED_REGISTRATION)));
		assertThat(customer(P1)).containsEntry("protection_level", "PROTECTED_REGISTRATION");

		final var messageId = handle(OTHER_SOURCE, customerUpdate(2, privateParty(P1)));

		assertThat(assertedProtections(P1)).containsExactly(SOURCE + ":SECRECY_MARKING");
		assertThat(customer(P1)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(outcomes(P1, messageId)).containsExactlyInAnyOrder("CUSTOMER_UPDATED", "PROTECTION_CHANGED");

		handle(customerUpdate(2, privateParty(P1).withProtection(Protection.PROTECTED_REGISTRATION)));

		assertThat(assertedProtections(P1)).containsExactly(SOURCE + ":PROTECTED_REGISTRATION");
		assertThat(customer(P1)).containsEntry("protection_level", "PROTECTED_REGISTRATION");
	}

	@Test
	void aCustomerWithCustomerDataIsNotDeletedWhenItsLastEngagementDisappears() {
		citizenLevels.put(P1, NONE);
		handle(OTHER_SOURCE, customerUpdate(1, privateParty(P1).withProtection(Protection.SECRECY_MARKING)
			.withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "anna@x.se"))))));
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "APPLICANT")));

		final var messageId = handle(update(2, privateParty(P2, "APPLICANT")));

		assertThat(outcomes(P1, messageId)).containsExactly("ENGAGEMENT_REMOVED");
		assertThat(engagement(P1, SOURCE, OBJECT_ID)).isNull();
		assertThat(customer(P1)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(assertedProtections(P1)).containsExactly(OTHER_SOURCE + ":SECRECY_MARKING");
		assertThat(ownContacts(P1)).containsExactly(OTHER_SOURCE + " MY_NS CUSTOMER [EMAIL:anna@x.se]");
	}

	/**
	 * The customer has an engagement with a contact row, its own data from both sources, a note and a contact person from
	 * REST.
	 */
	@Test
	void aDeleteDeletesTheCustomerWithEverythingItOwnsAndMakesEverySourcesRowATombstone() {
		citizenLevels.put(P1, NONE);
		handle(update(1, privateParty(P1, "APPLICANT").withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "errand@x.se"))))));
		handle(customerUpdate(1, privateParty(P1).withName("Anna").withProtection(Protection.SECRECY_MARKING)
			.withAddresses(new ArrayList<>(List.of(address(POSTAL_ADDRESS, "Post 1"))))
			.withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "anna@x.se"))))));
		handle(OTHER_SOURCE, customerUpdate(7, privateParty(P1).withProtection(Protection.PROTECTED_REGISTRATION)));
		final var p1 = customerId(P1);
		jdbcTemplate.update("insert into note (id, customer_id, body, created, created_by, version) values (uuid(), ?, 'A note', now(6), 'joe01doe', 0)", p1);
		insertContact(p1, "REST", P2);
		jdbcTemplate.update("delete from search_index_queue");

		final var messageId = handle(customerDelete(2, privateParty(P1)));

		assertThat(customer(P1)).isNull();
		assertThat(sourceObject(SOURCE, P1)).containsEntry("version", 2L).containsEntry("deleted", true);
		assertThat(sourceObject(OTHER_SOURCE, P1)).containsEntry("version", 7L).containsEntry("deleted", true);
		Stream.of("customer_address", "customer_asserted_protection", "engagement", "contact", "note")
			.forEach(table -> assertThat(jdbcTemplate.queryForObject("select count(*) from " + table + " where customer_id = ?", Integer.class, p1))
				.as(table).isZero());
		assertThat(sourceObject(SOURCE, OBJECT_ID)).containsEntry("deleted", false);
		assertThat(logRows(MUNICIPALITY_ID, P1)).filteredOn(row -> messageId.equals(row.get("message_id"))).singleElement().satisfies(row -> {
			assertThat(row)
				.containsEntry("outcome", "CUSTOMER_DELETED")
				.containsEntry("channel", "MESSAGE")
				.containsEntry("request_id", REQUEST_ID)
				.containsEntry("source", SOURCE)
				.containsEntry("object_type", "CUSTOMER")
				.containsEntry("object_id", null)
				.containsEntry("operation", "DELETE")
				.containsEntry("source_version", 2L);
		});
		assertThat(marks()).containsOnlyKeys(p1).containsEntry(p1, true);
	}

	/**
	 * An {@code UPDATE} that was sent before the {@code DELETE} but is handled after it, such as when it is moved back from
	 * a dead letter queue, does not create the customer again. A newer {@code UPDATE} does.
	 */
	@Test
	void anOlderUpdateHandledAfterTheDeleteDoesNotCreateTheCustomerAgain() {
		handle(customerDelete(3, privateParty(P1)));

		assertThat(customer(P1)).isNull();
		assertThat(outcomes(P1)).isEmpty();
		assertThat(sourceObject(SOURCE, P1)).containsEntry("version", 3L).containsEntry("deleted", true);

		final var older = handle(customerUpdate(2, privateParty(P1)));

		assertThat(outcomes(P1, older)).containsExactly("STALE_MESSAGE_IGNORED");
		assertThat(customer(P1)).isNull();

		handle(customerUpdate(4, privateParty(P1)));

		assertThat(customer(P1)).isNotNull();
		assertThat(sourceObject(SOURCE, P1)).containsEntry("version", 4L).containsEntry("deleted", false);
	}

	/**
	 * The other source's row became a tombstone with its own version when the source deleted the customer, and an errand
	 * has then created the customer again. The other source's {@code UPDATE} with that version is stale and a newer one
	 * applies, and its {@code DELETE} with that version deletes the customer, as it would without the first delete.
	 */
	@ParameterizedTest(name = "{0} with version {1}")
	@MethodSource("anotherSourceAfterTheDelete")
	void anotherSourcesMessageAfterTheDeleteIsJudgedByItsOwnVersion(final String operation, final long version, final String expectedOutcome, final long storedVersion,
		final boolean storedDeleted) {
		citizenLevels.put(P1, NONE);
		handle(OTHER_SOURCE, customerUpdate(7, privateParty(P1)));
		handle(customerDelete(3, privateParty(P1)));
		handle(update(1, privateParty(P1, "APPLICANT")));
		assertThat(sourceObject(OTHER_SOURCE, P1)).containsEntry("version", 7L).containsEntry("deleted", true);
		assertThat(customer(P1)).isNotNull();

		final var messageId = handle(OTHER_SOURCE, "UPDATE".equals(operation) ? customerUpdate(version, privateParty(P1)) : customerDelete(version, privateParty(P1)));

		assertThat(outcomes(P1, messageId)).containsExactly(expectedOutcome);
		if ("CUSTOMER_DELETED".equals(expectedOutcome)) {
			assertThat(customer(P1)).isNull();
		} else {
			assertThat(customer(P1)).isNotNull();
		}
		assertThat(sourceObject(OTHER_SOURCE, P1))
			.containsEntry("version", storedVersion)
			.containsEntry("deleted", storedDeleted);
	}

	static Stream<Arguments> anotherSourceAfterTheDelete() {
		return Stream.of(
			arguments("UPDATE", 7, "STALE_MESSAGE_IGNORED", 7L, true),
			arguments("UPDATE", 8, "CUSTOMER_UPDATED", 8L, false),
			arguments("DELETE", 6, "STALE_MESSAGE_IGNORED", 7L, true),
			arguments("DELETE", 7, "CUSTOMER_DELETED", 7L, true));
	}

	@Test
	void aTombstoneDoesNotKeepACustomerWhoseLastEngagementDisappears() {
		handle(customerUpdate(1, privateParty(P1)));
		handle(customerDelete(2, privateParty(P1)));
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "APPLICANT")));
		assertThat(customer(P1)).isNotNull();

		handle(update(2, privateParty(P2, "APPLICANT")));

		assertThat(customer(P1)).isNull();
	}

	/**
	 * P2 is a customer, and a contact person at P1 in an object from each source, at P1 from REST, at P3 from LegalEntity
	 * and at P1 in another municipality. P2 owns the sole trader, which is a contact person at P4 and whose row there has
	 * P2 as its registry_party_id.
	 */
	@Test
	void aDeleteRemovesThePersonsContactRowsAtOtherCustomersFromEverySource() {
		handle(update(1, privateParty(P2, "APPLICANT")));
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "CONTACT")).withObjectId(OTHER_OBJECT_ID));
		handle(OTHER_SOURCE, update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "CONTACT")));
		final var p1 = customerId(P1);
		final var p3 = insertCustomer(MUNICIPALITY_ID, P3, "PRIVATE", NONE, P3);
		final var otherMunicipality = insertCustomer(OTHER_MUNICIPALITY_ID, P1, "PRIVATE", NONE, P1);
		final var soleTrader = insertCustomer(MUNICIPALITY_ID, SOLE_TRADER, "ENTERPRISE", NONE, P2);
		final var p4 = insertCustomer(MUNICIPALITY_ID, P4, "PRIVATE", NONE, P4);
		insertContact(p1, "REST", P2);
		insertContact(p3, "LEGAL_ENTITY", P2);
		insertContact(otherMunicipality, SOURCE, P2);
		insertContact(p4, SOURCE, SOLE_TRADER, P2);
		jdbcTemplate.update("delete from search_index_queue");

		final var messageId = handle(customerDelete(1, privateParty(P2)));

		assertThat(customer(P2)).isNull();
		assertThat(contacts(P1)).isEmpty();
		assertThat(contacts(P3)).isEmpty();
		assertThat(jdbcTemplate.queryForObject("select count(*) from contact where customer_id = ?", Integer.class, otherMunicipality)).isEqualTo(1);
		assertThat(customer(SOLE_TRADER)).containsEntry("registry_party_id", P2);
		assertThat(contacts(P4)).singleElement().satisfies(row -> assertThat(row).containsEntry("party_id", SOLE_TRADER));
		assertThat(logRows(MUNICIPALITY_ID, P1)).filteredOn(row -> messageId.equals(row.get("message_id"))).hasSize(3).allSatisfy(row -> {
			assertThat(row)
				.containsEntry("outcome", "CONTACT_REMOVED")
				.containsEntry("channel", "MESSAGE")
				.containsEntry("request_id", REQUEST_ID)
				.containsEntry("object_type", null)
				.containsEntry("object_id", null)
				.containsEntry("operation", null)
				.containsEntry("source_version", null);
		}).extracting(row -> row.get("source")).containsExactlyInAnyOrder(SOURCE, OTHER_SOURCE, "REST");
		assertThat(logRows(MUNICIPALITY_ID, P3)).singleElement().satisfies(row -> {
			assertThat(row)
				.containsEntry("outcome", "CONTACT_REMOVED")
				.containsEntry("source", "LEGAL_ENTITY")
				.containsEntry("message_id", messageId);
		});
		assertThat(logRows(MUNICIPALITY_ID, SOLE_TRADER)).isEmpty();
		assertThat(logRows(MUNICIPALITY_ID, P4)).isEmpty();
		assertThat(marks()).containsEntry(p1, true).containsEntry(p3, true).doesNotContainKeys(soleTrader, otherMunicipality, p4);
	}

	@Test
	void aDeleteRemovesTheContactRowsAlsoWhenThePersonIsNoCustomer() {
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "CONTACT")));
		assertThat(contacts(P1)).singleElement().satisfies(row -> assertThat(row).containsEntry("party_id", P2));

		final var messageId = handle(customerDelete(1, privateParty(P2)));

		assertThat(contacts(P1)).isEmpty();
		assertThat(outcomes(P1, messageId)).containsExactly("CONTACT_REMOVED");
		assertThat(outcomes(P2)).isEmpty();
	}

	static Stream<Arguments> partiesWithoutUsableId() {
		final Function<Party, ObjectMessage> update = party -> customerUpdate(1, party);
		final Function<Party, ObjectMessage> delete = party -> customerDelete(1, party);
		return Stream.of(
			arguments("UPDATE without ids", update, partyWithoutId().withName("Anna")),
			arguments("UPDATE with a blank legalId", update, legalIdParty(PartyType.PRIVATE, "  ")),
			arguments("UPDATE with a personal number that Citizen does not know", update, legalIdParty(PartyType.PRIVATE, UNKNOWN_PERSONAL_NUMBER)),
			arguments("UPDATE with an organization number that LegalEntity does not know", update, legalIdParty(PartyType.ENTERPRISE, OTHER_ORGANIZATION_NUMBER)),
			arguments("DELETE without ids", delete, partyWithoutId().withName("Anna")),
			arguments("DELETE with a blank legalId", delete, legalIdParty(PartyType.PRIVATE, "  ")),
			arguments("DELETE with a personal number that Citizen does not know", delete, legalIdParty(PartyType.PRIVATE, UNKNOWN_PERSONAL_NUMBER)),
			arguments("DELETE with an organization number that LegalEntity does not know", delete, legalIdParty(PartyType.ENTERPRISE, OTHER_ORGANIZATION_NUMBER)));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("partiesWithoutUsableId")
	void aMessageWhosePartyHasNoUsableIdIsIgnoredWithAWarning(final String name, final Function<Party, ObjectMessage> message, final Party party,
		final CapturedOutput output) {
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "CONTACT")));
		final var logRowsBefore = jdbcTemplate.queryForObject("select count(*) from technical_log", Integer.class);
		clearInvocations(citizenIntegration);

		final var messageId = handle(message.apply(party));

		assertThat(jdbcTemplate.queryForObject("select count(*) from technical_log", Integer.class)).as(name).isEqualTo(logRowsBefore);
		assertThat(jdbcTemplate.queryForObject("select count(*) from source_object where object_type = 'CUSTOMER'", Integer.class)).isZero();
		assertThat(jdbcTemplate.queryForObject("select count(*) from customer where municipality_id = ?", Integer.class, MUNICIPALITY_ID)).isEqualTo(1);
		assertThat(contacts(P1)).hasSize(1);
		assertThat(output).contains("The CUSTOMER message " + messageId + " from " + SOURCE + " is ignored")
			.doesNotContain(UNKNOWN_PERSONAL_NUMBER, OTHER_ORGANIZATION_NUMBER);
		verify(citizenIntegration, never()).getCitizens(anyString(), anyCollection());
	}

	/**
	 * @return the customer's contact rows without an engagement, as source, namespace, contact type and channels
	 */
	private List<String> ownContacts(final String partyId) {
		return contacts(partyId).stream()
			.filter(row -> row.get("engagement_id") == null)
			.map(row -> row.get("source") + " " + row.get("namespace") + " " + row.get("contact_type") + " " + channels(row.get("id")))
			.toList();
	}

	/**
	 * @return the customer's rows in {@code customer_asserted_protection}, as source and protection, ordered by source
	 */
	private List<String> assertedProtections(final String partyId) {
		return jdbcTemplate.queryForList("""
			select concat(p.source, ':', p.protection) from customer_asserted_protection p join customer c on c.id = p.customer_id
			where c.municipality_id = ? and c.party_id = ? order by p.source
			""", String.class, MUNICIPALITY_ID, partyId);
	}

	private static List<String> concat(final List<String> list, final String element) {
		return Stream.concat(list.stream(), Stream.of(element)).toList();
	}
}
