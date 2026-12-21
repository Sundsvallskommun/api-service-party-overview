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

class SearchReindexJobEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		assertThat(SearchReindexJobEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var id = "7d4c2b1a-3e5f-4a6b-8c7d-9e0f1a2b3c4d";
		final var heartbeat = now().minusMinutes(1);
		final var finished = now();
		final var created = now().minusMinutes(5);
		final var modified = now().minusMinutes(2);

		final var entity = SearchReindexJobEntity.create()
			.withId(id)
			.withStatus(ReindexJobStatus.COMPLETED)
			.withHeartbeat(heartbeat)
			.withFinished(finished)
			.withCreatedBy("joe01doe")
			.withCreated(created)
			.withModified(modified);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo(id);
		assertThat(entity.getStatus()).isEqualTo(ReindexJobStatus.COMPLETED);
		assertThat(entity.getHeartbeat()).isEqualTo(heartbeat);
		assertThat(entity.getFinished()).isEqualTo(finished);
		assertThat(entity.getCreatedBy()).isEqualTo("joe01doe");
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.getModified()).isEqualTo(modified);
	}

	@Test
	void aRunningJobWithAnOlderHeartbeatIsInterrupted() {
		final var limit = now();

		assertThat(SearchReindexJobEntity.create().withStatus(ReindexJobStatus.RUNNING).withHeartbeat(limit.minusNanos(1_000)).statusAt(limit))
			.isEqualTo(ReindexJobStatus.INTERRUPTED);
		assertThat(SearchReindexJobEntity.create().withStatus(ReindexJobStatus.RUNNING).withHeartbeat(limit).statusAt(limit)).isEqualTo(ReindexJobStatus.RUNNING);
		assertThat(SearchReindexJobEntity.create().withStatus(ReindexJobStatus.FAILED).withHeartbeat(limit.minusDays(1)).statusAt(limit)).isEqualTo(ReindexJobStatus.FAILED);
	}

	@Test
	void aJobEndsWhenItIsFinishedOrStopsWritingItsHeartbeat() {
		final var limit = now();
		final var finished = limit.minusMinutes(1);
		final var heartbeat = limit.minusMinutes(2);

		assertThat(SearchReindexJobEntity.create().withStatus(ReindexJobStatus.RUNNING).withHeartbeat(limit).endedAt(limit)).isNull();
		assertThat(SearchReindexJobEntity.create().withStatus(ReindexJobStatus.RUNNING).withHeartbeat(heartbeat).endedAt(limit)).isEqualTo(heartbeat);
		assertThat(SearchReindexJobEntity.create().withStatus(ReindexJobStatus.COMPLETED).withHeartbeat(heartbeat).withFinished(finished).endedAt(limit)).isEqualTo(finished);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(SearchReindexJobEntity.create()).hasAllNullFieldsOrProperties();
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = SearchReindexJobEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
		assertThat(entity.getModified()).isNull();
	}

	@Test
	void onUpdateSetsModifiedTruncatedToMillisAndKeepsCreated() {
		final var created = now().minusDays(1).truncatedTo(MILLIS);
		final var entity = SearchReindexJobEntity.create().withCreated(created);

		entity.onUpdate();

		assertThat(entity.getModified()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getModified().truncatedTo(MILLIS));
		assertThat(entity.getCreated()).isEqualTo(created);
	}
}
