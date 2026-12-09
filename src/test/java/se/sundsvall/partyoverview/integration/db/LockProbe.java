package se.sundsvall.partyoverview.integration.db;

import java.sql.SQLException;
import java.util.concurrent.CompletableFuture;
import org.springframework.jdbc.core.JdbcTemplate;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.core.NestedExceptionUtils.getMostSpecificCause;

/**
 * Looks at row locks from other connections than the test's own.
 */
final class LockProbe {

	private static final int ER_LOCK_WAIT_TIMEOUT = 1205;

	private LockProbe() {}

	/**
	 * Tries to lock a row from another thread and connection, without waiting.
	 *
	 * @param  jdbcTemplate the template, used outside any transaction
	 * @param  table        the table
	 * @param  id           the row's id
	 * @return              true if another transaction holds the lock, false if the attempt got it
	 */
	static boolean isLocked(final JdbcTemplate jdbcTemplate, final String table, final String id) {
		final var thrown = CompletableFuture.supplyAsync(() -> catchThrowable(
			() -> jdbcTemplate.queryForList("select id from " + table + " where id = ? for update nowait", id)))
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
	 * Waits until another connection runs a statement that starts with the prefix, as a statement does while it waits for
	 * a lock.
	 *
	 * @param  jdbcTemplate the template
	 * @param  prefix       the start of the statement
	 * @return              true if the statement was seen within ten seconds
	 */
	static boolean awaitStatement(final JdbcTemplate jdbcTemplate, final String prefix) {
		final var deadline = System.nanoTime() + SECONDS.toNanos(10);
		while (System.nanoTime() < deadline) {
			final var running = jdbcTemplate.queryForObject(
				"select count(*) from information_schema.processlist where id <> connection_id() and info like ?", Integer.class, prefix + "%");
			if (running != null && running > 0) {
				return true;
			}
			try {
				MILLISECONDS.sleep(20);
			} catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
				return false;
			}
		}
		return false;
	}
}
