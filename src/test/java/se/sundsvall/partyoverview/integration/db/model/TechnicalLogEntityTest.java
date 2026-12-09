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

class TechnicalLogEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		assertThat(TechnicalLogEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var id = "a25c4f14-2d8f-47ff-84bd-3463deb6b73f";
		final var municipalityId = "municipalityId";
		final var partyId = "partyId";
		final var channel = LogChannel.MESSAGE;
		final var messageId = "messageId";
		final var requestId = "requestId";
		final var source = "source";
		final var objectType = ObjectType.ASSET;
		final var objectId = "objectId";
		final var operation = Operation.DELETE;
		final var sourceVersion = 11L;
		final var outcome = Outcome.PROTECTION_CHANGED;
		final var performedBy = "performedBy";
		final var protectionLevel = ProtectionLevel.PROTECTED_REGISTRATION;
		final var created = now().minusDays(15);

		final var entity = TechnicalLogEntity.create()
			.withId(id)
			.withMunicipalityId(municipalityId)
			.withPartyId(partyId)
			.withChannel(channel)
			.withMessageId(messageId)
			.withRequestId(requestId)
			.withSource(source)
			.withObjectType(objectType)
			.withObjectId(objectId)
			.withOperation(operation)
			.withSourceVersion(sourceVersion)
			.withOutcome(outcome)
			.withPerformedBy(performedBy)
			.withProtectionLevel(protectionLevel)
			.withCreated(created);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getMunicipalityId()).isEqualTo(municipalityId);
		assertThat(entity.getPartyId()).isEqualTo(partyId);
		assertThat(entity.getChannel()).isEqualTo(channel);
		assertThat(entity.getMessageId()).isEqualTo(messageId);
		assertThat(entity.getRequestId()).isEqualTo(requestId);
		assertThat(entity.getSource()).isEqualTo(source);
		assertThat(entity.getObjectType()).isEqualTo(objectType);
		assertThat(entity.getObjectId()).isEqualTo(objectId);
		assertThat(entity.getOperation()).isEqualTo(operation);
		assertThat(entity.getSourceVersion()).isEqualTo(sourceVersion);
		assertThat(entity.getOutcome()).isEqualTo(outcome);
		assertThat(entity.getPerformedBy()).isEqualTo(performedBy);
		assertThat(entity.getProtectionLevel()).isEqualTo(protectionLevel);
		assertThat(entity.getCreated()).isEqualTo(created);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(TechnicalLogEntity.create()).hasAllNullFieldsOrProperties();
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = TechnicalLogEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
	}
}
