package se.sundsvall.partyoverview.integration.db;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;
import static se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository.MAX_ATTEMPTS;

/**
 * Shows that the relay's two queries read {@code idx_search_index_queue_prioritized_created} in order, without a
 * filesort, in a queue with mostly rows without priority and some failed rows (§4.3).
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
		// Every tenth row is prioritized and every hundredth has failed
		jdbcTemplate.batchUpdate("insert into search_index_queue (customer_id, version, attempts, prioritized, created) values (?, 0, ?, ?, ?)",
			IntStream.range(0, ROWS).mapToObj(i -> new Object[] {
				"%s-%05d".formatted(prefix, i), i % 100 == 0 ? MAX_ATTEMPTS : 0, i % 10 == 0, Timestamp.valueOf(START.plusSeconds(i))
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
		final var plan = explain(statements.getFirst(), prioritized, MAX_ATTEMPTS, BATCH_SIZE);

		assertThat(plan).singleElement().satisfies(row -> {
			assertThat(row).containsEntry("key", "idx_search_index_queue_prioritized_created");
			assertThat(row.get("Extra")).asString().doesNotContain("filesort");
		});
	}

	private List<Map<String, Object>> explain(final String sql, final Object... arguments) {
		assertThat(sql.chars().filter(c -> c == '?').count()).as("parameters of %s", sql).isEqualTo(arguments.length);
		return jdbcTemplate.queryForList("explain " + sql, arguments);
	}
}
