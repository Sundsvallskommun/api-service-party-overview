package se.sundsvall.partyoverview.integration.db;

import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Explains the statements that Hibernate sends, for the tests that show which index a query reads.
 */
final class QueryPlans {

	private QueryPlans() {}

	/**
	 * Runs the reads in a read-only transaction, as the services do.
	 *
	 * @param transactionManager the transaction manager
	 * @param reads              the reads
	 */
	static void readOnly(final PlatformTransactionManager transactionManager, final Runnable reads) {
		final var template = new TransactionTemplate(transactionManager);
		template.setReadOnly(true);
		template.executeWithoutResult(_ -> reads.run());
	}

	/**
	 * @param  statements the statements that one call sent
	 * @return            the only statement
	 */
	static String single(final List<String> statements) {
		assertThat(statements).hasSize(1);
		return statements.getFirst();
	}

	/**
	 * @param  jdbcTemplate the template
	 * @param  sql          the statement, with one {@code ?} per argument
	 * @param  arguments    the statement's parameters
	 * @return              the rows of the statement's plan
	 */
	static List<Map<String, Object>> explain(final JdbcTemplate jdbcTemplate, final String sql, final Object... arguments) {
		assertThat(sql.chars().filter(c -> c == '?').count()).as("parameters of %s", sql).isEqualTo(arguments.length);
		return jdbcTemplate.queryForList("explain " + sql, arguments);
	}

	/**
	 * @param  dateTime a point in time
	 * @return          the point in time as the UTC timestamp that the column stores
	 */
	static Timestamp timestamp(final OffsetDateTime dateTime) {
		return Timestamp.valueOf(dateTime.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime());
	}
}
