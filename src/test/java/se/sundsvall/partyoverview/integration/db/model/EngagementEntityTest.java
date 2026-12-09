package se.sundsvall.partyoverview.integration.db.model;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Random;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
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

class EngagementEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
		registerValueGenerator(() -> LocalDate.now().plusDays(new Random().nextInt(1000)), LocalDate.class);
		registerValueGenerator(() -> CustomerEntity.create().withId(randomUUID().toString()), CustomerEntity.class);
	}

	@Test
	void testBean() {
		assertThat(EngagementEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToStringExcluding("customer")));
	}

	@Test
	void testBuilderMethods() {
		final var id = "d074f771-020d-4c3d-9977-145a912b3dbc";
		final var customer = CustomerEntity.create().withId("9483c43f-42d1-4463-9ea4-c2f591e43234");
		final var municipalityId = "municipalityId";
		final var namespace = "namespace";
		final var objectType = ObjectType.ERRAND;
		final var source = "source";
		final var objectId = "objectId";
		final var reference = "reference";
		final var category = "category";
		final var title = "title";
		final var status = "status";
		final var partyProtection = ProtectionLevel.PROTECTED_REGISTRATION;
		final var validFrom = LocalDate.of(2020, 1, 13);
		final var validTo = LocalDate.of(2020, 1, 14);
		final var sourceCreated = now().minusDays(15);
		final var sourceModified = now().minusDays(16);
		final var created = now().minusDays(17);
		final var modified = now().minusDays(18);

		final var entity = EngagementEntity.create()
			.withId(id)
			.withCustomer(customer)
			.withMunicipalityId(municipalityId)
			.withNamespace(namespace)
			.withObjectType(objectType)
			.withSource(source)
			.withObjectId(objectId)
			.withReference(reference)
			.withCategory(category)
			.withTitle(title)
			.withStatus(status)
			.withPartyProtection(partyProtection)
			.withValidFrom(validFrom)
			.withValidTo(validTo)
			.withSourceCreated(sourceCreated)
			.withSourceModified(sourceModified)
			.withCreated(created)
			.withModified(modified);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getCustomer()).isEqualTo(customer);
		assertThat(entity.getMunicipalityId()).isEqualTo(municipalityId);
		assertThat(entity.getNamespace()).isEqualTo(namespace);
		assertThat(entity.getObjectType()).isEqualTo(objectType);
		assertThat(entity.getSource()).isEqualTo(source);
		assertThat(entity.getObjectId()).isEqualTo(objectId);
		assertThat(entity.getReference()).isEqualTo(reference);
		assertThat(entity.getCategory()).isEqualTo(category);
		assertThat(entity.getTitle()).isEqualTo(title);
		assertThat(entity.getStatus()).isEqualTo(status);
		assertThat(entity.getPartyProtection()).isEqualTo(partyProtection);
		assertThat(entity.getValidFrom()).isEqualTo(validFrom);
		assertThat(entity.getValidTo()).isEqualTo(validTo);
		assertThat(entity.getSourceCreated()).isEqualTo(sourceCreated);
		assertThat(entity.getSourceModified()).isEqualTo(sourceModified);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.getModified()).isEqualTo(modified);
		assertThat(entity.toString()).contains("customer='" + customer.getId() + "'");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(EngagementEntity.create()).hasAllNullFieldsOrProperties();
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = EngagementEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
		assertThat(entity.getModified()).isNull();
	}

	@Test
	void onUpdateSetsModifiedTruncatedToMillisAndKeepsCreated() {
		final var created = now().minusDays(1).truncatedTo(MILLIS);
		final var entity = EngagementEntity.create().withCreated(created);

		entity.onUpdate();

		assertThat(entity.getModified()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getModified().truncatedTo(MILLIS));
		assertThat(entity.getCreated()).isEqualTo(created);
	}
}
