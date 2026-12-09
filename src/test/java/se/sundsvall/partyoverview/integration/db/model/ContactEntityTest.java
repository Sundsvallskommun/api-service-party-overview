package se.sundsvall.partyoverview.integration.db.model;

import java.time.OffsetDateTime;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEqualsExcluding;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCodeExcluding;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToStringExcluding;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static com.google.code.beanmatchers.BeanMatchers.registerValueGenerator;
import static java.time.OffsetDateTime.now;
import static java.time.temporal.ChronoUnit.MILLIS;
import static java.time.temporal.ChronoUnit.SECONDS;
import static java.util.UUID.randomUUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class ContactEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
		registerValueGenerator(() -> CustomerEntity.create().withId(randomUUID().toString()), CustomerEntity.class);
		registerValueGenerator(() -> EngagementEntity.create().withId(randomUUID().toString()), EngagementEntity.class);
	}

	@Test
	void testBean() {
		assertThat(ContactEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCodeExcluding("channels"),
			hasValidBeanEqualsExcluding("channels"),
			hasValidBeanToStringExcluding("customer", "engagement", "channels")));
	}

	@Test
	void testBuilderMethods() {
		final var id = "f399d875-5cf1-446c-b894-79c841f0df5e";
		final var customer = CustomerEntity.create().withId("0c115b91-3a99-4705-b9fb-e0e6488ae7d9");
		final var engagement = EngagementEntity.create().withId("b650555a-d102-41cf-a34c-59a6e81208be");
		final var namespace = "namespace";
		final var source = "source";
		final var contactType = ContactType.CONTACT_PERSON;
		final var partyId = "partyId";
		final var registryPartyId = "registryPartyId";
		final var partyProtection = ProtectionLevel.SECRECY_MARKING;
		final var fallbackProtection = ProtectionLevel.UNVERIFIED;
		final var name = "name";
		final var role = "role";
		final var address = AddressEmbeddable.create().withAddressType(AddressType.POSTAL_ADDRESS).withStreet("Storgatan 1").withPostalCode("85230").withCity("Sundsvall");
		final var channels = Set.of(ChannelEmbeddable.create().withType(ChannelType.PHONE).withValue("0701234567"));
		final var version = 3L;
		final var created = now().minusDays(16);
		final var modified = now().minusDays(17);
		final var createdBy = "createdBy";
		final var modifiedBy = "modifiedBy";

		final var entity = ContactEntity.create()
			.withId(id)
			.withCustomer(customer)
			.withEngagement(engagement)
			.withNamespace(namespace)
			.withSource(source)
			.withContactType(contactType)
			.withPartyId(partyId)
			.withRegistryPartyId(registryPartyId)
			.withPartyProtection(partyProtection)
			.withFallbackProtection(fallbackProtection)
			.withName(name)
			.withRole(role)
			.withAddress(address)
			.withChannels(channels)
			.withVersion(version)
			.withCreated(created)
			.withModified(modified)
			.withCreatedBy(createdBy)
			.withModifiedBy(modifiedBy);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getCustomer()).isEqualTo(customer);
		assertThat(entity.getEngagement()).isEqualTo(engagement);
		assertThat(entity.getNamespace()).isEqualTo(namespace);
		assertThat(entity.getSource()).isEqualTo(source);
		assertThat(entity.getContactType()).isEqualTo(contactType);
		assertThat(entity.getPartyId()).isEqualTo(partyId);
		assertThat(entity.getRegistryPartyId()).isEqualTo(registryPartyId);
		assertThat(entity.getPartyProtection()).isEqualTo(partyProtection);
		assertThat(entity.getFallbackProtection()).isEqualTo(fallbackProtection);
		assertThat(entity.getName()).isEqualTo(name);
		assertThat(entity.getRole()).isEqualTo(role);
		assertThat(entity.getAddress()).isEqualTo(address);
		assertThat(entity.getChannels()).isEqualTo(channels);
		assertThat(entity.getVersion()).isEqualTo(version);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.getModified()).isEqualTo(modified);
		assertThat(entity.getCreatedBy()).isEqualTo(createdBy);
		assertThat(entity.getModifiedBy()).isEqualTo(modifiedBy);
		assertThat(entity.toString()).contains("customer='" + customer.getId() + "'");
		assertThat(entity.toString()).contains("engagement='" + engagement.getId() + "'");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(ContactEntity.create()).hasAllNullFieldsOrPropertiesExcept("channels", "version");
		assertThat(ContactEntity.create().getChannels()).isEmpty();
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = ContactEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
		assertThat(entity.getModified()).isNull();
	}

	@Test
	void onUpdateSetsModifiedTruncatedToMillisAndKeepsCreated() {
		final var created = now().minusDays(1).truncatedTo(MILLIS);
		final var entity = ContactEntity.create().withCreated(created);

		entity.onUpdate();

		assertThat(entity.getModified()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getModified().truncatedTo(MILLIS));
		assertThat(entity.getCreated()).isEqualTo(created);
	}
}
