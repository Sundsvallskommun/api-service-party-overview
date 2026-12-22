package se.sundsvall.partyoverview.service.customer;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import se.sundsvall.partyoverview.api.model.ContactChannel;
import se.sundsvall.partyoverview.api.model.ContactPerson;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.ContactRepository.ContactPersonProtection;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository.CustomerLevel;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.model.ChannelEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ChannelType;
import se.sundsvall.partyoverview.integration.db.model.ContactEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementEntity;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.integration.db.model.RegistryPersonEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static se.sundsvall.partyoverview.integration.db.model.ChannelType.EMAIL;
import static se.sundsvall.partyoverview.integration.db.model.ChannelType.PHONE;
import static se.sundsvall.partyoverview.integration.db.model.ContactType.CONTACT_PERSON;
import static se.sundsvall.partyoverview.integration.db.model.ContactType.CUSTOMER;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.PROTECTED_REGISTRATION;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNVERIFIED;

@ExtendWith(MockitoExtension.class)
class ContactReaderTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String CUSTOMER_ID = "customer-id";
	private static final String PARTY_ID = "6e3d3a3f-5a3f-4f4e-9f1e-2b1f1f3c2a11";
	private static final String REGISTRY_PARTY_ID = "1b2c3d4e-5f60-4a1b-8c2d-3e4f5a6b7c8d";

	@Mock
	private ContactRepository contactRepositoryMock;

	@Mock
	private CustomerRepository customerRepositoryMock;

	@Mock
	private RegistryPersonRepository registryPersonRepositoryMock;

	@InjectMocks
	private ContactReader contactReader;

	@ParameterizedTest(name = "{0}")
	@MethodSource("contactPersons")
	void readOwnWorksOutTheContactPersonsLevel(final String description, final ContactEntity row, final List<CustomerLevel> customerLevels, final List<RegistryPersonEntity> persons,
		final ProtectionLevel expectedLevel, final String expectedClassified) {
		final var customer = customer();
		when(contactRepositoryMock.findByCustomerIdAndEngagementIsNull(eq(CUSTOMER_ID), any(Sort.class))).thenReturn(List.of(row));
		if (row.getPartyId() != null) {
			when(customerRepositoryMock.findLevelsByMunicipalityIdAndPartyIdIn(MUNICIPALITY_ID, Set.of(row.getPartyId()))).thenReturn(customerLevels);
		}
		if (row.getRegistryPartyId() != null) {
			when(registryPersonRepositoryMock.findByPartyIdIn(Set.of(row.getRegistryPartyId()))).thenReturn(persons);
		}

		final var contacts = contactReader.readOwn(customer, List.of());

		assertThat(contacts.contactChannels()).isEmpty();
		assertThat(contacts.contactPersons()).singleElement().satisfies(contactPerson -> {
			assertThat(contactPerson.getProtectionLevel()).isEqualTo(expectedLevel.name());
			assertThat(contactPerson.getClassified()).isEqualTo(expectedClassified);
			assertThat(contactPerson.getProtectedNr()).isEqualTo(expectedClassified);
		});
	}

	private static Stream<Arguments> contactPersons() {
		return Stream.of(
			arguments("has nothing that tells its protection",
				contactPerson(),
				List.of(), List.of(), UNVERIFIED, null),
			arguments("has a party_protection besides the fallback_protection",
				contactPerson().withPartyProtection(SECRECY_MARKING).withFallbackProtection(NONE),
				List.of(), List.of(), SECRECY_MARKING, null),
			arguments("has only fallback_protection",
				contactPerson().withFallbackProtection(NONE),
				List.of(), List.of(), NONE, null),
			arguments("is a customer in the municipality, whose level replaces the fallback_protection",
				contactPerson().withPartyId(PARTY_ID).withFallbackProtection(UNVERIFIED),
				List.of(customerLevel(PARTY_ID, NONE)), List.of(), NONE, null),
			arguments("is a customer only in another municipality",
				contactPerson().withPartyId(PARTY_ID).withRegistryPartyId(PARTY_ID),
				List.of(), List.of(person(PARTY_ID, NONE, null)), NONE, null),
			arguments("has a row in registry_person",
				contactPerson().withPartyId(PARTY_ID).withRegistryPartyId(PARTY_ID),
				List.of(), List.of(person(PARTY_ID, PROTECTED_REGISTRATION, "J")), PROTECTED_REGISTRATION, "J"),
			arguments("has a row in registry_person, whose level replaces the fallback_protection",
				contactPerson().withRegistryPartyId(PARTY_ID).withFallbackProtection(UNVERIFIED),
				List.of(), List.of(person(PARTY_ID, NONE, null)), NONE, null),
			arguments("has a registry_party_id without a row in registry_person",
				contactPerson().withPartyId(PARTY_ID).withRegistryPartyId(PARTY_ID),
				List.of(), List.of(), UNKNOWN, null),
			arguments("has a party_protection higher than the others",
				contactPerson().withPartyId(PARTY_ID).withRegistryPartyId(PARTY_ID).withPartyProtection(PROTECTED_REGISTRATION),
				List.of(customerLevel(PARTY_ID, NONE)), List.of(person(PARTY_ID, NONE, null)), PROTECTED_REGISTRATION, null),
			arguments("has a party_protection lower than the others",
				contactPerson().withPartyId(PARTY_ID).withRegistryPartyId(PARTY_ID).withPartyProtection(NONE),
				List.of(customerLevel(PARTY_ID, SECRECY_MARKING)), List.of(person(PARTY_ID, SECRECY_MARKING, "J")), SECRECY_MARKING, "J"),
			arguments("is a sole trader whose owner is in registry_person, and the firm is no customer",
				contactPerson().withPartyId(PARTY_ID).withRegistryPartyId(REGISTRY_PARTY_ID),
				List.of(), List.of(person(REGISTRY_PARTY_ID, SECRECY_MARKING, "J")), SECRECY_MARKING, "J"),
			arguments("is a customer whose sources state a higher level than the person's row",
				contactPerson().withPartyId(PARTY_ID).withRegistryPartyId(PARTY_ID),
				List.of(customerLevel(PARTY_ID, PROTECTED_REGISTRATION)), List.of(person(PARTY_ID, NONE, null)), PROTECTED_REGISTRATION, null),
			arguments("is a customer whose person's row states a higher level than the customer's",
				contactPerson().withPartyId(PARTY_ID).withRegistryPartyId(PARTY_ID),
				List.of(customerLevel(PARTY_ID, NONE)), List.of(person(PARTY_ID, SECRECY_MARKING, "J")), SECRECY_MARKING, "J"));
	}

	@Test
	void readOwnWithoutFilter() {
		final var customer = customer();
		final var channelRow = ContactEntity.create().withId("c1").withCustomer(customer).withContactType(CUSTOMER)
			.withChannels(Set.of(channel(PHONE, "070-123 45 67"), channel(EMAIL, "anna@example.com")));
		final var otherChannelRow = ContactEntity.create().withId("c2").withCustomer(customer).withContactType(CUSTOMER)
			.withChannels(Set.of(channel(PHONE, "0701234567"), channel(EMAIL, "anna@example.com")));
		final var officer = contactPerson().withName("Anna Andersson").withRole("styrelseledamot").withFallbackProtection(NONE)
			.withChannels(Set.of(channel(PHONE, "060-19 10 00")));
		when(contactRepositoryMock.findByCustomerIdAndEngagementIsNull(eq(CUSTOMER_ID), any(Sort.class))).thenReturn(List.of(channelRow, otherChannelRow, officer));

		final var contacts = contactReader.readOwn(customer, List.of());

		assertThat(contacts.contactChannels()).containsExactly(
			ContactChannel.create().withType("EMAIL").withValue("anna@example.com"),
			ContactChannel.create().withType("PHONE").withValue("070-123 45 67"));
		assertThat(contacts.contactPersons()).containsExactly(ContactPerson.create()
			.withName("Anna Andersson")
			.withRole("styrelseledamot")
			.withContactChannels(List.of(ContactChannel.create().withType("PHONE").withValue("060-19 10 00")))
			.withProtectionLevel("NONE"));
		verify(contactRepositoryMock).findByCustomerIdAndEngagementIsNull(CUSTOMER_ID, Sort.by(Sort.Order.asc("name").nullsLast(), Sort.Order.asc("id")));
		verifyNoInteractions(customerRepositoryMock, registryPersonRepositoryMock);
		verifyNoMoreInteractions(contactRepositoryMock);
	}

	@Test
	void readOwnWithFilter() {
		final var customer = customer();
		final var namespaces = List.of("CONTACTCENTER", "BYGGR");
		when(contactRepositoryMock.findByCustomerIdAndEngagementIsNullAndNamespaceInOrCustomerIdAndEngagementIsNullAndNamespaceIsNull(eq(CUSTOMER_ID), eq(namespaces), eq(CUSTOMER_ID),
			any(Sort.class))).thenReturn(List.of());

		final var contacts = contactReader.readOwn(customer, namespaces);

		assertThat(contacts.contactChannels()).isEmpty();
		assertThat(contacts.contactPersons()).isEmpty();
		verifyNoMoreInteractions(contactRepositoryMock);
		verifyNoInteractions(customerRepositoryMock, registryPersonRepositoryMock);
	}

	@Test
	void readOfEngagementsGroupsTheRowsByEngagement() {
		final var customer = customer();
		final var engagement = EngagementEntity.create().withId("e1");
		final var otherEngagement = EngagementEntity.create().withId("e2");
		final var customerRow = ContactEntity.create().withId("c1").withCustomer(customer).withEngagement(engagement).withContactType(CUSTOMER)
			.withChannels(Set.of(channel(EMAIL, "anna@example.com")));
		final var contactPerson = contactPerson().withEngagement(otherEngagement).withName("Bo Berg").withRegistryPartyId(REGISTRY_PARTY_ID);
		when(contactRepositoryMock.findByEngagementIdIn(eq(List.of("e1", "e2", "e3")), any(Sort.class))).thenReturn(List.of(customerRow, contactPerson));
		when(registryPersonRepositoryMock.findByPartyIdIn(Set.of(REGISTRY_PARTY_ID))).thenReturn(List.of(person(REGISTRY_PARTY_ID, SECRECY_MARKING, "J")));

		final var contacts = contactReader.readOfEngagements(MUNICIPALITY_ID, List.of("e1", "e2", "e3"));

		assertThat(contacts).containsOnlyKeys("e1", "e2");
		assertThat(contacts.get("e1").contactChannels()).containsExactly(ContactChannel.create().withType("EMAIL").withValue("anna@example.com"));
		assertThat(contacts.get("e1").contactPersons()).isEmpty();
		assertThat(contacts.get("e2").contactChannels()).isEmpty();
		assertThat(contacts.get("e2").contactPersons()).extracting(ContactPerson::getName, ContactPerson::getProtectionLevel, ContactPerson::getClassified)
			.containsExactly(tuple("Bo Berg", "SECRECY_MARKING", "J"));
		verifyNoInteractions(customerRepositoryMock);
	}

	@Test
	void readOfNoEngagements() {
		assertThat(contactReader.readOfEngagements(MUNICIPALITY_ID, List.of())).isEmpty();

		verifyNoInteractions(contactRepositoryMock, customerRepositoryMock, registryPersonRepositoryMock);
	}

	@Test
	void readOwnReadsTheLevelsOfAllContactPersonsWithOneQueryEach() {
		final var customer = customer();
		final var first = contactPerson().withId("p1").withPartyId(PARTY_ID).withRegistryPartyId(PARTY_ID);
		final var second = contactPerson().withId("p2").withPartyId(REGISTRY_PARTY_ID).withRegistryPartyId(REGISTRY_PARTY_ID);
		when(contactRepositoryMock.findByCustomerIdAndEngagementIsNull(eq(CUSTOMER_ID), any(Sort.class))).thenReturn(List.of(first, second));
		when(customerRepositoryMock.findLevelsByMunicipalityIdAndPartyIdIn(eq(MUNICIPALITY_ID), anyCollection())).thenReturn(List.of(customerLevel(PARTY_ID, SECRECY_MARKING)));
		when(registryPersonRepositoryMock.findByPartyIdIn(anyCollection())).thenReturn(List.of(person(REGISTRY_PARTY_ID, PROTECTED_REGISTRATION, null)));

		final var contacts = contactReader.readOwn(customer, List.of());

		assertThat(contacts.contactPersons()).extracting(ContactPerson::getProtectionLevel).containsExactly("SECRECY_MARKING", "PROTECTED_REGISTRATION");
		verify(customerRepositoryMock).findLevelsByMunicipalityIdAndPartyIdIn(MUNICIPALITY_ID, Set.of(PARTY_ID, REGISTRY_PARTY_ID));
		verify(registryPersonRepositoryMock).findByPartyIdIn(Set.of(PARTY_ID, REGISTRY_PARTY_ID));
		verifyNoMoreInteractions(customerRepositoryMock, registryPersonRepositoryMock);
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("protectionRows")
	void findCustomersWithProtectedContactsWorksOutEachRowsLevel(final String description, final ContactPersonProtection row, final boolean counts) {
		when(contactRepositoryMock.findContactPersonProtection(MUNICIPALITY_ID, List.of(CUSTOMER_ID), Set.of(UNKNOWN, SECRECY_MARKING, PROTECTED_REGISTRATION)))
			.thenReturn(List.of(row));

		final var result = contactReader.findCustomersWithProtectedContacts(MUNICIPALITY_ID, List.of(CUSTOMER_ID), List.of());

		assertThat(result).as(description).isEqualTo(counts ? Set.of(CUSTOMER_ID) : Set.of());
		verifyNoInteractions(customerRepositoryMock, registryPersonRepositoryMock);
	}

	private static Stream<Arguments> protectionRows() {
		return Stream.of(
			arguments("the source's level", new Protection(UNKNOWN, null, null, null, null, null), true),
			arguments("the source's UNVERIFIED", new Protection(UNVERIFIED, null, null, null, null, null), false),
			arguments("a customer's level", new Protection(null, SECRECY_MARKING, null, null, null, null), true),
			arguments("a person in registry_person", new Protection(null, null, REGISTRY_PARTY_ID, REGISTRY_PARTY_ID, PROTECTED_REGISTRATION, null), true),
			arguments("a person without a row in registry_person", new Protection(null, null, REGISTRY_PARTY_ID, null, null, null), true),
			arguments("the fixed level when nothing else is known", new Protection(null, null, null, null, null, PROTECTED_REGISTRATION), true),
			arguments("the fixed level beside a person without protection", new Protection(null, null, REGISTRY_PARTY_ID, REGISTRY_PARTY_ID, NONE, PROTECTED_REGISTRATION), false),
			arguments("the fixed level beside a customer without protection", new Protection(null, NONE, null, null, null, SECRECY_MARKING), false),
			arguments("the highest of the levels", new Protection(NONE, NONE, REGISTRY_PARTY_ID, REGISTRY_PARTY_ID, SECRECY_MARKING, null), true),
			arguments("nothing known", new Protection(null, null, null, null, null, null), false));
	}

	@Test
	void findCustomersWithProtectedContactsInNamespaces() {
		final var other = new Protection("other-id", null, SECRECY_MARKING, null, null, null, null);
		when(contactRepositoryMock.findContactPersonProtectionInNamespaces(eq(MUNICIPALITY_ID), eq(List.of(CUSTOMER_ID, "other-id")), eq(List.of("BYGGR")), anyCollection()))
			.thenReturn(List.of(new Protection(UNKNOWN, null, null, null, null, null), other, other));

		final var result = contactReader.findCustomersWithProtectedContacts(MUNICIPALITY_ID, List.of(CUSTOMER_ID, "other-id"), List.of("BYGGR"));

		assertThat(result).containsExactlyInAnyOrder(CUSTOMER_ID, "other-id");
		verifyNoMoreInteractions(contactRepositoryMock);
	}

	@Test
	void findCustomersWithProtectedContactsOfNoCustomers() {
		assertThat(contactReader.findCustomersWithProtectedContacts(MUNICIPALITY_ID, List.of(), List.of("BYGGR"))).isEmpty();

		verifyNoInteractions(contactRepositoryMock, customerRepositoryMock, registryPersonRepositoryMock);
	}

	private record Protection(String getCustomerId, ProtectionLevel getPartyProtection, ProtectionLevel getCustomerLevel, String getRegistryPartyId, String getPersonPartyId,
		ProtectionLevel getPersonLevel, ProtectionLevel getFallbackProtection)
		implements
		ContactPersonProtection {

		Protection(final ProtectionLevel partyProtection, final ProtectionLevel customerLevel, final String registryPartyId, final String personPartyId, final ProtectionLevel personLevel,
			final ProtectionLevel fallbackProtection) {
			this(CUSTOMER_ID, partyProtection, customerLevel, registryPartyId, personPartyId, personLevel, fallbackProtection);
		}
	}

	private static CustomerEntity customer() {
		return CustomerEntity.create().withId(CUSTOMER_ID).withMunicipalityId(MUNICIPALITY_ID);
	}

	private static ContactEntity contactPerson() {
		return ContactEntity.create().withId("contact-person-id").withContactType(CONTACT_PERSON);
	}

	private static ChannelEmbeddable channel(final ChannelType type, final String value) {
		return ChannelEmbeddable.create().withType(type).withValue(value);
	}

	private static RegistryPersonEntity person(final String partyId, final ProtectionLevel protection, final String flag) {
		return RegistryPersonEntity.create().withPartyId(partyId).withProtection(protection).withClassified(flag).withProtectedNr(flag);
	}

	private static CustomerLevel customerLevel(final String partyId, final ProtectionLevel level) {
		return new CustomerLevel() {

			@Override
			public String getPartyId() {
				return partyId;
			}

			@Override
			public ProtectionLevel getProtectionLevel() {
				return level;
			}
		};
	}
}
