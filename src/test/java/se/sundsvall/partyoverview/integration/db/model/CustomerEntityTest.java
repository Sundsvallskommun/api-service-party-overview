package se.sundsvall.partyoverview.integration.db.model;

import java.time.OffsetDateTime;
import java.util.Random;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToString;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static com.google.code.beanmatchers.BeanMatchers.registerValueGenerator;
import static java.time.OffsetDateTime.now;
import static java.time.temporal.ChronoUnit.MILLIS;
import static java.time.temporal.ChronoUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class CustomerEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		assertThat(CustomerEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var id = "a3a2daf9-3db5-4305-9977-b5a66227215d";
		final var municipalityId = "municipalityId";
		final var partyId = "partyId";
		final var partyType = PartyType.ENTERPRISE;
		final var name = "name";
		final var nameAddressSourceModified = now().minusDays(6);
		final var protectionLevel = ProtectionLevel.SECRECY_MARKING;
		final var registryPartyId = "registryPartyId";
		final var registryPartyUnknown = true;
		final var legalEntityNotFoundChecked = now().minusDays(13);
		final var created = now().minusDays(14);
		final var modified = now().minusDays(15);

		final var entity = CustomerEntity.create()
			.withId(id)
			.withMunicipalityId(municipalityId)
			.withPartyId(partyId)
			.withPartyType(partyType)
			.withName(name)
			.withNameAddressSourceModified(nameAddressSourceModified)
			.withProtectionLevel(protectionLevel)
			.withRegistryPartyId(registryPartyId)
			.withRegistryPartyUnknown(registryPartyUnknown)
			.withLegalEntityNotFoundChecked(legalEntityNotFoundChecked)
			.withCreated(created)
			.withModified(modified);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getMunicipalityId()).isEqualTo(municipalityId);
		assertThat(entity.getPartyId()).isEqualTo(partyId);
		assertThat(entity.getPartyType()).isEqualTo(partyType);
		assertThat(entity.getName()).isEqualTo(name);
		assertThat(entity.getNameAddressSourceModified()).isEqualTo(nameAddressSourceModified);
		assertThat(entity.getProtectionLevel()).isEqualTo(protectionLevel);
		assertThat(entity.getRegistryPartyId()).isEqualTo(registryPartyId);
		assertThat(entity.isRegistryPartyUnknown()).isEqualTo(registryPartyUnknown);
		assertThat(entity.getLegalEntityNotFoundChecked()).isEqualTo(legalEntityNotFoundChecked);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.getModified()).isEqualTo(modified);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(CustomerEntity.create()).hasAllNullFieldsOrPropertiesExcept("registryPartyUnknown");
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = CustomerEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
		assertThat(entity.getModified()).isNull();
	}

	@Test
	void onUpdateSetsModifiedTruncatedToMillisAndKeepsCreated() {
		final var created = now().minusDays(1).truncatedTo(MILLIS);
		final var entity = CustomerEntity.create().withCreated(created);

		entity.onUpdate();

		assertThat(entity.getModified()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getModified().truncatedTo(MILLIS));
		assertThat(entity.getCreated()).isEqualTo(created);
	}
}
