package se.sundsvall.partyoverview.integration.db;

import java.util.EnumMap;
import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.mariadb.MariaDBContainer;

/**
 * The schema in two databases in one MariaDB container, which starts the first time a database is asked for and is
 * shared by all tests: one database that Flyway migrates and one created from {@code schema.sql}, which is generated
 * from the entities.
 */
final class SchemaDatabases {

	/**
	 * Where a database's schema comes from.
	 */
	enum Source {
		FLYWAY,
		SCHEMA_SQL
	}

	private static final int MARIADB_PORT = 3306;
	/** Only root may create databases. The container gives root the same password as its own user. */
	private static final String ROOT = "root";
	private static final MariaDBContainer CONTAINER = new MariaDBContainer("mariadb:10.6");
	private static final Map<Source, DataSource> DATA_SOURCES = new EnumMap<>(Source.class);

	private SchemaDatabases() {}

	/**
	 * Returns the database whose schema comes from the source, and creates it the first time.
	 *
	 * @param  source where the schema comes from
	 * @return        the database
	 */
	static synchronized DataSource dataSource(final Source source) {
		return DATA_SOURCES.computeIfAbsent(source, SchemaDatabases::create);
	}

	/**
	 * Runs Flyway's migrations again on the database that Flyway has migrated, in the order Flyway applied them.
	 */
	static void runMigrationsAgain() {
		final var dataSource = dataSource(Source.FLYWAY);
		for (final var migration : flyway(dataSource).info().applied()) {
			new ResourceDatabasePopulator(new ClassPathResource("db/migration/" + migration.getScript())).execute(dataSource);
		}
	}

	private static DataSource create(final Source source) {
		if (!CONTAINER.isRunning()) {
			CONTAINER.start();
		}
		final var name = source.name().toLowerCase();
		new JdbcTemplate(new DriverManagerDataSource(CONTAINER.getJdbcUrl(), ROOT, CONTAINER.getPassword())).execute("create database " + name);
		final var dataSource = new DriverManagerDataSource("jdbc:mariadb://%s:%d/%s".formatted(CONTAINER.getHost(), CONTAINER.getMappedPort(MARIADB_PORT), name),
			ROOT, CONTAINER.getPassword());
		switch (source) {
			case FLYWAY -> flyway(dataSource).migrate();
			case SCHEMA_SQL -> new ResourceDatabasePopulator(new ClassPathResource("db/schema/schema.sql")).execute(dataSource);
		}
		return dataSource;
	}

	private static Flyway flyway(final DataSource dataSource) {
		return Flyway.configure().dataSource(dataSource).load();
	}
}
