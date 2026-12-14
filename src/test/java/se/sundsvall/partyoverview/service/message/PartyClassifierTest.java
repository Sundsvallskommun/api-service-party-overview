package se.sundsvall.partyoverview.service.message;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ChannelEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.PartyRoleEntity;
import se.sundsvall.partyoverview.integration.db.model.PartyType;
import se.sundsvall.partyoverview.integration.db.model.RoleClassification;
import se.sundsvall.partyoverview.service.model.PartyChange;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.VISITING_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.ChannelType.EMAIL;
import static se.sundsvall.partyoverview.integration.db.model.ObjectType.CUSTOMER;
import static se.sundsvall.partyoverview.integration.db.model.ObjectType.ERRAND;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.PROTECTED_REGISTRATION;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.CONTACT_PERSON;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.IGNORED;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.UNCLASSIFIED;

class PartyClassifierTest {

	private static final String PARTY_ID = "8e2c9f0b-5a3d-4c11-9d0e-2f1b7a6c4d21";
	private static final String CUSTOMER_PARTY_ID = "8e2c9f0b-5a3d-4c11-9d0e-2f1b7a6c4d22";
	private static final RoleClassifications ROLES = RoleClassifications.of(List.of(
		row(null, "APPLICANT", RoleClassification.CUSTOMER),
		row(null, "CONTACT", CONTACT_PERSON),
		row(null, "OBSERVER", IGNORED),
		row(null, "PENDING", UNCLASSIFIED),
		row("MY_NS", "REFEREE", CONTACT_PERSON),
		row("my_ns", "OBSERVER", RoleClassification.CUSTOMER),
		row("OTHER_NS", "WITNESS", CONTACT_PERSON)));

	private final PartyClassifier classifier = new PartyClassifier(ERRAND, "My_Ns", ROLES);

	/**
	 * One case per row of the classification table, and the rules for looking roles up. The party is classified next to
	 * a customer, since an object without customers has no contact persons.
	 */
	static Stream<Arguments> classifications() {
		return Stream.of(
			arguments("a customer role and a partyId make a customer", List.of("APPLICANT"), PARTY_ID, true, null, false),
			arguments("a customer role makes a customer also with a contact role", List.of("CONTACT", "Applicant"), PARTY_ID, true, null, false),
			arguments("a customer role without partyId makes no customer", List.of("APPLICANT"), null, false, null, false),
			arguments("a missing role keeps an engagement", List.of("UNKNOWN_ROLE"), PARTY_ID, false, null, true),
			arguments("a missing role and a contact role may keep an engagement", List.of("UNKNOWN_ROLE", "CONTACT"), PARTY_ID, false, "CONTACT", true),
			arguments("a missing role without partyId keeps nothing", List.of("UNKNOWN_ROLE"), null, false, null, false),
			arguments("no roles is the empty role, which is missing", List.of(), PARTY_ID, false, null, true),
			arguments("a blank role is the empty role", List.of(""), PARTY_ID, false, null, true),
			arguments("an unclassified row counts as missing", List.of("PENDING"), PARTY_ID, false, null, true),
			arguments("a contact role makes a contact person", List.of("Contact"), PARTY_ID, false, "Contact", false),
			arguments("a contact person needs no id", List.of("CONTACT"), null, false, "CONTACT", false),
			arguments("the namespace's classification is looked up regardless of case", List.of("referee"), PARTY_ID, false, "referee", false),
			arguments("the namespace's classification goes before the one without", List.of("OBSERVER"), PARTY_ID, true, null, false),
			arguments("another namespace's classification does not apply", List.of("WITNESS"), PARTY_ID, false, null, true));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("classifications")
	void classifiesAParty(final String description, final List<String> roles, final String partyId, final boolean customer, final String contactRole,
		final boolean retainable) {
		final var classified = classifier.classify(List.of(party(CUSTOMER_PARTY_ID, List.of("APPLICANT")), party(partyId, roles)));

		assertThat(classified.customers()).hasSize(customer ? 2 : 1);
		assertThat(classified.contactPersons()).extracting(PartyClassifier.ContactCandidate::role).containsExactlyElementsOf(contactRole == null ? List.of()
			: List.of(contactRole));
		assertThat(classified.retainablePartyIds()).hasSize(retainable ? 1 : 0);
	}

	@Test
	void contactPersonsAreIgnoredInAnObjectWithoutCustomers() {
		final var classified = classifier.classify(List.of(party(PARTY_ID, List.of("CONTACT")), party(null, List.of("CONTACT")),
			party(CUSTOMER_PARTY_ID, List.of("UNKNOWN_ROLE", "CONTACT"))));

		assertThat(classified.customers()).isEmpty();
		assertThat(classified.contactPersons()).isEmpty();
		assertThat(classified.retainablePartyIds()).containsExactly(CUSTOMER_PARTY_ID);
	}

	@Test
	void aPartyWithoutRolesIsClassifiedByTheEmptyRole() {
		final var emptyRoleClassifier = new PartyClassifier(ERRAND, null, RoleClassifications.of(List.of(row(null, "", RoleClassification.CUSTOMER))));

		assertThat(emptyRoleClassifier.classify(List.of(party(PARTY_ID, List.of())))).satisfies(classified -> {
			assertThat(classified.customers()).hasSize(1);
			assertThat(classified.retainablePartyIds()).isEmpty();
		});
		assertThat(emptyRoleClassifier.missingRoles(List.of(party(PARTY_ID, List.of()), party(null, List.of(""))))).isEmpty();
	}

	@Test
	void ignoredRolesAloneAreIgnoredWithoutAnythingMissing() {
		final var summary = new PartyClassifier(ERRAND, null, ROLES).summarize(List.of("OBSERVER", "Observer"));

		assertThat(summary.ignoredOnly()).isTrue();
		assertThat(summary.customer()).isFalse();
		assertThat(summary.missingRoles()).isEmpty();
		assertThat(new PartyClassifier(ERRAND, null, ROLES).classify(List.of(party(PARTY_ID, List.of("OBSERVER"))))).satisfies(classified -> {
			assertThat(classified.customers()).isEmpty();
			assertThat(classified.contactPersons()).isEmpty();
			assertThat(classified.retainablePartyIds()).isEmpty();
		});
	}

	@Test
	void aRoleWithAnotherClassificationIsNotOnlyIgnored() {
		assertThat(classifier.summarize(List.of("OBSERVER", "CONTACT")).ignoredOnly()).isFalse();
		assertThat(classifier.summarize(List.of("UNKNOWN_ROLE")).ignoredOnly()).isFalse();
		assertThat(classifier.summarize(List.of()).ignoredOnly()).isFalse();
	}

	@Test
	void theFirstContactRoleIsKept() {
		assertThat(classifier.summarize(List.of("Contact", "REFEREE")).contactRole()).isEqualTo("Contact");
	}

	@Test
	void aPartyInACustomerMessageIsAlwaysTheCustomer() {
		final var customerClassifier = new PartyClassifier(CUSTOMER, null, RoleClassifications.of(List.of()));

		assertThat(customerClassifier.classify(List.of(party(PARTY_ID, List.of("CONTACT", "UNKNOWN_ROLE")))).customers()).hasSize(1);
		assertThat(customerClassifier.missingRoles(List.of(party(PARTY_ID, List.of("UNKNOWN_ROLE"))))).isEmpty();
	}

	@Test
	void theMissingRolesAreEachKeptOnceRegardlessOfCase() {
		final var missing = classifier.missingRoles(List.of(
			party(PARTY_ID, List.of("Unknown_Role", "APPLICANT")),
			party(null, List.of("UNKNOWN_ROLE", "")),
			party(null, List.of())));

		assertThat(missing).containsExactly("Unknown_Role", "");
	}

	@Test
	void aPartyTwiceWithACustomerRoleAndAContactRoleIsOneCustomer() {
		final var asCustomer = new PartyChange(PARTY_ID, null, PRIVATE, List.of("APPLICANT"), null,
			List.of(AddressEmbeddable.create().withAddressType(POSTAL_ADDRESS).withStreet("Storgatan 1")),
			List.of(ChannelEmbeddable.create().withType(EMAIL).withValue("a@x.se")), null);
		final var asContact = new PartyChange(PARTY_ID, "199001012385", PRIVATE, List.of("CONTACT"), "Anna",
			List.of(AddressEmbeddable.create().withAddressType(POSTAL_ADDRESS).withStreet("Storgatan 1"),
				AddressEmbeddable.create().withAddressType(VISITING_ADDRESS).withStreet("Torget 2")),
			List.of(ChannelEmbeddable.create().withType(EMAIL).withValue("a@x.se"), ChannelEmbeddable.create().withType(EMAIL).withValue("b@x.se")),
			SECRECY_MARKING);
		final var other = new PartyChange(null, null, null, List.of("CONTACT"), "Bertil", List.of(), List.of(), PROTECTED_REGISTRATION);

		final var classified = classifier.classify(List.of(asCustomer, other, asContact));

		assertThat(classified.customers()).singleElement().satisfies(customer -> {
			assertThat(customer.partyId()).isEqualTo(PARTY_ID);
			assertThat(customer.legalId()).isEqualTo("199001012385");
			assertThat(customer.roles()).containsExactly("APPLICANT", "CONTACT");
			assertThat(customer.name()).isEqualTo("Anna");
			assertThat(customer.addresses()).extracting(AddressEmbeddable::getStreet).containsExactly("Storgatan 1", "Torget 2");
			assertThat(customer.channels()).extracting(ChannelEmbeddable::getValue).containsExactly("a@x.se", "b@x.se");
			assertThat(customer.protection()).isEqualTo(SECRECY_MARKING);
		});
		assertThat(classified.contactPersons()).singleElement().satisfies(contact -> assertThat(contact.party().name()).isEqualTo("Bertil"));
	}

	@Test
	void partiesWithoutPartyIdAreNeverMerged() {
		final var first = new PartyChange(null, null, null, List.of("CONTACT"), "Anna", List.of(), List.of(), null);
		final var second = new PartyChange(null, null, null, List.of("CONTACT"), "Anna", List.of(), List.of(), null);

		assertThat(PartyClassifier.merge(List.of(first, second))).hasSize(2);
	}

	@Test
	void theHighestProtectionWins() {
		final var first = new PartyChange(PARTY_ID, null, PRIVATE, List.of(), null, List.of(), List.of(), PROTECTED_REGISTRATION);
		final var second = new PartyChange(PARTY_ID, null, PRIVATE, List.of(), null, List.of(), List.of(), SECRECY_MARKING);
		final var third = new PartyChange(PARTY_ID, null, PRIVATE, List.of(), null, List.of(), List.of(), null);

		assertThat(PartyClassifier.merge(List.of(third, second, first))).singleElement().extracting(PartyChange::protection).isEqualTo(PROTECTED_REGISTRATION);
	}

	private static PartyChange party(final String partyId, final List<String> roles) {
		return new PartyChange(partyId, null, partyId == null ? null : PartyType.PRIVATE, roles, null, List.of(), List.of(), null);
	}

	private static PartyRoleEntity row(final String namespace, final String role, final RoleClassification classification) {
		return PartyRoleEntity.create().withNamespace(namespace).withRole(role).withClassification(classification);
	}
}
