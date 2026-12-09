package se.sundsvall.partyoverview.integration.db;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.partyoverview.integration.db.SchemaDatabases.Source;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Shows that the foreign keys delete a customer's rows, and a label's rows in {@code customer_label}, and nothing else,
 * both in the database that Flyway migrates and in the one created from {@code schema.sql}.
 */
class CascadeTest {

	private static final ResourceDatabasePopulator TEST_DATA = new ResourceDatabasePopulator(new ClassPathResource("db/scripts/testdata-cascade.sql"));

	private static final List<Rows> ROWS_OF_CUSTOMER_A = List.of(
		new Rows("customer", "id", "customer-a"),
		new Rows("customer_address", "customer_id", "customer-a"),
		new Rows("engagement", "customer_id", "customer-a"),
		new Rows("engagement_history", "engagement_id", "engagement-a"),
		new Rows("engagement_role", "engagement_id", "engagement-a"),
		new Rows("contact", "customer_id", "customer-a"),
		new Rows("contact_channel", "contact_id", "contact-a"),
		new Rows("note", "customer_id", "customer-a"),
		new Rows("note_history", "note_id", "note-a"),
		new Rows("note_participant", "note_id", "note-a"),
		new Rows("note_attachment", "note_id", "note-a"),
		new Rows("note_attachment_data", "note_attachment_id", "attachment-a"),
		new Rows("customer_asserted_protection", "customer_id", "customer-a"),
		new Rows("enterprise_profile", "customer_id", "customer-a"),
		new Rows("enterprise_workplace", "customer_id", "customer-a"),
		new Rows("enterprise_workplace_address", "workplace_id", "workplace-a"),
		new Rows("enterprise_workplace_sni_code", "workplace_id", "workplace-a"),
		new Rows("enterprise_proceeding", "customer_id", "customer-a"),
		new Rows("customer_label", "customer_id", "customer-a"));

	private static final List<Rows> ROWS_OUTSIDE_CUSTOMER_A = List.of(
		new Rows("technical_log", "party_id", "party-a"),
		new Rows("source_object", "object_id", "party-a"),
		new Rows("source_object", "object_id", "errand-1"),
		new Rows("search_index_queue", "customer_id", "customer-a"),
		new Rows("registry_person", "party_id", "registry-party-a"),
		new Rows("registry_person", "party_id", "party-b"),
		new Rows("contact_setting", "party_id", "party-a"),
		new Rows("contact_setting_channel", "contact_setting_id", "contact-setting-a"),
		new Rows("sni_classification", "code", "56100"),
		new Rows("label", "id", "label-1"),
		new Rows("label", "id", "label-2"),
		new Rows("contact", "party_id", "party-a"),
		new Rows("contact_channel", "contact_id", "contact-b-is-a"),
		new Rows("customer", "id", "customer-b"),
		new Rows("customer_address", "customer_id", "customer-b"),
		new Rows("engagement", "customer_id", "customer-b"),
		new Rows("engagement_role", "engagement_id", "engagement-b"),
		new Rows("note", "customer_id", "customer-b"),
		new Rows("customer_label", "customer_id", "customer-b"));

	@ParameterizedTest
	@EnumSource(Source.class)
	void deleteOfCustomerDeletesItsRowsOnly(final Source source) {
		withTestDataRolledBack(source, jdbcTemplate -> {
			final var outsideBefore = count(jdbcTemplate, ROWS_OUTSIDE_CUSTOMER_A);
			assertThat(count(jdbcTemplate, ROWS_OF_CUSTOMER_A)).allSatisfy((rows, count) -> assertThat(count).as(rows).isPositive());
			assertThat(outsideBefore).allSatisfy((rows, count) -> assertThat(count).as(rows).isPositive());

			jdbcTemplate.update("delete from customer where id = ?", "customer-a");

			assertThat(count(jdbcTemplate, ROWS_OF_CUSTOMER_A)).allSatisfy((rows, count) -> assertThat(count).as(rows).isZero());
			assertThat(count(jdbcTemplate, ROWS_OUTSIDE_CUSTOMER_A)).isEqualTo(outsideBefore);
		});
	}

	@ParameterizedTest
	@EnumSource(Source.class)
	void deleteOfLabelDeletesItsCustomerLabelsOnly(final Source source) {
		withTestDataRolledBack(source, jdbcTemplate -> {
			final var labelOne = new Rows("customer_label", "label_id", "label-1");
			final var otherRows = List.of(
				new Rows("customer_label", "label_id", "label-2"),
				new Rows("label", "id", "label-2"),
				new Rows("customer", "id", "customer-a"),
				new Rows("customer", "id", "customer-b"));
			final var otherBefore = count(jdbcTemplate, otherRows);
			assertThat(labelOne.count(jdbcTemplate)).isEqualTo(2);

			jdbcTemplate.update("delete from label where id = ?", "label-1");

			assertThat(labelOne.count(jdbcTemplate)).isZero();
			assertThat(count(jdbcTemplate, otherRows)).isEqualTo(otherBefore).allSatisfy((rows, count) -> assertThat(count).as(rows).isPositive());
		});
	}

	private static void withTestDataRolledBack(final Source source, final Consumer<JdbcTemplate> test) {
		final var dataSource = SchemaDatabases.dataSource(source);
		new TransactionTemplate(new DataSourceTransactionManager(dataSource)).executeWithoutResult(status -> {
			status.setRollbackOnly();
			TEST_DATA.execute(dataSource);
			test.accept(new JdbcTemplate(dataSource));
		});
	}

	private static Map<String, Integer> count(final JdbcTemplate jdbcTemplate, final List<Rows> rows) {
		final var counts = new LinkedHashMap<String, Integer>();
		rows.forEach(row -> counts.put(row.toString(), row.count(jdbcTemplate)));
		return counts;
	}

	private record Rows(String table, String column, String value) {

		int count(final JdbcTemplate jdbcTemplate) {
			final var count = jdbcTemplate.queryForObject("select count(*) from " + table + " where " + column + " = ?", Integer.class, value);
			return count == null ? 0 : count;
		}

		@Override
		public String toString() {
			return table + "." + column + " = " + value;
		}
	}
}
