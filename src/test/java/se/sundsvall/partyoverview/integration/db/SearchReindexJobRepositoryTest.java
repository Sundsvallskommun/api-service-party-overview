package se.sundsvall.partyoverview.integration.db;

import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;
import se.sundsvall.partyoverview.integration.db.SearchReindexJobRepository.JobId;
import se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus;
import se.sundsvall.partyoverview.integration.db.model.SearchReindexJobEntity;

import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.COMPLETED;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.FAILED;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.INTERRUPTED;
import static se.sundsvall.partyoverview.integration.db.model.ReindexJobStatus.RUNNING;

@DataJpaTest
@AutoConfigureTestDatabase(replace = NONE)
@ActiveProfiles("junit")
class SearchReindexJobRepositoryTest {

	private static final OffsetDateTime NOW = OffsetDateTime.now(systemDefault()).truncatedTo(MILLIS);

	@Autowired
	private SearchReindexJobRepository repository;

	@Autowired
	private EntityManager entityManager;

	@BeforeEach
	void deleteJobs() {
		repository.deleteAllInBatch();
	}

	@Test
	void savesAJob() {
		final var saved = repository.saveAndFlush(SearchReindexJobEntity.create().withStatus(RUNNING).withHeartbeat(NOW).withCreatedBy("joe01doe"));
		entityManager.clear();

		final var stored = repository.findById(saved.getId()).orElseThrow();
		assertThat(stored.getId()).hasSize(36);
		assertThat(stored.getStatus()).isEqualTo(RUNNING);
		assertThat(stored.getHeartbeat()).isAtSameInstantAs(NOW);
		assertThat(stored.getCreatedBy()).isEqualTo("joe01doe");
		assertThat(stored.getCreated()).isNotNull();
		assertThat(stored.getFinished()).isNull();
		assertThat(stored.getModified()).isNull();
	}

	@Test
	void listsTheJobsTheLatestFirst() {
		final var first = save(COMPLETED, NOW.minusDays(2));
		final var second = save(FAILED, NOW.minusDays(1));
		final var third = save(RUNNING, NOW);

		assertThat(repository.findAllByOrderByCreatedDescIdDesc()).extracting(SearchReindexJobEntity::getId).containsExactly(third, second, first);
		assertThat(repository.findIdsByStatusNotOrderByCreatedDescIdDesc(RUNNING)).extracting(JobId::getId).containsExactly(second, first);
		assertThat(repository.findFirstByOrderByCreatedDescIdDesc()).map(SearchReindexJobEntity::getId).contains(third);
	}

	@Test
	void findsNoLatestJobWhenThereIsNone() {
		assertThat(repository.findFirstByOrderByCreatedDescIdDesc()).isEmpty();
	}

	@Test
	void interruptsTheRunningJobsWithTheirHeartbeatAsFinished() {
		final var heartbeat = NOW.minusMinutes(6);
		final var running = save(RUNNING, heartbeat);
		final var completed = save(COMPLETED, NOW.minusDays(1));

		assertThat(repository.interruptRunning(NOW)).isOne();

		final var interrupted = repository.findById(running).orElseThrow();
		assertThat(interrupted.getStatus()).isEqualTo(INTERRUPTED);
		assertThat(interrupted.getFinished()).isAtSameInstantAs(heartbeat);
		assertThat(interrupted.getModified()).isAtSameInstantAs(NOW);
		assertThat(repository.findById(completed).orElseThrow().getStatus()).isEqualTo(COMPLETED);
	}

	@Test
	void findsARunningJobWithALaterHeartbeat() {
		save(RUNNING, NOW.minusMinutes(6));
		save(COMPLETED, NOW);

		assertThat(repository.existsByStatusAndHeartbeatAfter(RUNNING, NOW.minusMinutes(5))).isFalse();
		assertThat(repository.existsByStatusAndHeartbeatAfter(RUNNING, NOW.minusMinutes(7))).isTrue();
	}

	@Test
	void writesTheHeartbeatOfARunningJobOnly() {
		final var running = save(RUNNING, NOW.minusMinutes(1));
		final var completed = save(COMPLETED, NOW.minusMinutes(1));

		assertThat(repository.beat(running, NOW)).isOne();
		assertThat(repository.beat(completed, NOW)).isZero();
		entityManager.clear();

		final var stored = repository.findById(running).orElseThrow();
		assertThat(stored.getHeartbeat()).isAtSameInstantAs(NOW);
		assertThat(stored.getModified()).isAtSameInstantAs(NOW);
	}

	@Test
	void endsARunningJobOnly() {
		final var running = save(RUNNING, NOW.minusMinutes(1));
		final var interrupted = save(INTERRUPTED, NOW.minusMinutes(1));

		assertThat(repository.finish(running, COMPLETED, NOW)).isOne();
		assertThat(repository.finish(interrupted, COMPLETED, NOW)).isZero();
		entityManager.clear();

		final var stored = repository.findById(running).orElseThrow();
		assertThat(stored.getStatus()).isEqualTo(COMPLETED);
		assertThat(stored.getFinished()).isAtSameInstantAs(NOW);
		assertThat(repository.findById(interrupted).orElseThrow().getStatus()).isEqualTo(INTERRUPTED);
	}

	private String save(final ReindexJobStatus status, final OffsetDateTime time) {
		final var saved = repository.saveAndFlush(SearchReindexJobEntity.create().withStatus(status).withHeartbeat(time).withCreatedBy("joe01doe"));
		saved.setCreated(time);
		repository.saveAndFlush(saved);
		return saved.getId();
	}
}
