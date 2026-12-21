package se.sundsvall.partyoverview.integration.db;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static java.time.ZoneOffset.UTC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;
import static se.sundsvall.partyoverview.integration.db.QueryPlans.explain;
import static se.sundsvall.partyoverview.integration.db.QueryPlans.single;
import static se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository.MAX_ATTEMPTS;

/**
 * Shows that the relay's two queries read {@code idx_search_index_queue_prioritized_created_attempts} in order, without
 * a filesort, and leave the failed rows, which are the oldest, without reading them from the table (§4.3), and that the
 * health's two queries read a range of the same index.
 */
@DataJpaTest(properties = "spring.jpa.properties.hibernate.session_factory.statement_inspector=se.sundsvall.partyoverview.integration.db.RecordingStatementInspector")
@AutoConfigureTestDatabase(replace = NONE)
@ActiveProfiles("junit")
@Transactional(propagation = NOT_SUPPORTED)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SearchIndexQueuePlanTest {

	private static final int ROWS = 5_000;
	private static final int BATCH_SIZE = 500;
	private static final LocalDateTime START = LocalDateTime.of(2026, 1, 1, 0, 0);

	private final String prefix = UUID.randomUUID().toString().substring(0, 8);

	@Autowired
	private SearchIndexQueueRepository searchIndexQueueRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeAll
	void insertData() {
		// Every tenth row is prioritized, and the oldest tenth have failed
		jdbcTemplate.batchUpdate("insert into search_index_queue (customer_id, version, attempts, prioritized, created) values (?, 0, ?, ?, ?)",
			IntStream.range(0, ROWS).mapToObj(i -> new Object[] {
				"%s-%05d".formatted(prefix, i), i < ROWS / 10 ? MAX_ATTEMPTS : 0, i % 10 == 0, Timestamp.valueOf(START.plusSeconds(i))
			}).toList());
		jdbcTemplate.execute("analyze table search_index_queue");
	}

	@AfterAll
	void deleteData() {
		jdbcTemplate.update("delete from search_index_queue where customer_id like ?", prefix + "-%");
	}

	@BeforeEach
	void clearStatements() {
		RecordingStatementInspector.clear();
	}

	@ParameterizedTest
	@ValueSource(booleans = {
		true, false
	})
	void theRelaysQueryReadsTheIndexInOrder(final boolean prioritized) {
		searchIndexQueueRepository.findByPrioritizedAndAttemptsLessThanOrderByCreated(prioritized, MAX_ATTEMPTS, Limit.of(BATCH_SIZE));

		final var statements = RecordingStatementInspector.selectsFrom("search_index_queue");
		assertThat(statements).hasSize(1);
		final var plan = explain(jdbcTemplate, statements.getFirst(), prioritized, MAX_ATTEMPTS, BATCH_SIZE);

		assertThat(plan).singleElement().satisfies(row -> {
			assertThat(row).containsEntry("key", "idx_search_index_queue_prioritized_created_attempts");
			assertThat(row.get("Extra")).asString().contains("Using index condition").doesNotContain("filesort");
		});
	}

	@ParameterizedTest
	@ValueSource(booleans = {
		true, false
	})
	void theHealthsQueryReadsARangeOfTheIndex(final boolean prioritized) {
		final var created = START.plusSeconds(ROWS / 2);
		searchIndexQueueRepository.existsByPrioritizedAndAttemptsLessThanAndCreatedBefore(prioritized, MAX_ATTEMPTS, created.atOffset(UTC));

		final var plan = explain(jdbcTemplate, single(RecordingStatementInspector.selectsFrom("search_index_queue")), prioritized, MAX_ATTEMPTS, Timestamp.valueOf(created), 1);

		assertThat(plan).singleElement().satisfies(row -> {
			assertThat(row).containsEntry("key", "idx_search_index_queue_prioritized_created_attempts").containsEntry("type", "range");
			assertThat(row.get("Extra")).asString().contains("Using index");
		});
	}
}
