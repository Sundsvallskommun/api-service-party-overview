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
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class ContactSettingEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		assertThat(ContactSettingEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCodeExcluding("channels"),
			hasValidBeanEqualsExcluding("channels"),
			hasValidBeanToStringExcluding("channels")));
	}

	@Test
	void testBuilderMethods() {
		final var id = "91ba5f56-b5df-49bb-ba2e-53d6ccda228a";
		final var municipalityId = "municipalityId";
		final var partyId = "partyId";
		final var settingId = "settingId";
		final var sourceModified = now().minusDays(5);
		final var channels = Set.of(ChannelEmbeddable.create().withType(ChannelType.EMAIL).withValue("anna@example.com"));
		final var created = now().minusDays(7);
		final var modified = now().minusDays(8);

		final var entity = ContactSettingEntity.create()
			.withId(id)
			.withMunicipalityId(municipalityId)
			.withPartyId(partyId)
			.withSettingId(settingId)
			.withSourceModified(sourceModified)
			.withChannels(channels)
			.withCreated(created)
			.withModified(modified);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getMunicipalityId()).isEqualTo(municipalityId);
		assertThat(entity.getPartyId()).isEqualTo(partyId);
		assertThat(entity.getSettingId()).isEqualTo(settingId);
		assertThat(entity.getSourceModified()).isEqualTo(sourceModified);
		assertThat(entity.getChannels()).isEqualTo(channels);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.getModified()).isEqualTo(modified);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(ContactSettingEntity.create()).hasAllNullFieldsOrPropertiesExcept("channels");
		assertThat(ContactSettingEntity.create().getChannels()).isEmpty();
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = ContactSettingEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
		assertThat(entity.getModified()).isNull();
	}

	@Test
	void onUpdateSetsModifiedTruncatedToMillisAndKeepsCreated() {
		final var created = now().minusDays(1).truncatedTo(MILLIS);
		final var entity = ContactSettingEntity.create().withCreated(created);

		entity.onUpdate();

		assertThat(entity.getModified()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getModified().truncatedTo(MILLIS));
		assertThat(entity.getCreated()).isEqualTo(created);
	}
}
