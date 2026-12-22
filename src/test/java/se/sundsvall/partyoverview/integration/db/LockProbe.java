package se.sundsvall.partyoverview.integration.db;

import java.sql.SQLException;
import java.util.concurrent.CompletableFuture;
import org.awaitility.core.ConditionTimeoutException;
import org.springframework.jdbc.core.JdbcTemplate;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.awaitility.Awaitility.await;
import static org.springframework.core.NestedExceptionUtils.getMostSpecificCause;

/**
 * Looks at row locks from other connections than the test's own.
 */
public final class LockProbe {

	private static final int ER_LOCK_WAIT_TIMEOUT = 1205;

	private LockProbe() {}

	/**
	 * Tries to lock a row from another thread and connection, without waiting.
	 *
	 * @param  jdbcTemplate the template, used outside any transaction
	 * @param  table        the table
	 * @param  id           the value of the row's column {@code id}
	 * @return              true if another transaction holds the lock, false if the attempt got it
	 */
	public static boolean isLocked(final JdbcTemplate jdbcTemplate, final String table, final String id) {
		return isLocked(jdbcTemplate, table, "id", id);
	}

	/**
	 * Tries to lock a row from another thread and connection, without waiting.
	 *
	 * @param  jdbcTemplate the template, used outside any transaction
	 * @param  table        the table
	 * @param  keyColumn    the row's primary key column
	 * @param  key          the row's primary key
	 * @return              true if another transaction holds the lock, false if the attempt got it
	 */
	public static boolean isLocked(final JdbcTemplate jdbcTemplate, final String table, final String keyColumn, final String key) {
		final var thrown = CompletableFuture.supplyAsync(() -> catchThrowable(
			() -> jdbcTemplate.queryForList("select " + keyColumn + " from " + table + " where " + keyColumn + " = ? for update nowait", key)))
			.join();
		if (thrown == null) {
			return false;
		}
		if (getMostSpecificCause(thrown) instanceof final SQLException e && e.getErrorCode() == ER_LOCK_WAIT_TIMEOUT) {
			return true;
		}
		throw new IllegalStateException("Unexpected failure when locking " + table, thrown);
	}

	/**
	 * Waits until another connection runs a statement that matches the pattern, as a statement does while it waits for a
	 * lock.
	 *
	 * @param  jdbcTemplate the template
	 * @param  pattern      the statement as a {@code LIKE} pattern
	 * @return              true if the statement was seen within ten seconds
	 */
	public static boolean awaitStatement(final JdbcTemplate jdbcTemplate, final String pattern) {
		try {
			await().pollInSameThread().atMost(10, SECONDS).pollInterval(20, MILLISECONDS).until(() -> isRunning(jdbcTemplate, pattern));
			return true;
		} catch (final ConditionTimeoutException _) {
			return false;
		}
	}

	private static boolean isRunning(final JdbcTemplate jdbcTemplate, final String pattern) {
		final var running = jdbcTemplate.queryForObject(
			"select count(*) from information_schema.processlist where id <> connection_id() and info like ?", Integer.class, pattern);
		return running != null && running > 0;
	}
}
