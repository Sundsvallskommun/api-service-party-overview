package se.sundsvall.partyoverview.integration.db;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.partyoverview.integration.db.SchemaDatabases.Source.FLYWAY;
import static se.sundsvall.partyoverview.integration.db.SchemaDatabases.Source.SCHEMA_SQL;

/**
 * Compares the database that Flyway migrates with a database created from {@code schema.sql}, which is generated from
 * the entities. Hibernate's validation at start compares only the columns.
 */
class SchemaParityTest {

	private static final String FLYWAY_ONLY_TABLES = "('flyway_schema_history', 'shedlock')";
	private static final Set<String> TABLES_WITHOUT_CREATED = Set.of("contact_channel", "contact_setting_channel", "note_participant");
	private static final Set<String> TABLES_WITH_MODIFIED = Set.of("customer", "customer_asserted_protection", "enterprise_profile", "sni_classification", "engagement",
		"contact", "registry_person", "contact_setting", "note", "source_object", "search_reindex_job");

	private static final String TABLES = """
		select concat_ws(' | ', table_name, engine, table_collation)
		from information_schema.tables
		where table_schema = database() and table_type = 'BASE TABLE' and table_name not in""" + FLYWAY_ONLY_TABLES;

	private static final String COLUMNS = """
		select concat_ws(' | ', table_name, column_name, column_type, is_nullable, ifnull(column_default, '-'), ifnull(collation_name, '-'), extra,
			ifnull(generation_expression, '-'))
		from information_schema.columns
		where table_schema = database() and table_name not in""" + FLYWAY_ONLY_TABLES;

	private static final String INDEXES = """
		select concat_ws(' | ', table_name, index_name, seq_in_index, column_name, non_unique, ifnull(sub_part, '-'), index_type)
		from information_schema.statistics
		where table_schema = database() and table_name not in""" + FLYWAY_ONLY_TABLES;

	private static final String FOREIGN_KEYS = """
		select concat_ws(' | ', rc.table_name, rc.constraint_name, rc.referenced_table_name, rc.delete_rule, rc.update_rule,
			group_concat(k.column_name order by k.ordinal_position), group_concat(k.referenced_column_name order by k.ordinal_position))
		from information_schema.referential_constraints rc
		join information_schema.key_column_usage k
			on k.constraint_schema = rc.constraint_schema and k.table_name = rc.table_name and k.constraint_name = rc.constraint_name
		where rc.constraint_schema = database()
		group by rc.table_name, rc.constraint_name, rc.referenced_table_name, rc.delete_rule, rc.update_rule""";

	private static final String CHECK_CONSTRAINTS = """
		select concat_ws(' | ', table_name, constraint_name, check_clause)
		from information_schema.check_constraints
		where constraint_schema = database()""";

	private static JdbcTemplate flyway;
	private static JdbcTemplate generated;

	@BeforeAll
	static void setup() {
		flyway = new JdbcTemplate(SchemaDatabases.dataSource(FLYWAY));
		generated = new JdbcTemplate(SchemaDatabases.dataSource(SCHEMA_SQL));
	}

	@Test
	void tablesAreTheSame() {
		assertThat(rows(flyway, TABLES)).hasSize(29).containsExactlyInAnyOrderElementsOf(rows(generated, TABLES));
	}

	@Test
	void columnsAreTheSame() {
		assertThat(rows(flyway, COLUMNS)).isNotEmpty().containsExactlyInAnyOrderElementsOf(rows(generated, COLUMNS));
	}

	@Test
	void indexesAreTheSame() {
		assertThat(rows(flyway, INDEXES)).isNotEmpty().containsExactlyInAnyOrderElementsOf(rows(generated, INDEXES));
	}

	@Test
	void foreignKeysAreTheSame() {
		assertThat(rows(flyway, FOREIGN_KEYS)).isNotEmpty().containsExactlyInAnyOrderElementsOf(rows(generated, FOREIGN_KEYS));
	}

	@Test
	void everyForeignKeyButTheSniTreeCascades() {
		final var rules = flyway.queryForList("""
			select concat(constraint_name, ' ', delete_rule)
			from information_schema.referential_constraints
			where constraint_schema = database()""", String.class);

		assertThat(rules).hasSize(22).allSatisfy(rule -> assertThat(rule).endsWith(rule.startsWith("fk_sni_classification_parent_code") ? " RESTRICT" : " CASCADE"));
	}

	@Test
	void noTableHasCheckConstraints() {
		assertThat(rows(flyway, CHECK_CONSTRAINTS)).isEmpty();
		assertThat(rows(generated, CHECK_CONSTRAINTS)).isEmpty();
	}

	@Test
	void everyTableHasCreatedAndOnlyChangedRowsHaveModified() {
		final var softly = new SoftAssertions();
		flyway.queryForList("select table_name from information_schema.tables where table_schema = database() and table_name not in" + FLYWAY_ONLY_TABLES, String.class)
			.forEach(table -> {
				softly.assertThat(column(table, "created")).as(table + ".created").isEqualTo(TABLES_WITHOUT_CREATED.contains(table) ? List.of() : List.of("datetime(6) NO -"));
				softly.assertThat(column(table, "modified")).as(table + ".modified").isEqualTo(TABLES_WITH_MODIFIED.contains(table) ? List.of("datetime(6) YES -") : List.of());
			});
		softly.assertAll();
	}

	@Test
	void columnsWithSpecialTypesAndCollations() {
		assertThat(column("contact_channel", "value")).containsExactly("varchar(255) NO utf8mb4_bin");
		assertThat(column("contact_setting_channel", "value")).containsExactly("varchar(255) NO utf8mb4_bin");
		assertThat(column("note_participant", "value")).containsExactly("varchar(255) NO utf8mb4_bin");
		assertThat(column("engagement_role", "role")).containsExactly("varchar(64) NO utf8mb4_bin");
		assertThat(column("note_attachment_data", "data")).containsExactly("longblob NO -");
		assertThat(column("enterprise_profile", "business_description")).first().asString().startsWith("text YES");
		assertThat(column("note", "body")).first().asString().startsWith("text NO");
	}

	@Test
	void flywayCreatesShedlock() {
		assertThat(flyway.queryForList("""
			select concat_ws(' ', column_name, column_type, is_nullable)
			from information_schema.columns
			where table_schema = database() and table_name = 'shedlock'""", String.class))
			.containsExactlyInAnyOrder("name varchar(64) NO", "lock_until timestamp(3) NO", "locked_at timestamp(3) NO", "locked_by varchar(255) NO");
	}

	@Test
	void migrationsCanRunAgainWithoutChangingTheSchema() {
		final var before = schema(flyway);

		SchemaDatabases.runMigrationsAgain();

		assertThat(schema(flyway)).containsExactlyInAnyOrderElementsOf(before);
	}

	private static List<String> schema(final JdbcTemplate jdbcTemplate) {
		return Stream.of(TABLES, COLUMNS, INDEXES, FOREIGN_KEYS).flatMap(sql -> rows(jdbcTemplate, sql).stream()).toList();
	}

	private static List<String> column(final String table, final String column) {
		return flyway.queryForList("""
			select concat_ws(' ', column_type, is_nullable, ifnull(collation_name, '-'))
			from information_schema.columns
			where table_schema = database() and table_name = ? and column_name = ?""", String.class, table, column);
	}

	private static List<String> rows(final JdbcTemplate jdbcTemplate, final String sql) {
		return jdbcTemplate.queryForList(sql, String.class);
	}
}
