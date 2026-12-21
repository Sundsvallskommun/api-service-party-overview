package se.sundsvall.partyoverview.integration.db;

import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository.QueuedCustomer;
import se.sundsvall.partyoverview.integration.db.model.SearchIndexQueueEntity;

import static java.time.OffsetDateTime.now;
import static java.time.temporal.ChronoUnit.MILLIS;
import static java.time.temporal.ChronoUnit.SECONDS;
import static java.util.UUID.randomUUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;
import static org.hibernate.exception.ConstraintViolationException.ConstraintKind.UNIQUE;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;
import static se.sundsvall.partyoverview.integration.db.LockProbe.isLocked;

@DataJpaTest
@AutoConfigureTestDatabase(replace = NONE)
@ActiveProfiles("junit")
class SearchIndexQueueRepositoryTest {

	private static final String TABLE = "search_index_queue";
	private static final String KEY = "customer_id";

	@Autowired
	private SearchIndexQueueRepository searchIndexQueueRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private EntityManager entityManager;

	@Test
	void markAddsCustomer() {
		final var customerId = randomUUID().toString();

		searchIndexQueueRepository.mark(customerId, true);
		entityManager.clear();

		final var stored = searchIndexQueueRepository.findById(customerId).orElseThrow();
		assertThat(stored.getVersion()).isZero();
		assertThat(stored.getAttempts()).isZero();
		assertThat(stored.isPrioritized()).isTrue();
		assertThat(stored.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(stored.getCreated().truncatedTo(MILLIS));
	}

	@Test
	void markOfMarkedCustomerRaisesVersionAndResetsAttempts() {
		final var customerId = randomUUID().toString();
		searchIndexQueueRepository.mark(customerId, false);
		final var marked = searchIndexQueueRepository.findById(customerId).orElseThrow().withAttempts(3);
		final var created = marked.getCreated();
		entityManager.flush();

		searchIndexQueueRepository.mark(customerId, false);
		searchIndexQueueRepository.mark(customerId, false);
		entityManager.flush();
		entityManager.clear();

		final var stored = searchIndexQueueRepository.findById(customerId).orElseThrow();
		assertThat(stored.getVersion()).isEqualTo(2);
		assertThat(stored.getAttempts()).isZero();
		assertThat(stored.isPrioritized()).isFalse();
		assertThat(stored.getCreated()).isAtSameInstantAs(created);
	}

	@Test
	void prioritizedMarkIsKept() {
		final var prioritizedFirst = randomUUID().toString();
		final var prioritizedLast = randomUUID().toString();

		searchIndexQueueRepository.mark(prioritizedFirst, true);
		searchIndexQueueRepository.mark(prioritizedFirst, false);
		searchIndexQueueRepository.mark(prioritizedLast, false);
		searchIndexQueueRepository.mark(prioritizedLast, true);
		entityManager.flush();
		entityManager.clear();

		assertThat(searchIndexQueueRepository.findById(prioritizedFirst).orElseThrow().isPrioritized()).isTrue();
		assertThat(searchIndexQueueRepository.findById(prioritizedLast).orElseThrow().isPrioritized()).isTrue();
	}

	@Test
	void creatingRowOfMarkedCustomerGivesDuplicateKeyAndKeepsMark() {
		final var customerId = randomUUID().toString();
		searchIndexQueueRepository.mark(customerId, true);
		searchIndexQueueRepository.mark(customerId, false);
		entityManager.flush();
		entityManager.clear();
		final var duplicate = SearchIndexQueueEntity.create().withCustomerId(customerId);

		assertThatThrownBy(() -> searchIndexQueueRepository.saveAndFlush(duplicate))
			.isInstanceOf(DataIntegrityViolationException.class)
			.cause().isInstanceOfSatisfying(ConstraintViolationException.class, violation -> assertThat(violation.getKind()).isEqualTo(UNIQUE));
		entityManager.clear();
		final var stored = searchIndexQueueRepository.findById(customerId).orElseThrow();
		assertThat(stored.getVersion()).isOne();
		assertThat(stored.isPrioritized()).isTrue();
	}

	@Test
	void savingCreatedOrReadRowAgainUpdatesIt() {
		final var customerId = randomUUID().toString();
		final var created = searchIndexQueueRepository.saveAndFlush(SearchIndexQueueEntity.create().withCustomerId(customerId));
		entityManager.detach(created);
		created.setAttempts(1);
		searchIndexQueueRepository.saveAndFlush(created);
		entityManager.clear();
		final var read = searchIndexQueueRepository.findById(customerId).orElseThrow();
		entityManager.detach(read);
		read.setAttempts(2);
		searchIndexQueueRepository.saveAndFlush(read);
		entityManager.clear();

		assertThat(searchIndexQueueRepository.findById(customerId)).get().extracting(SearchIndexQueueEntity::getAttempts).isEqualTo(2);
	}

	@Test
	@Transactional(propagation = NOT_SUPPORTED)
	void markLocksRowUntilTransactionEnds() {
		final var customerId = randomUUID().toString();
		final var template = new TransactionTemplate(transactionManager);

		try {
			template.executeWithoutResult(_ -> {
				searchIndexQueueRepository.mark(customerId, false);

				assertThat(isLocked(jdbcTemplate, TABLE, KEY, customerId)).isTrue();
			});
			assertThat(isLocked(jdbcTemplate, TABLE, KEY, customerId)).isFalse();

			template.executeWithoutResult(_ -> {
				searchIndexQueueRepository.mark(customerId, false);

				assertThat(isLocked(jdbcTemplate, TABLE, KEY, customerId)).isTrue();
			});
			assertThat(isLocked(jdbcTemplate, TABLE, KEY, customerId)).isFalse();
		} finally {
			jdbcTemplate.update("delete from search_index_queue where customer_id = ?", customerId);
		}
	}

	@Test
	@Transactional(propagation = NOT_SUPPORTED)
	void markRequiresTransaction() {
		final var customerId = randomUUID().toString();

		assertThatThrownBy(() -> searchIndexQueueRepository.mark(customerId, false)).isInstanceOf(IllegalTransactionStateException.class);
		assertThat(searchIndexQueueRepository.findById(customerId)).isEmpty();
	}

	@Test
	void theRelayReadsTheOldestRowsWithFewerAttemptsPerPriority() {
		searchIndexQueueRepository.deleteAll();
		insert("b", 0, 0, false, "2026-01-02 00:00:00");
		insert("a", 0, 0, false, "2026-01-03 00:00:00");
		insert("c", 4, 4, false, "2026-01-01 00:00:00");
		insert("d", 0, 5, false, "2026-01-01 00:00:00");
		insert("e", 2, 0, true, "2026-01-04 00:00:00");

		assertThat(searchIndexQueueRepository.findByPrioritizedAndAttemptsLessThanOrderByCreated(false, 5, Limit.of(10)))
			.extracting(QueuedCustomer::getCustomerId, QueuedCustomer::getVersion)
			.containsExactly(tuple("c", 4L), tuple("b", 0L), tuple("a", 0L));
		assertThat(searchIndexQueueRepository.findByPrioritizedAndAttemptsLessThanOrderByCreated(false, 5, Limit.of(2)))
			.extracting(QueuedCustomer::getCustomerId)
			.containsExactly("c", "b");
		assertThat(searchIndexQueueRepository.findByPrioritizedAndAttemptsLessThanOrderByCreated(true, 5, Limit.of(10)))
			.extracting(QueuedCustomer::getCustomerId, QueuedCustomer::getVersion)
			.containsExactly(tuple("e", 2L));
	}

	@Test
	void aRowIsDeletedOnlyWithTheVersionThatWasRead() {
		insert("a", 3, 0, false, "2026-01-01 00:00:00");

		assertThat(searchIndexQueueRepository.deleteByCustomerIdAndVersion("a", 2)).isZero();
		assertThat(searchIndexQueueRepository.deleteByCustomerIdAndVersion("a", 3)).isOne();
		assertThat(searchIndexQueueRepository.existsById("a")).isFalse();
	}

	@Test
	void anAttemptIsCountedOnlyWithTheVersionThatWasRead() {
		insert("a", 3, 1, false, "2026-01-01 00:00:00");

		assertThat(searchIndexQueueRepository.incrementAttempts("a", 2)).isZero();
		assertThat(searchIndexQueueRepository.incrementAttempts("a", 3)).isOne();
		entityManager.clear();

		assertThat(searchIndexQueueRepository.findById("a").orElseThrow().getAttempts()).isEqualTo(2);
	}

	@Test
	void failedRowsAreTheRowsWithFiveAttempts() {
		searchIndexQueueRepository.deleteAll();
		insert("a", 0, 4, false, "2026-01-01 00:00:00");
		assertThat(searchIndexQueueRepository.existsByAttemptsGreaterThanEqual(SearchIndexQueueRepository.MAX_ATTEMPTS)).isFalse();

		insert("b", 0, 5, false, "2026-01-01 00:00:00");
		assertThat(searchIndexQueueRepository.existsByAttemptsGreaterThanEqual(SearchIndexQueueRepository.MAX_ATTEMPTS)).isTrue();
	}

	@Test
	void aPendingRowHasFewerAttemptsAndWasCreatedBeforeTheTime() {
		searchIndexQueueRepository.deleteAll();
		insert("a", 0, 5, false, "2026-01-01 00:00:00");
		insert("b", 0, 4, true, "2026-01-02 00:00:00");
		insert("c", 0, 0, false, "2026-01-03 00:00:00");

		assertThat(searchIndexQueueRepository.existsPendingCreatedBefore(OffsetDateTime.parse("2026-01-02T00:00:00Z"))).isFalse();
		assertThat(searchIndexQueueRepository.existsPendingCreatedBefore(OffsetDateTime.parse("2026-01-02T00:00:01Z"))).isTrue();

		jdbcTemplate.update("delete from search_index_queue where customer_id = 'b'");
		assertThat(searchIndexQueueRepository.existsPendingCreatedBefore(OffsetDateTime.parse("2026-01-03T00:00:00Z"))).isFalse();
		assertThat(searchIndexQueueRepository.existsPendingCreatedBefore(OffsetDateTime.parse("2026-01-03T00:00:01Z"))).isTrue();
	}

	@Test
	void theQueueIsDeletedInBatches() {
		searchIndexQueueRepository.deleteAll();
		insert("a", 0, 0, false, "2026-01-01 00:00:00");
		insert("b", 0, 5, true, "2026-01-01 00:00:00");
		insert("c", 0, 0, false, "2026-01-01 00:00:00");

		assertThat(searchIndexQueueRepository.deleteSome(2)).isEqualTo(2);
		assertThat(searchIndexQueueRepository.deleteSome(2)).isOne();
		assertThat(searchIndexQueueRepository.deleteSome(2)).isZero();
		assertThat(searchIndexQueueRepository.count()).isZero();
	}

	@Test
	void markFailedAddsACustomerWithFiveAttempts() {
		final var customerId = randomUUID().toString();

		searchIndexQueueRepository.markFailed(customerId);
		entityManager.clear();

		final var stored = searchIndexQueueRepository.findById(customerId).orElseThrow();
		assertThat(stored.getAttempts()).isEqualTo(SearchIndexQueueRepository.MAX_ATTEMPTS);
		assertThat(stored.getVersion()).isZero();
		assertThat(stored.isPrioritized()).isFalse();
	}

	@Test
	void markFailedLeavesALaterMarkForTheRelay() {
		insert("a", 3, 0, true, "2026-01-01 00:00:00");
		final var created = searchIndexQueueRepository.findById("a").orElseThrow().getCreated();
		entityManager.clear();

		searchIndexQueueRepository.markFailed("a");
		entityManager.flush();
		entityManager.clear();

		final var stored = searchIndexQueueRepository.findById("a").orElseThrow();
		assertThat(stored.getAttempts()).isZero();
		assertThat(stored.getVersion()).isEqualTo(3);
		assertThat(stored.isPrioritized()).isTrue();
		assertThat(stored.getCreated()).isAtSameInstantAs(created);
	}

	private void insert(final String customerId, final long version, final int attempts, final boolean prioritized, final String created) {
		jdbcTemplate.update("insert into search_index_queue (customer_id, version, attempts, prioritized, created) values (?, ?, ?, ?, ?)", customerId, version, attempts,
			prioritized, created);
	}
}
