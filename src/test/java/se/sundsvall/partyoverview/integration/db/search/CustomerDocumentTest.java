package se.sundsvall.partyoverview.integration.db.search;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ChannelEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ContactType;
import se.sundsvall.partyoverview.integration.db.search.CustomerDocument.Contact;
import se.sundsvall.partyoverview.integration.db.search.CustomerDocument.Engagement;
import se.sundsvall.partyoverview.integration.db.search.CustomerDocument.Group;
import se.sundsvall.partyoverview.integration.db.search.CustomerDocument.Note;
import se.sundsvall.partyoverview.integration.db.search.CustomerDocument.Profile;
import se.sundsvall.partyoverview.integration.db.search.CustomerDocument.Rows;
import se.sundsvall.partyoverview.integration.db.search.CustomerDocument.Workplace;

import static java.time.ZoneOffset.UTC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.VISITING_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.ChannelType.EMAIL;
import static se.sundsvall.partyoverview.integration.db.model.ChannelType.PHONE;
import static se.sundsvall.partyoverview.integration.db.model.ContactType.CONTACT_PERSON;
import static se.sundsvall.partyoverview.integration.db.model.ContactType.CUSTOMER;

class CustomerDocumentTest {

	private static final OffsetDateTime TIME = OffsetDateTime.of(2026, 12, 1, 12, 0, 0, 0, UTC);

	@Test
	void theAddressesAreDistinctAndInTheOrderOfTheirTypes() {
		final var document = CustomerDocument.of(rows(Arrays.asList(
			address(VISITING_ADDRESS, null, "Besöksgatan 2", "85231", "Sundsvall"),
			address(POSTAL_ADDRESS, "Ekonomi", "Postgatan 1", "85230", " Sundsvall "),
			address(null, "", "Postgatan 1", "  ", "Sundsvall"),
			null), List.of(), List.of(), List.of(), Optional.empty()));

		assertThat(document.careOf()).containsExactly("Ekonomi");
		assertThat(document.street()).containsExactly("Postgatan 1", "Besöksgatan 2");
		assertThat(document.postalCode()).containsExactly("85230", "85231");
		assertThat(document.city()).containsExactly("Sundsvall");
		assertThat(document.business()).isEmpty();
		assertThat(document.workplaces()).isEmpty();
		assertThat(document.fields()).isEmpty();
	}

	@Test
	void theContactsGoToTheFieldsOfTheirNamespaces() {
		final var document = CustomerDocument.of(rows(List.of(), List.of(
			contact("1", null, "CONTACTCENTER", CUSTOMER, null, null, TIME, channel(PHONE, "070-123 45 67"), channel(EMAIL, "anna@example.com")),
			contact("2", "engagement", "Bygg-Lov", CONTACT_PERSON, "Kalle Kontakt", address(POSTAL_ADDRESS, "c/o Anna", "Gatan 1", "85230", "Sundsvall"), TIME,
				channel(PHONE, "+46 (0)60-12 34 56")),
			contact("3", null, null, CUSTOMER, null, null, TIME, channel(EMAIL, "global@example.com"), channel(PHONE, "-"), null)),
			List.of(), List.of(), Optional.empty()));

		// A phone value without digits is no phone number
		assertThat(document.fields()).containsExactly(
			entry("contacts_ns_contactcenter", "anna@example.com", "070-123 45 67"),
			entry("phones_ns_contactcenter", "0701234567"),
			entry("contacts_global", "global@example.com", "-"),
			entry("contacts_ns_bygg-lov", "Kalle Kontakt", "c/o Anna Gatan 1 85230 Sundsvall", "+46 (0)60-12 34 56"),
			entry("phones_ns_bygg-lov", "060123456"));
	}

	@Test
	void theCustomersOwnValuesComeFirstThenTheOfficersAndLastTheEngagementsAndWorkplaces() {
		final var contacts = new ArrayList<Contact>();
		IntStream.range(0, 300).forEach(i -> contacts.add(contact("e" + i, "engagement", null, CONTACT_PERSON, null, null, TIME.plusMinutes(i), channel(PHONE, "070-200" + "%04d".formatted(i)))));
		IntStream.range(0, 300).forEach(i -> contacts.add(contact("p" + i, null, null, CONTACT_PERSON, null, null, TIME.plusMinutes(i), channel(PHONE, "070-300" + "%04d".formatted(i)))));
		IntStream.range(0, 100).forEach(i -> contacts.add(contact("o%03d".formatted(i), null, null, CUSTOMER, null, null, TIME.minusDays(1), channel(PHONE, "070-100" + "%04d".formatted(i)))));
		final var workplaces = IntStream.range(0, 800)
			.mapToObj(i -> workplace("Arbetsställe " + i, i == 400, "5", i, "060-400" + "%04d".formatted(i)))
			.toList();

		final var document = CustomerDocument.of(rows(List.of(), contacts, List.of(), List.of(), Optional.of(profile("060-999 99 99", workplaces))));

		final var phones = document.fields().get("phones_global");
		assertThat(phones).hasSize(CustomerDocument.MAX_CONTACT_VALUES);
		// The own values, with the profile's number, then the officers, the latest changed first
		assertThat(phones.subList(0, 101)).containsExactlyElementsOf(IntStream.range(0, 101)
			.mapToObj(i -> i < 100 ? "070100" + "%04d".formatted(i) : "0609999999")
			.toList());
		assertThat(phones.get(101)).isEqualTo("0703000299");
		assertThat(phones.get(400)).isEqualTo("0703000000");
		assertThat(phones.get(401)).isEqualTo("0702000299");
		assertThat(phones.get(499)).isEqualTo("0702000201");
		assertThat(document.fields().get("contacts_global")).hasSize(CustomerDocument.MAX_CONTACT_VALUES).contains("070-2000200").doesNotContain("070-2000199");
		assertThat(document.workplaces()).hasSize(CustomerDocument.MAX_CONTACT_VALUES).startsWith("Arbetsställe 400", "Arbetsställe 0", "Arbetsställe 1");
	}

	@Test
	void aCompanyWithManyWorkplacesHasTheProfilesPhoneNumber() {
		final var workplaces = IntStream.range(0, 800).mapToObj(i -> workplace("Arbetsställe " + i, i == 0, null, i, "060-400" + "%04d".formatted(i))).toList();

		final var document = CustomerDocument.of(rows(List.of(), List.of(), List.of(), List.of(), Optional.of(profile("060-999 99 99", workplaces))));

		assertThat(document.fields().get("phones_global")).hasSize(CustomerDocument.MAX_CONTACT_VALUES).startsWith("0609999999", "0604000000");
	}

	@Test
	void theWorkplacesAreSortedWithTheMainFirstAndThenTheLargest() {
		final var document = CustomerDocument.of(rows(List.of(), List.of(), List.of(), List.of(), Optional.of(profile(null, List.of(
			workplace("Okänd storlek", false, "x", 0, null),
			workplace("Liten", false, "2", 1, null),
			workplace("Stor", false, "9", 2, null),
			workplace("Utan storlek", false, null, 3, null),
			new Workplace("Huvudkontoret", true, "1", 4, " ", List.of(address(VISITING_ADDRESS, null, "Besöksgatan 2", null, null), address(POSTAL_ADDRESS, null, "Box 1", "85230",
				"Sundsvall"))))))));

		assertThat(document.workplaces()).containsExactly("Huvudkontoret", "Box 1 85230 Sundsvall", "Besöksgatan 2", "Stor", "Liten", "Okänd storlek", "Utan storlek");
		assertThat(document.fields()).doesNotContainKey("phones_global");
	}

	@Test
	void theBusinessIsTheSniNamesAndTheDescription() {
		final var document = CustomerDocument.of(rows(List.of(), List.of(), List.of(), List.of(), Optional.of(new Profile("Skogsbruk och sågverk", null,
			List.of("Skogsförvaltning", "Sågning", "Skogsförvaltning"), List.of()))));

		assertThat(document.business()).containsExactly("Skogsförvaltning", "Sågning", "Skogsbruk och sågverk");
	}

	@Test
	void theEngagementsGoToTheFieldsOfTheirNamespacesTheLatestFirst() {
		final var document = CustomerDocument.of(rows(List.of(), List.of(), List.of(
			new Engagement("1", "CONTACTCENTER", "Bygglov för garage", "BYGGLOV", "KC-23020004", "errand-1", TIME),
			new Engagement("2", "CONTACTCENTER", "Klagomål", "COMPLAINT", null, "errand-2", TIME.plusDays(1)),
			new Engagement("3", null, "Arrende av mark", null, "", "contract-3", null)), List.of(), Optional.empty()));

		assertThat(document.fields()).containsExactly(
			entry("references_ns_contactcenter", "errand-2", "KC-23020004", "errand-1"),
			entry("engagements_ns_contactcenter", "Klagomål", "COMPLAINT", "Bygglov för garage", "BYGGLOV"),
			entry("references_global", "contract-3"),
			entry("engagements_global", "Arrende av mark"));
	}

	@Test
	void theEngagementsArePerFieldAtMostTheLatestThousandButTheReferencesAreAll() {
		final var engagements = IntStream.range(0, 1001)
			.mapToObj(i -> new Engagement("%04d".formatted(i), null, "Titel " + i, null, "REF-" + i, "object-" + i, TIME.plusMinutes(i)))
			.toList();

		final var document = CustomerDocument.of(rows(List.of(), List.of(), engagements, List.of(), Optional.empty()));

		assertThat(document.fields().get("engagements_global")).hasSize(1000).startsWith("Titel 1000").doesNotContain("Titel 0");
		assertThat(document.fields().get("references_global")).hasSize(2002);
	}

	@Test
	void theNotesArePerFieldAtMostTheLatestTwoHundred() {
		final var notes = new ArrayList<Note>();
		IntStream.range(0, 201).forEach(i -> notes.add(new Note("g%03d".formatted(i), null, "Ämne " + i, "Text " + i, TIME.plusMinutes(i))));
		notes.add(new Note("ns", "CONTACTCENTER", null, "Text i namespace", TIME));

		final var document = CustomerDocument.of(rows(List.of(), List.of(), List.of(), notes, Optional.empty()));

		assertThat(document.fields().get("notes_global")).hasSize(400).startsWith("Ämne 200", "Text 200").doesNotContain("Ämne 0", "Text 0");
		assertThat(document.fields().get("notes_ns_contactcenter")).containsExactly("Text i namespace");
	}

	@Test
	void aContactsGroupFollowsItsEngagementAndType() {
		assertThat(contact("1", null, null, CUSTOMER, null, null, null).group()).isEqualTo(Group.OWN);
		assertThat(contact("1", null, null, CONTACT_PERSON, null, null, null).group()).isEqualTo(Group.CONTACT_PERSON);
		assertThat(contact("1", "engagement", null, CUSTOMER, null, null, null).group()).isEqualTo(Group.ENGAGEMENT);
	}

	@ParameterizedTest
	@NullSource
	void aMissingNamespaceIsGlobal(final String namespace) {
		assertThat(CustomerDocument.suffix(namespace)).isEqualTo("global");
	}

	@Test
	void aNamespaceIsWrittenInLowerCase() {
		assertThat(CustomerDocument.suffix("Contact_Center-2")).isEqualTo("ns_contact_center-2");
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"a", "a.b", "a*", "ä-namespace", "123456789012345678901234567890123", ""
	})
	void aNamespaceThatCannotBePartOfAFieldNameFailsTheDocument(final String namespace) {
		assertThatIllegalArgumentException().isThrownBy(() -> CustomerDocument.suffix(namespace));
		final var rows = rows(List.of(), List.of(), List.of(), List.of(new Note("1", namespace, null, "Text", TIME)), Optional.empty());
		assertThatIllegalArgumentException().isThrownBy(() -> CustomerDocument.of(rows));
	}

	private static Rows rows(final List<AddressEmbeddable> addresses, final List<Contact> contacts, final List<Engagement> engagements, final List<Note> notes,
		final Optional<Profile> profile) {
		return new Rows(addresses, contacts, engagements, notes, profile);
	}

	private static Contact contact(final String id, final String engagementId, final String namespace, final ContactType type, final String name, final AddressEmbeddable address,
		final OffsetDateTime changed, final ChannelEmbeddable... channels) {
		return new Contact(id, engagementId, namespace, type, name, address, Arrays.asList(channels), changed);
	}

	private static ChannelEmbeddable channel(final se.sundsvall.partyoverview.integration.db.model.ChannelType type, final String value) {
		return ChannelEmbeddable.create().withType(type).withValue(value);
	}

	private static AddressEmbeddable address(final se.sundsvall.partyoverview.integration.db.model.AddressType type, final String careOf, final String street,
		final String postalCode, final String city) {
		return AddressEmbeddable.create().withAddressType(type).withCareOf(careOf).withStreet(street).withPostalCode(postalCode).withCity(city);
	}

	private static Workplace workplace(final String name, final boolean main, final String size, final int ordinal, final String phoneNumber) {
		return new Workplace(name, main, size, ordinal, phoneNumber, List.of());
	}

	private static Profile profile(final String phoneNumber, final List<Workplace> workplaces) {
		return new Profile(null, phoneNumber, List.of(), workplaces);
	}

	private static java.util.Map.Entry<String, List<String>> entry(final String field, final String... values) {
		return java.util.Map.entry(field, List.of(values));
	}
}
