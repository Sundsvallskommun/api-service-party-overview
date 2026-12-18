package se.sundsvall.partyoverview.integration.db;

import java.util.ArrayList;
import java.util.List;
import org.hibernate.resource.jdbc.spi.StatementInspector;

/**
 * Records the SQL that Hibernate sends, for the tests that check which statements a read runs. A test configures it
 * with {@code spring.jpa.properties.hibernate.session_factory.statement_inspector}, clears it before the read and reads
 * the statements after it. The tests that use it do not run in parallel.
 */
public class RecordingStatementInspector implements StatementInspector {

	private static final List<String> STATEMENTS = new ArrayList<>();

	@Override
	public String inspect(final String sql) {
		synchronized (STATEMENTS) {
			STATEMENTS.add(sql);
		}
		return sql;
	}

	public static void clear() {
		synchronized (STATEMENTS) {
			STATEMENTS.clear();
		}
	}

	/**
	 * @return the statements since the last {@link #clear()}, in the order they were sent
	 */
	private static List<String> statements() {
		synchronized (STATEMENTS) {
			return List.copyOf(STATEMENTS);
		}
	}

	/**
	 * @param  table a table
	 * @return       the statements since the last {@link #clear()} that read from the table
	 */
	public static List<String> selectsFrom(final String table) {
		return statements().stream()
			.filter(sql -> sql.strip().toLowerCase().startsWith("select") && sql.toLowerCase().matches("(?s).*\\bfrom\\s+" + table + "\\s.*"))
			.toList();
	}

	/**
	 * @param  table a table
	 * @return       the statements since the last {@link #clear()} that delete from the table
	 */
	public static List<String> deletesFrom(final String table) {
		return statements().stream()
			.filter(sql -> sql.toLowerCase().matches("(?s)\\s*delete\\s+from\\s+" + table + "\\b.*"))
			.toList();
	}
}
