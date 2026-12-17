package se.sundsvall.partyoverview.integration.db;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;

/**
 * Checks with EXPLAIN that the technical log's queries use the indexes of §4.3: the nightly purge reads the oldest rows
 * through {@code idx_technical_log_created}, a party's log is read and deleted through the index on municipality,
 * party and {@code created}, and a municipality's rows are deleted through the index on municipality and
 * {@code created}. As in production, few rows are older than the purge's cutoff. The statements are the ones
 * the repository sends, recorded by {@link RecordingStatementInspector}, and the data is committed and analyzed so that
 * the optimizer sees realistic statistics.
 */
@DataJpaTest(properties = "spring.jpa.properties.hibernate.session_factory.statement_inspector=se.sundsvall.partyoverview.integration.db.RecordingStatementInspector")
@AutoConfigureTestDatabase(replace = NONE)
@ActiveProfiles("junit")
@Transactional(propagation = NOT_SUPPORTED)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TechnicalLogQueryPlanTest {

	private static final String MUNICIPALITY_ID = "2262";
	private static final String OTHER_MUNICIPALITY_ID = "2281";
	private static final int PARTIES = 500;
	private static final int ROWS_PER_PARTY = 10;
	private static final int OLD_ROWS = 50;
	private static final LocalDateTime FIRST = LocalDateTime.of(2024, 1, 1, 0, 0);
	private static final OffsetDateTime CUTOFF = OffsetDateTime.of(2021, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);

	private final List<String> partyIds = IntStream.range(0, PARTIES).mapToObj(_ -> UUID.randomUUID().toString()).toList();

	@Autowired
	private TechnicalLogRepository technicalLogRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@BeforeAll
	void insertData() {
		final var rows = IntStream.range(0, PARTIES * ROWS_PER_PARTY).mapToObj(i -> new Object[] {
			UUID.randomUUID().toString(), i % 2 == 0 ? MUNICIPALITY_ID : OTHER_MUNICIPALITY_ID, partyIds.get(i % PARTIES), Timestamp.valueOf(FIRST.plusMinutes(i * 97L))
		}).toList();
		final var oldRows = IntStream.range(0, OLD_ROWS).mapToObj(i -> new Object[] {
			UUID.randomUUID().toString(), MUNICIPALITY_ID, partyIds.get(i), Timestamp.valueOf(LocalDateTime.of(2019, 1, 1, 0, 0).plusDays(i))
		}).toList();
		final var insert = "insert into technical_log (id, municipality_id, party_id, channel, outcome, created) values (?, ?, ?, 'MESSAGE', 'ENGAGEMENT_UPDATED', ?)";
		jdbcTemplate.batchUpdate(insert, rows);
		jdbcTemplate.batchUpdate(insert, oldRows);
		jdbcTemplate.execute("analyze table technical_log");
	}

	@AfterAll
	void deleteData() {
		jdbcTemplate.batchUpdate("delete from technical_log where party_id = ?", partyIds.stream().map(partyId -> new Object[] {
			partyId
		}).toList());
	}

	@BeforeEach
	void clearStatements() {
		RecordingStatementInspector.clear();
	}

	@Test
	void thePurgeReadsTheOldestRowsThroughTheIndexOnCreated() {
		read(() -> technicalLogRepository.findIdsByCreatedBefore(CUTOFF, Limit.of(1000)));

		final var plan = explain(single(RecordingStatementInspector.selectsFrom("technical_log")), timestamp(CUTOFF), 1000);

		assertThat(plan).singleElement().satisfies(row -> {
			assertThat(row).containsEntry("key", "idx_technical_log_created");
			assertThat(row.get("Extra")).asString().doesNotContain("filesort");
		});
	}

	@Test
	void aPartysLogIsReadInOrderThroughTheIndexOnMunicipalityPartyAndCreated() {
		read(() -> technicalLogRepository.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, partyIds.getFirst(),
			PageRequest.of(1, 20, Sort.by(Order.desc("created"), Order.desc("id")))));

		final var select = single(RecordingStatementInspector.selectsFrom("technical_log").stream()
			.filter(sql -> sql.toLowerCase().contains("order by"))
			.toList());
		final var plan = explain(select, MUNICIPALITY_ID, partyIds.getFirst(), 20, 20);

		assertThat(plan).singleElement().satisfies(row -> {
			assertThat(row).containsEntry("key", "idx_technical_log_municipality_id_party_id_created");
			assertThat(row.get("Extra")).asString().doesNotContain("filesort");
		});
	}

	@Test
	void aPartysRowsAreFoundForDeletionThroughTheIndexOnMunicipalityPartyAndCreated() {
		read(() -> technicalLogRepository.findIdsByMunicipalityIdAndPartyId(MUNICIPALITY_ID, partyIds.getFirst(), Limit.of(1000)));
		read(() -> technicalLogRepository.findIdsByMunicipalityIdAndPartyIdAndCreatedBefore(MUNICIPALITY_ID, partyIds.getFirst(), CUTOFF, Limit.of(1000)));

		final var selects = RecordingStatementInspector.selectsFrom("technical_log");
		assertThat(selects).hasSize(2);

		assertThat(explain(selects.getFirst(), MUNICIPALITY_ID, partyIds.getFirst(), 1000)).singleElement()
			.satisfies(row -> assertThat(row).containsEntry("key", "idx_technical_log_municipality_id_party_id_created"));
		assertThat(explain(selects.getLast(), MUNICIPALITY_ID, partyIds.getFirst(), timestamp(CUTOFF), 1000)).singleElement()
			.satisfies(row -> assertThat(row).containsEntry("key", "idx_technical_log_municipality_id_party_id_created"));
	}

	/**
	 * A range on both columns starts each batch at the municipality's oldest row left, also when most of its rows are
	 * older than createdBefore. The index on municipality, party and {@code created} would read the municipality's newer
	 * rows again in every batch.
	 */
	@Test
	void aMunicipalitysRowsAreFoundForDeletionThroughTheIndexOnMunicipalityAndCreated() {
		final var middleOfTheRows = OffsetDateTime.of(2024, 6, 1, 0, 0, 0, 0, ZoneOffset.UTC);
		read(() -> technicalLogRepository.findIdsByMunicipalityIdAndCreatedBefore(MUNICIPALITY_ID, CUTOFF, Limit.of(1000)));

		final var select = single(RecordingStatementInspector.selectsFrom("technical_log"));

		assertThat(List.of(CUTOFF, middleOfTheRows)).allSatisfy(createdBefore -> assertThat(explain(select, MUNICIPALITY_ID, timestamp(createdBefore), 1000))
			.as("createdBefore %s", createdBefore)
			.singleElement()
			.satisfies(row -> assertThat(row)
				.containsEntry("key", "idx_technical_log_municipality_id_created")
				.containsEntry("type", "range")));
	}

	private void read(final Runnable read) {
		final var template = new TransactionTemplate(transactionManager);
		template.setReadOnly(true);
		template.executeWithoutResult(_ -> read.run());
	}

	private static String single(final List<String> statements) {
		assertThat(statements).hasSize(1);
		return statements.getFirst();
	}

	private List<Map<String, Object>> explain(final String sql, final Object... arguments) {
		assertThat(sql.chars().filter(c -> c == '?').count()).as("parameters of %s", sql).isEqualTo(arguments.length);
		return jdbcTemplate.queryForList("explain " + sql, arguments);
	}

	/**
	 * @return the point in time as the UTC timestamp that the column stores
	 */
	private static Timestamp timestamp(final OffsetDateTime dateTime) {
		return Timestamp.valueOf(dateTime.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime());
	}
}
