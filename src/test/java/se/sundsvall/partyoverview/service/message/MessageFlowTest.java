package se.sundsvall.partyoverview.service.message;

import generated.se.sundsvall.partyoverview.Address;
import generated.se.sundsvall.partyoverview.PartyType;
import generated.se.sundsvall.partyoverview.Protection;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.partyoverview.integration.citizen.CitizenIntegration;
import se.sundsvall.partyoverview.integration.legalentity.LegalEntityIntegration;

import static generated.se.sundsvall.partyoverview.AddressType.INVOICE_ADDRESS;
import static generated.se.sundsvall.partyoverview.AddressType.POSTAL_ADDRESS;
import static generated.se.sundsvall.partyoverview.AddressType.VISITING_ADDRESS;
import static generated.se.sundsvall.partyoverview.ContactChannelType.EMAIL;
import static generated.se.sundsvall.partyoverview.ContactChannelType.PHONE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.COMPANY;
import static se.sundsvall.partyoverview.service.message.MessageTestData.MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OBJECT_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.ORGANIZATION_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_OBJECT_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P1;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P2;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P3;
import static se.sundsvall.partyoverview.service.message.MessageTestData.PERSONAL_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.UNKNOWN_PERSONAL_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.address;
import static se.sundsvall.partyoverview.service.message.MessageTestData.channel;
import static se.sundsvall.partyoverview.service.message.MessageTestData.delete;
import static se.sundsvall.partyoverview.service.message.MessageTestData.enterpriseParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.legalEntity;
import static se.sundsvall.partyoverview.service.message.MessageTestData.legalIdParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.partyWithoutId;
import static se.sundsvall.partyoverview.service.message.MessageTestData.privateParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.update;

/**
 * The acceptance criteria of the message flow for the version matrix, engagements, classification, contact rows, name
 * and addresses, protection from the sources, automatic deletion and the technical log.
 */
@ExtendWith(OutputCaptureExtension.class)
class MessageFlowTest extends AbstractMessageFlowTest {

	/**
	 * Each cell of the version matrix. The state before is reached with an {@code UPDATE} with version 5, followed by a
	 * {@code DELETE} with version 5 for a deleted object.
	 */
	static Stream<Arguments> versionMatrix() {
		return Stream.of(
			arguments("missing", "UPDATE", 1, 1, false, true, Set.of("CUSTOMER_CREATED", "ENGAGEMENT_CREATED"), 1),
			arguments("missing", "DELETE", 1, 1, true, false, Set.of(), 0),
			arguments("active", "UPDATE", 4, 5, false, true, Set.of("STALE_MESSAGE_IGNORED"), 1),
			arguments("active", "UPDATE", 5, 5, false, true, Set.of("ENGAGEMENT_UPDATED"), 1),
			arguments("active", "UPDATE", 6, 6, false, true, Set.of("ENGAGEMENT_UPDATED"), 2),
			arguments("active", "DELETE", 4, 5, false, true, Set.of("STALE_MESSAGE_IGNORED"), 1),
			arguments("active", "DELETE", 5, 5, true, false, Set.of("ENGAGEMENT_REMOVED", "CUSTOMER_DELETED"), 0),
			arguments("active", "DELETE", 6, 6, true, false, Set.of("ENGAGEMENT_REMOVED", "CUSTOMER_DELETED"), 0),
			arguments("deleted", "UPDATE", 4, 5, true, false, Set.of("STALE_MESSAGE_IGNORED"), 0),
			arguments("deleted", "UPDATE", 5, 5, true, false, Set.of("STALE_MESSAGE_IGNORED"), 0),
			arguments("deleted", "UPDATE", 6, 6, false, true, Set.of("CUSTOMER_CREATED", "ENGAGEMENT_CREATED"), 1),
			arguments("deleted", "DELETE", 4, 5, true, false, Set.of(), 0),
			arguments("deleted", "DELETE", 5, 5, true, false, Set.of(), 0),
			arguments("deleted", "DELETE", 6, 6, true, false, Set.of(), 0));
	}

	@ParameterizedTest(name = "{0} object, {1} with version {2}")
	@MethodSource("versionMatrix")
	void appliesTheVersionMatrix(final String stored, final String operation, final long version, final long storedVersion, final boolean deleted,
		final boolean hasEngagement, final Set<String> outcomes, final int historyRows) {
		if (!"missing".equals(stored)) {
			handle(update(5, privateParty(P1, "APPLICANT")));
		}
		if ("deleted".equals(stored)) {
			handle(delete(5));
		}

		final var messageId = handle("UPDATE".equals(operation) ? update(version, privateParty(P1, "APPLICANT")) : delete(version));

		assertThat(sourceObject(SOURCE, OBJECT_ID)).satisfies(row -> {
			assertThat(row.get("version")).isEqualTo(storedVersion);
			assertThat(row.get("deleted")).isEqualTo(deleted);
		});
		assertThat(engagement(P1, SOURCE, OBJECT_ID) != null).isEqualTo(hasEngagement);
		assertThat(outcomes(P1, messageId)).containsExactlyInAnyOrderElementsOf(outcomes);
		if (hasEngagement) {
			assertThat(history(P1, SOURCE, OBJECT_ID)).hasSize(historyRows);
		}
	}

	@Test
	void theSameMessageTwiceGivesNoDuplicatedHistory() {
		final var message = update(1, privateParty(P1, "APPLICANT"));
		final var first = handle(message);
		final var second = handle(message);

		assertThat(outcomes(P1, first)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "ENGAGEMENT_CREATED");
		assertThat(outcomes(P1, second)).containsExactly("ENGAGEMENT_UPDATED");
		assertThat(history(P1, SOURCE, OBJECT_ID)).containsExactly("Status 1");

		handle(update(2, privateParty(P1, "APPLICANT")));
		assertThat(history(P1, SOURCE, OBJECT_ID)).containsExactly("Status 1", "Status 2");
		assertThat(engagement(P1, SOURCE, OBJECT_ID).get("title")).isEqualTo("Title 2");
	}

	@Test
	void aPartyThatLeavesTheObjectLosesItsEngagementAndIsDeletedUnlessItHasANote() {
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "APPLICANT"), privateParty(P3, "APPLICANT")));
		jdbcTemplate.update("insert into note (id, customer_id, body, created, created_by, version) values (uuid(), ?, 'A note', now(6), 'joe01doe', 0)",
			customerId(P3));
		final var deletedId = customerId(P2);

		final var messageId = handle(update(2, privateParty(P1, "APPLICANT")));

		assertThat(outcomes(P2, messageId)).containsExactlyInAnyOrder("ENGAGEMENT_REMOVED", "CUSTOMER_DELETED");
		assertThat(customer(P2)).isNull();
		assertThat(outcomes(P3, messageId)).containsExactly("ENGAGEMENT_REMOVED");
		assertThat(customer(P3)).isNotNull();
		assertThat(engagement(P3, SOURCE, OBJECT_ID)).isNull();
		assertThat(marks()).containsEntry(customerId(P1), false).containsEntry(customerId(P3), false).containsEntry(deletedId, true);
	}

	@Test
	void aCustomerWithAnotherEngagementOrCustomerDataOrARestContactIsKept() {
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "APPLICANT"), privateParty(P3, "APPLICANT")));
		handle(OTHER_SOURCE, update(1, privateParty(P1, "APPLICANT")));
		jdbcTemplate.update("insert into source_object (id, municipality_id, object_type, source, object_id, version, deleted, created) values "
			+ "(uuid(), ?, 'CUSTOMER', ?, ?, 1, false, now(6))", MUNICIPALITY_ID, OTHER_SOURCE, P2);
		jdbcTemplate.update("insert into contact (id, customer_id, source, contact_type, name, version, created) values (uuid(), ?, 'REST', 'CONTACT_PERSON', 'Anna', 0, now(6))",
			customerId(P3));

		handle(update(2));

		assertThat(customer(P1)).isNotNull();
		assertThat(customer(P2)).isNotNull();
		assertThat(customer(P3)).isNotNull();
	}

	@Test
	void contactPersonsAreWrittenOnEveryCustomersEngagement() {
		legalEntities.put(COMPANY, legalEntity(COMPANY, ORGANIZATION_NUMBER));
		final var contact = privateParty(P3, "CONTACT")
			.withName(" Anna Andersson ")
			.withProtection(Protection.SECRECY_MARKING)
			.withAddresses(new ArrayList<>(List.of(address(VISITING_ADDRESS, "Torget 1"), address(POSTAL_ADDRESS, "Box 1"), address(POSTAL_ADDRESS, "Box 2"))))
			.withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "Anna@x.se"), channel(EMAIL, "anna@x.se"), channel(PHONE, "x"), channel(PHONE, "x "),
				channel(PHONE, " "))));
		final var customer = privateParty(P1, "APPLICANT")
			.withAddresses(new ArrayList<>(List.of(address(POSTAL_ADDRESS, "Storgatan 1"))))
			.withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "p1@x.se"))));

		handle(update(1, customer, contact, enterpriseParty(COMPANY, "APPLICANT")));

		assertThat(customer(P3)).isNull();
		final var p1Contacts = contacts(P1);
		assertThat(p1Contacts).hasSize(2);
		assertThat(p1Contacts.getFirst()).satisfies(own -> {
			assertThat(own.get("contact_type")).isEqualTo("CUSTOMER");
			assertThat(own.get("namespace")).isEqualTo("MY_NS");
			assertThat(own.get("source")).isEqualTo(SOURCE);
			assertThat(own.get("party_id")).isNull();
			assertThat(own.get("registry_party_id")).isNull();
			assertThat(own.get("fallback_protection")).isNull();
			assertThat(own.get("address_type")).isNull();
			assertThat(own.get("street")).isNull();
			assertThat(channels(own.get("id"))).containsExactly("EMAIL:p1@x.se");
		});
		assertThat(p1Contacts.get(1)).satisfies(row -> {
			assertThat(row.get("contact_type")).isEqualTo("CONTACT_PERSON");
			assertThat(row.get("engagement_id")).isEqualTo(engagement(P1, SOURCE, OBJECT_ID).get("id"));
			assertThat(row.get("namespace")).isEqualTo("MY_NS");
			assertThat(row.get("party_id")).isEqualTo(P3);
			assertThat(row.get("registry_party_id")).isEqualTo(P3);
			assertThat(row.get("fallback_protection")).isNull();
			assertThat(row.get("party_protection")).isEqualTo("SECRECY_MARKING");
			assertThat(row.get("name")).isEqualTo("Anna Andersson");
			assertThat(row.get("role")).isEqualTo("CONTACT");
			assertThat(row.get("address_type")).isEqualTo("POSTAL_ADDRESS");
			assertThat(row.get("street")).isEqualTo("Box 1");
			assertThat(row.get("version")).isEqualTo(0L);
			assertThat(channels(row.get("id"))).containsExactly("EMAIL:Anna@x.se", "EMAIL:anna@x.se", "PHONE:x");
		});
		assertThat(contacts(COMPANY)).singleElement().satisfies(row -> assertThat(row.get("party_id")).isEqualTo(P3));
		assertThat(registryPerson(P3)).isNotNull();
	}

	@Test
	void anObjectWithoutCustomerGivesNoContactRow() {
		handle(update(1, privateParty(P3, "CONTACT"), enterpriseParty(COMPANY, "CONTACT"), partyWithoutId("CONTACT").withName("Anna")));

		assertThat(jdbcTemplate.queryForObject("select count(*) from contact", Integer.class)).isZero();
		assertThat(jdbcTemplate.queryForObject("select count(*) from customer where municipality_id = ?", Integer.class, MUNICIPALITY_ID)).isZero();
		assertThat(registryPerson(P3)).isNull();
		verify(citizenIntegration, never()).getCitizens(anyString(), anyCollection());
		verifyNoInteractions(legalEntityIntegration);
	}

	static Stream<Arguments> contactAddresses() {
		return Stream.of(
			arguments(List.of(address(INVOICE_ADDRESS, "Faktura 1"), address(VISITING_ADDRESS, "Besök 1"), address(POSTAL_ADDRESS, "Post 1")), "POSTAL_ADDRESS",
				"Post 1"),
			arguments(List.of(address(INVOICE_ADDRESS, "Faktura 1"), address(VISITING_ADDRESS, "Besök 1"), address(VISITING_ADDRESS, "Besök 2")),
				"VISITING_ADDRESS", "Besök 1"),
			arguments(List.of(address(INVOICE_ADDRESS, "Faktura 1")), "INVOICE_ADDRESS", "Faktura 1"),
			arguments(List.of(new Address().withType(POSTAL_ADDRESS).withStreet(" "), address(VISITING_ADDRESS, "Besök 1")), "VISITING_ADDRESS", "Besök 1"),
			arguments(List.of(), null, null));
	}

	@ParameterizedTest
	@MethodSource("contactAddresses")
	void aContactPersonGetsTheFirstPostalVisitingOrInvoiceAddress(final List<Address> addresses, final String type, final String street) {
		handle(update(1, privateParty(P1, "APPLICANT"), partyWithoutId("CONTACT").withAddresses(new ArrayList<>(addresses))));

		assertThat(contacts(P1)).singleElement().satisfies(row -> {
			assertThat(row.get("address_type")).isEqualTo(type);
			assertThat(row.get("street")).isEqualTo(street);
			assertThat(row.get("city")).isEqualTo(type == null ? null : "Timrå");
			assertThat(row.get("party_id")).isNull();
			assertThat(row.get("registry_party_id")).isNull();
			assertThat(row.get("fallback_protection")).isEqualTo("UNVERIFIED");
		});
	}

	@Test
	void aPartyWithOnlyIgnoredRolesIsIgnoredWithoutWarningOrMapping(final CapturedOutput output) {
		handle(update(1, privateParty(P1, "APPLICANT"), legalIdParty(PartyType.PRIVATE, PERSONAL_NUMBER, "OBSERVER")));

		assertThat(contacts(P1)).isEmpty();
		verify(citizenIntegration, never()).getPartyIds(anyString(), anyCollection());
		assertThat(output).doesNotContain("has no classification");
	}

	@Test
	void aMissingRoleIsSavedOnceTrimmedAndWarnedWithoutPartyId(final CapturedOutput output) {
		final var message = update(1, privateParty(P1, " Helper "), privateParty(P2, "APPLICANT"));

		handle(message);
		handle(message);

		assertThat(partyRoles("Helper")).singleElement().satisfies(row -> {
			assertThat(row.get("role")).isEqualTo("Helper");
			assertThat(row.get("namespace")).isEqualTo("MY_NS");
			assertThat(row.get("source")).isEqualTo(SOURCE);
			assertThat(row.get("classification")).isEqualTo("UNCLASSIFIED");
			assertThat(row.get("created_by")).isNull();
		});
		assertThat(partyRoles("APPLICANT")).hasSize(2);
		assertThat(customer(P1)).isNull();
		assertThat(output).contains("CASE_DATA has no classification of the role 'Helper'").doesNotContain(P1);
	}

	@Test
	void aMissingRoleIsSavedInATransactionOfItsOwn() {
		doThrow(new ClientProblem(UNAUTHORIZED, "401")).when(citizenIntegration).getCitizens(anyString(), anyCollection());
		final var message = update(1, privateParty(P1, "Helper"), privateParty(P2, "APPLICANT"));

		assertThatExceptionOfType(ClientProblem.class).isThrownBy(() -> handle(message));

		assertThat(partyRoles("Helper")).singleElement().satisfies(row -> assertThat(row.get("classification")).isEqualTo("UNCLASSIFIED"));
		assertThat(sourceObject(SOURCE, OBJECT_ID)).isNull();
		assertThat(customer(P2)).isNull();
	}

	@Test
	void aRoleClassifiedForTheNamespaceIsNotSaved() {
		addRole(SOURCE, "my_ns", "Referee", "CONTACT_PERSON");

		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "REFEREE")));

		assertThat(partyRoles("REFEREE")).hasSize(1);
		assertThat(contacts(P1)).singleElement().satisfies(row -> assertThat(row.get("role")).isEqualTo("REFEREE"));
	}

	@Test
	void aCustomerWithOnlyMissingRolesKeepsItsEngagementUntilTheRoleIsIgnored(final CapturedOutput output) {
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "APPLICANT").withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "a@x.se"))))));
		final var before = engagement(P2, SOURCE, OBJECT_ID);

		handle(update(2, privateParty(P1, "APPLICANT"), privateParty(P2, "UNKNOWN_ROLE", "CONTACT")));
		handle(update(3, privateParty(P1, "APPLICANT"), privateParty(P2)));

		assertThat(output).contains("An engagement in the object errand-1 from CASE_DATA is kept unchanged").doesNotContain(P2);
		assertThat(engagement(P2, SOURCE, OBJECT_ID)).isEqualTo(before);
		assertThat(history(P2, SOURCE, OBJECT_ID)).containsExactly("Status 1");
		assertThat(roles(P2, SOURCE, OBJECT_ID)).containsExactly("APPLICANT");
		assertThat(contacts(P2)).singleElement().satisfies(row -> assertThat(row.get("contact_type")).isEqualTo("CUSTOMER"));
		assertThat(contacts(P1)).isEmpty();

		handle(update(4, privateParty(P1, "APPLICANT"), privateParty(P2, "OBSERVER")));
		assertThat(engagement(P2, SOURCE, OBJECT_ID)).isNull();
	}

	@Test
	void aPartyWithOnlyLegalIdAndAMissingRoleKeepsItsEngagement() {
		personPartyIds.put(PERSONAL_NUMBER, P2);
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "APPLICANT")));

		handle(update(2, privateParty(P1, "APPLICANT"), legalIdParty(PartyType.PRIVATE, PERSONAL_NUMBER, "UNKNOWN_ROLE")));

		assertThat(engagement(P2, SOURCE, OBJECT_ID)).isNotNull();
		assertThat(history(P2, SOURCE, OBJECT_ID)).containsExactly("Status 1");
	}

	@Test
	void aPartyThatIsBothCustomerAndContactIsOneCustomer() {
		personPartyIds.put(PERSONAL_NUMBER, P2);

		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P1, "CONTACT"), privateParty(P2, "APPLICANT"),
			legalIdParty(PartyType.PRIVATE, PERSONAL_NUMBER, "CONTACT")));

		assertThat(jdbcTemplate.queryForObject("select count(*) from customer where municipality_id = ?", Integer.class, MUNICIPALITY_ID)).isEqualTo(2);
		assertThat(contacts(P1)).isEmpty();
		assertThat(contacts(P2)).isEmpty();
		assertThat(roles(P2, SOURCE, OBJECT_ID)).containsExactly("APPLICANT", "CONTACT");
	}

	@Test
	void aContactPersonWhoseLegalIdCannotBeMappedIsSkipped() {
		personPartyIds.put(PERSONAL_NUMBER, P3);

		handle(update(1, privateParty(P1, "APPLICANT"), legalIdParty(PartyType.PRIVATE, UNKNOWN_PERSONAL_NUMBER, "CONTACT"),
			legalIdParty(PartyType.PRIVATE, PERSONAL_NUMBER, "CONTACT")));

		assertThat(contacts(P1)).singleElement().satisfies(row -> assertThat(row.get("party_id")).isEqualTo(P3));
	}

	@Test
	void legalIdsAreMappedAndAnUnknownOneSkipsOnlyItsParty() {
		personPartyIds.put(PERSONAL_NUMBER, P1);
		handle(update(1, privateParty(P2, "APPLICANT")));

		final var messageId = handle(update(2, legalIdParty(PartyType.PRIVATE, PERSONAL_NUMBER, "APPLICANT"),
			legalIdParty(PartyType.ENTERPRISE, ORGANIZATION_NUMBER, "APPLICANT"), legalIdParty(PartyType.PRIVATE, "1990", "APPLICANT")));

		assertThat(engagement(P1, SOURCE, OBJECT_ID)).isNotNull();
		assertThat(outcomes(P2, messageId)).containsExactlyInAnyOrder("ENGAGEMENT_REMOVED", "CUSTOMER_DELETED");
		assertNoNumberIsStored(PERSONAL_NUMBER.substring(2), ORGANIZATION_NUMBER);
	}

	@Test
	void aBlankLegalIdCountsAsNoId() {
		handle(update(1, privateParty(P1, "APPLICANT"), legalIdParty(PartyType.PRIVATE, "  ", "CONTACT")));

		assertThat(contacts(P1)).singleElement().satisfies(row -> {
			assertThat(row.get("party_id")).isNull();
			assertThat(row.get("fallback_protection")).isEqualTo("UNVERIFIED");
		});
		verify(citizenIntegration, never()).getPartyIds(anyString(), anyCollection());
	}

	@Test
	void aCustomerTwiceIsOneRowWithTheRolesMerged() {
		handle(update(1, privateParty(P1, "Applicant"), privateParty(P1, "APPLICANT "), privateParty(P1, "APPLICANT", " ")));

		assertThat(jdbcTemplate.queryForObject("select count(*) from customer where municipality_id = ?", Integer.class, MUNICIPALITY_ID)).isEqualTo(1);
		assertThat(roles(P1, SOURCE, OBJECT_ID)).containsExactlyInAnyOrder("Applicant", "APPLICANT");
	}

	@Test
	void theNewestNameAndAddressesWin() {
		handle(update(2, privateParty(P1, "APPLICANT").withName("Name 2")
			.withAddresses(new ArrayList<>(List.of(address(POSTAL_ADDRESS, "Post 1"), address(POSTAL_ADDRESS, "Post 1"), address(VISITING_ADDRESS, "Besök 1"),
				new Address().withType(INVOICE_ADDRESS).withStreet(" ").withCity(""))))));
		assertThat(customer(P1).get("name")).isEqualTo("Name 2");
		assertThat(customerAddresses(P1)).containsExactly("POSTAL_ADDRESS:Post 1", "VISITING_ADDRESS:Besök 1");

		handle(OTHER_SOURCE, update(1, privateParty(P1, "APPLICANT").withName("Older").withAddresses(new ArrayList<>(List.of(address(POSTAL_ADDRESS, "Old"))))));
		assertThat(customer(P1).get("name")).isEqualTo("Name 2");
		assertThat(customerAddresses(P1)).containsExactly("POSTAL_ADDRESS:Post 1", "VISITING_ADDRESS:Besök 1");

		handle(update(3, privateParty(P1, "APPLICANT").withName("Name 3").withAddresses(new ArrayList<>(List.of(address(VISITING_ADDRESS, "Besök 1"))))));
		assertThat(customer(P1).get("name")).isEqualTo("Name 3");
		assertThat(customerAddresses(P1)).containsExactly("VISITING_ADDRESS:Besök 1");

		handle(update(4, privateParty(P1, "APPLICANT")));
		assertThat(customerAddresses(P1)).containsExactly("VISITING_ADDRESS:Besök 1");

		handle(update(5, privateParty(P1, "APPLICANT").withName("Name 5")));
		assertThat(customer(P1).get("name")).isEqualTo("Name 5");
		assertThat(customerAddresses(P1)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"POPULATION_REGISTRATION_ADDRESS", "SEPARATE_ADDRESS"
	})
	void aMessageReplacesTheSourcesAddressesButKeepsTheAddressFromCitizen(final String citizenType) {
		handle(update(1, privateParty(P1, "APPLICANT").withName("Anna").withAddresses(new ArrayList<>(List.of(address(POSTAL_ADDRESS, "Post 1"))))));
		jdbcTemplate.update("insert into customer_address (id, customer_id, address_type, street, created) values (uuid(), ?, ?, 'Citizen 1', now(6))",
			customerId(P1), citizenType);

		handle(update(2, privateParty(P1, "APPLICANT").withName("Anna").withAddresses(new ArrayList<>(List.of(address(VISITING_ADDRESS, "Besök 1"))))));
		assertThat(customerAddresses(P1)).containsExactlyInAnyOrder(citizenType + ":Citizen 1", "VISITING_ADDRESS:Besök 1");

		handle(update(3, privateParty(P1, "APPLICANT").withName("Anna")));
		assertThat(customerAddresses(P1)).containsExactly(citizenType + ":Citizen 1");
	}

	@Test
	void aCustomerThatBecomesProtectedKeepsTheMessagesNameAddressesAndChannels() {
		citizenLevels.put(P1, NONE);
		handle(update(1, privateParty(P1, "APPLICANT")));

		final var messageId = handle(update(2, privateParty(P1, "APPLICANT").withName("Anna").withProtection(Protection.PROTECTED_REGISTRATION)
			.withAddresses(new ArrayList<>(List.of(address(POSTAL_ADDRESS, "Post 1"))))
			.withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "anna@x.se"))))));

		assertThat(customer(P1).get("protection_level")).isEqualTo("PROTECTED_REGISTRATION");
		assertThat(customer(P1).get("name")).isEqualTo("Anna");
		assertThat(customerAddresses(P1)).containsExactly("POSTAL_ADDRESS:Post 1");
		assertThat(contacts(P1)).singleElement().satisfies(row -> assertThat(channels(row.get("id"))).containsExactly("EMAIL:anna@x.se"));
		assertThat(engagement(P1, SOURCE, OBJECT_ID).get("party_protection")).isEqualTo("PROTECTED_REGISTRATION");
		assertThat(logRows(MUNICIPALITY_ID, P1)).filteredOn(row -> messageId.equals(row.get("message_id")) && "PROTECTION_CHANGED".equals(row.get("outcome")))
			.singleElement().satisfies(row -> {
				assertThat(row.get("protection_level")).isEqualTo("PROTECTED_REGISTRATION");
				assertThat(row.get("source")).isEqualTo(SOURCE);
				assertThat(row.get("object_id")).isEqualTo(OBJECT_ID);
			});

		final var ended = handle(update(3, privateParty(P1, "APPLICANT")));
		assertThat(customer(P1).get("protection_level")).isEqualTo("NONE");
		assertThat(outcomes(P1, ended)).contains("PROTECTION_CHANGED");
	}

	/**
	 * The name, the addresses and the contact row come from the other source's engagement. They stay when a protection is
	 * added and when it ends.
	 */
	@Test
	void aProtectionThatIsAddedOrEndsEmptiesNothing() {
		citizenLevels.put(P1, NONE);
		handle(OTHER_SOURCE, update(1, privateParty(P1, "APPLICANT").withName("Anna").withAddresses(new ArrayList<>(List.of(address(POSTAL_ADDRESS, "Post 1"))))
			.withContactChannels(new ArrayList<>(List.of(channel(EMAIL, "anna@x.se"))))));
		final Runnable dataIsKept = () -> {
			assertThat(customer(P1).get("name")).isEqualTo("Anna");
			assertThat(customerAddresses(P1)).containsExactly("POSTAL_ADDRESS:Post 1");
			assertThat(contacts(P1)).singleElement().satisfies(row -> assertThat(channels(row.get("id"))).containsExactly("EMAIL:anna@x.se"));
		};

		handle(update(1, privateParty(P1, "APPLICANT").withProtection(Protection.SECRECY_MARKING)));
		assertThat(customer(P1).get("protection_level")).isEqualTo("SECRECY_MARKING");
		dataIsKept.run();

		handle(update(2, privateParty(P1, "APPLICANT")));
		assertThat(customer(P1).get("protection_level")).isEqualTo("NONE");
		dataIsKept.run();
	}

	@Test
	void aProtectionFromAnotherEngagementStaysUntilNoEngagementStatesIt() {
		citizenLevels.put(P1, NONE);
		handle(update(1, privateParty(P1, "APPLICANT").withProtection(Protection.SECRECY_MARKING)));
		handle(OTHER_SOURCE, update(1, privateParty(P1, "APPLICANT").withProtection(Protection.SECRECY_MARKING)));

		handle(update(2, privateParty(P1, "APPLICANT")));
		assertThat(customer(P1).get("protection_level")).isEqualTo("SECRECY_MARKING");

		handle(OTHER_SOURCE, update(2, privateParty(P1, "APPLICANT")));
		assertThat(customer(P1).get("protection_level")).isEqualTo("NONE");
	}

	@Test
	void anUnknownStatusFromThePopulationRegisterIsOverriddenOnlyByASourcesProtection() {
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "APPLICANT").withProtection(Protection.SECRECY_MARKING)));

		assertThat(customer(P1).get("protection_level")).isEqualTo("UNKNOWN");
		assertThat(customer(P2).get("protection_level")).isEqualTo("SECRECY_MARKING");
		assertThat(registryPerson(P1).get("protection")).isEqualTo("UNKNOWN");
		assertThat(registryPerson(P1).get("checked")).isNotNull();
	}

	@Test
	void everyLogRowHasTheMessageIdAndRequestIdAndEveryCustomerIsMarked() {
		final var messageId = handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "APPLICANT").withProtection(Protection.SECRECY_MARKING)));

		assertThat(jdbcTemplate.queryForList("select * from technical_log where municipality_id = ?", MUNICIPALITY_ID)).isNotEmpty().allSatisfy(row -> {
			assertThat(row.get("message_id")).isEqualTo(messageId);
			assertThat(row.get("request_id")).isEqualTo(REQUEST_ID);
			assertThat(row.get("channel")).isEqualTo("MESSAGE");
			assertThat(row.get("source")).isEqualTo(SOURCE);
			assertThat(row.get("source_version")).isEqualTo(1L);
			assertThat(row.get("operation")).isEqualTo("UPDATE");
			assertThat(row.get("object_type")).isEqualTo("ERRAND");
			assertThat(row.get("object_id")).isEqualTo(OBJECT_ID);
		});
		assertThat(marks()).containsOnlyKeys(customerId(P1), customerId(P2));

		jdbcTemplate.update("delete from search_index_queue");
		handle(update(1, privateParty(P1, "APPLICANT")).withVersion(0L));
		handle(delete(0));
		assertThat(outcomes(P1)).filteredOn("STALE_MESSAGE_IGNORED"::equals).hasSize(2);
		assertThat(marks()).isEmpty();
	}

	@Test
	void aDeleteThatDeletesTheFirstCustomerStillMarksTheObjectDeletedAndRecalculatesTheOther() {
		citizenLevels.put(P1, NONE);
		citizenLevels.put(P2, NONE);
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "APPLICANT").withProtection(Protection.SECRECY_MARKING)));
		handle(update(1, privateParty(P2, "APPLICANT")).withObjectId(OTHER_OBJECT_ID));

		final var messageId = handle(delete(2));

		assertThat(customer(P1)).isNull();
		assertThat(sourceObject(SOURCE, OBJECT_ID)).satisfies(row -> {
			assertThat(row.get("deleted")).isEqualTo(true);
			assertThat(row.get("version")).isEqualTo(2L);
		});
		assertThat(customer(P2).get("protection_level")).isEqualTo("NONE");
		assertThat(outcomes(P2, messageId)).containsExactlyInAnyOrder("ENGAGEMENT_REMOVED", "PROTECTION_CHANGED");
	}

	@Test
	void theFlowCallsNoIntegrationInATransaction() {
		final var active = new ArrayList<Boolean>();
		doAnswer(invocation -> {
			active.add(TransactionSynchronizationManager.isActualTransactionActive());
			return Map.of();
		}).when(citizenIntegration).getCitizens(anyString(), anyCollection());

		handle(update(1, privateParty(P1, "APPLICANT")));

		assertThat(active).containsExactly(false);
		assertThat(MessageService.class.getAnnotation(Transactional.class)).isNull();
		assertThat(Stream.of(MessageService.class.getDeclaredMethods()).filter(method -> method.isAnnotationPresent(Transactional.class))).isEmpty();
		assertThat(Stream.of(MessageWriter.class.getDeclaredFields()).map(Field::getType).map(Class::getName))
			.doesNotContain(CitizenIntegration.class.getName(), LegalEntityIntegration.class.getName());
	}
}
