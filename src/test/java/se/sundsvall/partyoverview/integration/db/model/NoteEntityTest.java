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

class NoteEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
		registerValueGenerator(() -> CustomerEntity.create().withId(randomUUID().toString()), CustomerEntity.class);
	}

	@Test
	void testBean() {
		assertThat(NoteEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCodeExcluding("participants"),
			hasValidBeanEqualsExcluding("participants"),
			hasValidBeanToStringExcluding("customer", "participants")));
	}

	@Test
	void testBuilderMethods() {
		final var id = "ffd1a112-a0ae-4768-9ab4-e89f47d33bdc";
		final var customer = CustomerEntity.create().withId("97ad6c82-33e5-4f8c-8018-6f1d35a1c078");
		final var namespace = "namespace";
		final var subject = "subject";
		final var body = "body";
		final var participants = Set.of(ParticipantEmbeddable.create().withType(ParticipantType.AD_ACCOUNT).withValue("joe01doe"));
		final var created = now().minusDays(7);
		final var createdBy = "createdBy";
		final var modified = now().minusDays(9);
		final var modifiedBy = "modifiedBy";
		final var version = 3L;

		final var entity = NoteEntity.create()
			.withId(id)
			.withCustomer(customer)
			.withNamespace(namespace)
			.withSubject(subject)
			.withBody(body)
			.withParticipants(participants)
			.withCreated(created)
			.withCreatedBy(createdBy)
			.withModified(modified)
			.withModifiedBy(modifiedBy)
			.withVersion(version);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getCustomer()).isEqualTo(customer);
		assertThat(entity.getNamespace()).isEqualTo(namespace);
		assertThat(entity.getSubject()).isEqualTo(subject);
		assertThat(entity.getBody()).isEqualTo(body);
		assertThat(entity.getParticipants()).isEqualTo(participants);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.getCreatedBy()).isEqualTo(createdBy);
		assertThat(entity.getModified()).isEqualTo(modified);
		assertThat(entity.getModifiedBy()).isEqualTo(modifiedBy);
		assertThat(entity.getVersion()).isEqualTo(version);
		assertThat(entity.toString()).contains("customer='" + customer.getId() + "'");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(NoteEntity.create()).hasAllNullFieldsOrPropertiesExcept("participants", "version");
		assertThat(NoteEntity.create().getParticipants()).isEmpty();
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = NoteEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
		assertThat(entity.getModified()).isNull();
	}

	@Test
	void onUpdateSetsModifiedTruncatedToMillisAndKeepsCreated() {
		final var created = now().minusDays(1).truncatedTo(MILLIS);
		final var entity = NoteEntity.create().withCreated(created);

		entity.onUpdate();

		assertThat(entity.getModified()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getModified().truncatedTo(MILLIS));
		assertThat(entity.getCreated()).isEqualTo(created);
	}
}
