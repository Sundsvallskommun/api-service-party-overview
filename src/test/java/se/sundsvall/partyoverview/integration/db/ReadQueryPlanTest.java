package se.sundsvall.partyoverview.integration.db;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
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
import static se.sundsvall.partyoverview.integration.db.model.ObjectType.ASSET;

/**
 * Checks with EXPLAIN that the read API's queries, and the recalculation of a customer's protection level, use the
 * indexes of §4.3, for a customer with thousands of engagements and hundreds of notes. The statements are the ones the
 * repositories send, recorded by {@link RecordingStatementInspector}, and the data is committed and analyzed so that
 * the optimizer sees realistic statistics.
 */
@DataJpaTest(properties = "spring.jpa.properties.hibernate.session_factory.statement_inspector=se.sundsvall.partyoverview.integration.db.RecordingStatementInspector")
@AutoConfigureTestDatabase(replace = NONE)
@ActiveProfiles("junit")
@Transactional(propagation = NOT_SUPPORTED)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ReadQueryPlanTest {

	private static final String MUNICIPALITY_ID = "2262";
	private static final int ENGAGEMENTS = 2_000;
	private static final int OTHER_ENGAGEMENTS = 200;
	private static final int OTHER_OWN_CONTACTS = 3_000;
	private static final int HISTORY_PER_ENGAGEMENT = 3;
	private static final int NOTES = 600;
	private static final List<String> NAMESPACES = List.of("NS1", "NS2");

	private final String customerId = UUID.randomUUID().toString();
	private final String otherCustomerId = UUID.randomUUID().toString();
	private final List<String> engagementIds = new ArrayList<>();

	@Autowired
	private ContactRepository contactRepository;

	@Autowired
	private EngagementRepository engagementRepository;

	@Autowired
	private EngagementHistoryRepository engagementHistoryRepository;

	@Autowired
	private NoteRepository noteRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@BeforeAll
	void insertData() {
		insertCustomer(customerId);
		insertCustomer(otherCustomerId);
		engagementIds.addAll(insertEngagements(customerId, ENGAGEMENTS));
		insertEngagements(otherCustomerId, OTHER_ENGAGEMENTS);
		// The customer's own rows: one in each namespace and one global
		insertContact(customerId, null, "NS1", "CUSTOMER");
		insertContact(customerId, null, "NS2", "CUSTOMER");
		insertContact(customerId, null, null, "CONTACT_PERSON");
		// Every customer has its own rows, so the rows without engagement are many in all, as in production
		insertOwnContacts(otherCustomerId, OTHER_OWN_CONTACTS);
		insertHistory(engagementIds, HISTORY_PER_ENGAGEMENT);
		insertNotes(customerId);
		insertNotes(otherCustomerId);
		jdbcTemplate.execute("analyze table customer, engagement, engagement_history, contact, contact_channel, note");
	}

	@AfterAll
	void deleteData() {
		for (final var id : List.of(customerId, otherCustomerId)) {
			jdbcTemplate.update("delete from note where customer_id = ?", id);
			jdbcTemplate.update("delete from contact_channel where contact_id in (select id from contact where customer_id = ?)", id);
			jdbcTemplate.update("delete from contact where customer_id = ?", id);
			jdbcTemplate.update("delete from engagement where customer_id = ?", id);
			jdbcTemplate.update("delete from customer where id = ?", id);
		}
	}

	@BeforeEach
	void clearStatements() {
		RecordingStatementInspector.clear();
	}

	@ParameterizedTest
	@CsvSource({
		"sourceModified, idx_engagement_customer_id_source_modified",
		"sourceCreated, idx_engagement_customer_id_source_created"
	})
	void engagementListUsesTheIndexOnCustomerAndTheSortProperty(final String property, final String index) {
		read(() -> engagementRepository.findByCustomerId(customerId, PageRequest.of(1, 20, Sort.by(Order.desc(property), Order.desc("id")))));

		final var plan = explain(selectWithOrderBy("engagement"), customerId, 20, 20);

		assertThat(plan).singleElement().satisfies(row -> {
			assertThat(row).containsEntry("key", index);
			assertThat(row.get("Extra")).asString().doesNotContain("filesort");
		});
	}

	/**
	 * One engagement in ten is an asset. The index on the type is for a type that the customer has few of, and with half
	 * of each type, reading the customer's index in order costs nearly as little, so the optimizer can choose either.
	 */
	@ParameterizedTest
	@CsvSource({
		"sourceModified, idx_engagement_customer_id_object_type_source_modified",
		"sourceCreated, idx_engagement_customer_id_object_type_source_created"
	})
	void engagementListOfATypeUsesTheIndexOnCustomerTypeAndTheSortProperty(final String property, final String index) {
		read(() -> engagementRepository.findByCustomerIdAndObjectType(customerId, ASSET, PageRequest.of(0, 20, Sort.by(Order.asc(property), Order.asc("id")))));

		final var plan = explain(selectWithOrderBy("engagement"), customerId, "ASSET", 20);

		assertThat(plan).singleElement().satisfies(row -> {
			assertThat(row).containsEntry("key", index);
			assertThat(row.get("Extra")).asString().doesNotContain("filesort");
		});
	}

	@ParameterizedTest
	@CsvSource({
		"sourceModified, idx_engagement_customer_id_source_modified",
		"sourceCreated, idx_engagement_customer_id_source_created"
	})
	void engagementListWithNamespacesUsesTheIndexOnCustomerAndTheSortProperty(final String property, final String index) {
		read(() -> engagementRepository.findByCustomerIdAndNamespaceInOrCustomerIdAndNamespaceIsNull(customerId, NAMESPACES, customerId,
			PageRequest.of(1, 20, Sort.by(Order.desc(property), Order.desc("id")))));

		final var plan = explain(selectWithOrderBy("engagement"), customerId, "NS1", "NS2", customerId, 20, 20);

		assertThat(plan).singleElement().satisfies(row -> {
			assertThat(row).containsEntry("key", index);
			assertThat(row.get("Extra")).asString().doesNotContain("filesort");
		});
	}

	@Test
	void noteListUsesTheIndexOnCustomerAndCreated() {
		read(() -> noteRepository.findIdsByCustomerId(customerId, PageRequest.of(1, 20, Sort.by(Order.desc("created"), Order.desc("id")))));

		final var plan = explain(selectWithOrderBy("note"), customerId, 20, 20);

		assertThat(plan).singleElement().satisfies(row -> {
			assertThat(row).containsEntry("key", "idx_note_customer_id_created");
			assertThat(row.get("Extra")).asString().doesNotContain("filesort");
		});
	}

	/**
	 * A note in four is in a namespace that the filter leaves out, and the index is read in order until the page is full.
	 */
	@Test
	void noteListWithNamespacesUsesTheIndexOnCustomerAndCreated() {
		read(() -> noteRepository.findIdsByCustomerIdAndNamespaceInOrCustomerIdAndNamespaceIsNull(customerId, NAMESPACES, customerId,
			PageRequest.of(1, 20, Sort.by(Order.desc("created"), Order.desc("id")))));

		final var plan = explain(selectWithOrderBy("note"), customerId, "NS1", "NS2", customerId, 20, 20);

		assertThat(plan).singleElement().satisfies(row -> {
			assertThat(row).containsEntry("key", "idx_note_customer_id_created");
			assertThat(row.get("Extra")).asString().doesNotContain("filesort");
		});
	}

	@Test
	void protectionLevelsOfTheEngagementsAreReadFromTheIndexOnCustomerAndPartyProtection() {
		read(() -> engagementRepository.findDistinctPartyProtectionsByCustomerIdAndPartyProtectionNotNull(customerId));

		final var plan = explain(single(RecordingStatementInspector.selectsFrom("engagement")), customerId);

		assertThat(plan).singleElement().satisfies(row -> {
			assertThat(row).containsEntry("key", "idx_engagement_customer_id_party_protection");
			// "Using index" alone means that the index covers the read, while "Using index condition" reads the rows
			assertThat(row.get("Extra").toString().split("; ")).contains("Using index").doesNotContain("Using temporary");
		});
	}

	@Test
	void historyUsesTheIndexOnEngagementAndOccurred() {
		final var engagementId = engagementIds.getFirst();
		read(() -> engagementHistoryRepository.findByEngagementId(engagementId, PageRequest.of(1, 20, Sort.by(Order.desc("occurred"), Order.desc("id")))));

		final var plan = explain(selectWithOrderBy("engagement_history"), engagementId, 20, 20);

		assertThat(plan).singleElement().satisfies(row -> {
			assertThat(row).containsEntry("key", "idx_engagement_history_engagement_id_occurred");
			assertThat(row.get("Extra")).asString().doesNotContain("filesort");
		});
	}

	@Test
	void customersContactQueryReadsOnlyTheRowsWithoutEngagement() {
		read(() -> contactRepository.findByCustomerIdAndEngagementIsNull(customerId, Sort.by(Order.asc("name").nullsLast(), Order.asc("id"))));

		final var sql = single(RecordingStatementInspector.selectsFrom("contact"));
		final var contactRow = rowOfTable(explain(sql, customerId), "contact");
		final var analyzed = rowOfTable(analyze(sql, customerId), "contact");

		assertThat(contactRow).containsEntry("key", "idx_contact_customer_id_engagement_id_namespace");
		assertThat(Long.parseLong(String.valueOf(contactRow.get("rows")))).isLessThan(100);
		// The rows actually read are the customer's three own rows, none of the 4 000 rows of its engagements
		assertThat(Double.parseDouble(String.valueOf(analyzed.get("r_rows")))).isEqualTo(3);
	}

	@Test
	void customersContactQueryWithNamespacesReadsOnlyTheRowsWithoutEngagement() {
		read(() -> contactRepository.findByCustomerIdAndEngagementIsNullAndNamespaceInOrCustomerIdAndEngagementIsNullAndNamespaceIsNull(customerId, NAMESPACES, customerId,
			Sort.by(Order.asc("name").nullsLast(), Order.asc("id"))));

		final var sql = single(RecordingStatementInspector.selectsFrom("contact"));
		final var contactRow = rowOfTable(explain(sql, customerId, "NS1", "NS2", customerId), "contact");
		final var analyzed = rowOfTable(analyze(sql, customerId, "NS1", "NS2", customerId), "contact");

		assertThat(contactRow).containsEntry("key", "idx_contact_customer_id_engagement_id_namespace");
		assertThat(Long.parseLong(String.valueOf(contactRow.get("rows")))).isLessThan(100);
		assertThat(Double.parseDouble(String.valueOf(analyzed.get("r_rows")))).isEqualTo(3);
	}

	@Test
	void engagementsContactQueryUsesTheIndexOnEngagement() {
		final var page = engagementIds.subList(0, 20);
		read(() -> contactRepository.findByEngagementIdIn(page, Sort.by(Order.asc("name").nullsLast(), Order.asc("id"))));

		final var sql = single(RecordingStatementInspector.selectsFrom("contact"));
		final var contactRow = rowOfTable(explain(sql, page.toArray()), "contact");

		assertThat(contactRow).containsEntry("key", "idx_contact_engagement_id");
		assertThat(Long.parseLong(String.valueOf(contactRow.get("rows")))).isLessThan(200);
	}

	private void read(final Runnable read) {
		final var template = new TransactionTemplate(transactionManager);
		template.setReadOnly(true);
		template.executeWithoutResult(_ -> read.run());
	}

	private static String selectWithOrderBy(final String table) {
		return single(RecordingStatementInspector.selectsFrom(table).stream()
			.filter(sql -> sql.toLowerCase().contains("order by"))
			.toList());
	}

	private static String single(final List<String> statements) {
		assertThat(statements).hasSize(1);
		return statements.getFirst();
	}

	private List<Map<String, Object>> explain(final String sql, final Object... arguments) {
		assertThat(sql.chars().filter(c -> c == '?').count()).as("parameters of %s", sql).isEqualTo(arguments.length);
		return jdbcTemplate.queryForList("explain " + sql, arguments);
	}

	private List<Map<String, Object>> analyze(final String sql, final Object... arguments) {
		return jdbcTemplate.queryForList("analyze " + sql, arguments);
	}

	private static Map<String, Object> rowOfTable(final List<Map<String, Object>> plan, final String table) {
		// Hibernate's aliases start with the table's first letter, and contact_channel is the only other table
		return plan.stream()
			.filter(row -> String.valueOf(row.get("key")).startsWith("idx_" + table) || String.valueOf(row.get("possible_keys")).contains("idx_" + table))
			.findFirst()
			.orElseThrow(() -> new AssertionError("No row for " + table + " in " + plan));
	}

	private void insertCustomer(final String id) {
		jdbcTemplate.update("""
			insert into customer (id, municipality_id, party_id, party_type, protection_level, registry_party_unknown, created)
			values (?, ?, ?, 'PRIVATE', 'NONE', false, now(6))""", id, MUNICIPALITY_ID, UUID.randomUUID().toString());
	}

	private List<String> insertEngagements(final String customer, final int count) {
		final var ids = IntStream.range(0, count).mapToObj(_ -> UUID.randomUUID().toString()).toList();
		final var start = LocalDateTime.of(2026, 1, 1, 0, 0);
		jdbcTemplate.batchUpdate("""
			insert into engagement (id, customer_id, municipality_id, namespace, object_type, source, object_id, source_created, source_modified, party_protection,
				created)
			values (?, ?, ?, ?, ?, 'SUPPORT_MANAGEMENT', ?, ?, ?, ?, now(6))""",
			IntStream.range(0, count).mapToObj(i -> new Object[] {
				ids.get(i), customer, MUNICIPALITY_ID, i % 3 == 0 ? null : "NS" + (i % 3), i % 10 == 0 ? "ASSET" : "ERRAND", ids.get(i), Timestamp.valueOf(start.minusMinutes(i)),
				Timestamp.valueOf(start.plusMinutes(i)), i % 50 == 0 ? "SECRECY_MARKING" : null
			}).toList());
		final var contacts = new ArrayList<Object[]>();
		for (final var engagementId : ids) {
			contacts.add(new Object[] {
				UUID.randomUUID().toString(), customer, engagementId, "CUSTOMER"
			});
			contacts.add(new Object[] {
				UUID.randomUUID().toString(), customer, engagementId, "CONTACT_PERSON"
			});
		}
		jdbcTemplate.batchUpdate("""
			insert into contact (id, customer_id, engagement_id, source, contact_type, version, created)
			values (?, ?, ?, 'SUPPORT_MANAGEMENT', ?, 0, now(6))""", contacts);
		return ids;
	}

	/**
	 * The history goes when its engagement is deleted, by the foreign key's cascade.
	 */
	private void insertHistory(final List<String> engagements, final int perEngagement) {
		final var start = LocalDateTime.of(2026, 1, 1, 0, 0);
		jdbcTemplate.batchUpdate("""
			insert into engagement_history (id, engagement_id, type, occurred, created)
			values (?, ?, 'UPDATED', ?, now(6))""",
			engagements.stream()
				.flatMap(engagementId -> IntStream.range(0, perEngagement).mapToObj(i -> new Object[] {
					UUID.randomUUID().toString(), engagementId, Timestamp.valueOf(start.plusMinutes(i))
				}))
				.toList());
	}

	/**
	 * Inserts the customer's notes, one in four in each of NS1, NS2 and NS3 and one in four global.
	 */
	private void insertNotes(final String customer) {
		final var start = LocalDateTime.of(2026, 1, 1, 0, 0);
		jdbcTemplate.batchUpdate("""
			insert into note (id, customer_id, namespace, body, created, created_by, version)
			values (?, ?, ?, 'A note', ?, 'someone', 0)""",
			IntStream.range(0, NOTES).mapToObj(i -> new Object[] {
				UUID.randomUUID().toString(), customer, i % 4 == 0 ? null : "NS" + (i % 4), Timestamp.valueOf(start.plusMinutes(i))
			}).toList());
	}

	private void insertOwnContacts(final String customer, final int count) {
		jdbcTemplate.batchUpdate("""
			insert into contact (id, customer_id, source, contact_type, version, created)
			values (?, ?, 'SUPPORT_MANAGEMENT', 'CUSTOMER', 0, now(6))""",
			IntStream.range(0, count).mapToObj(_ -> new Object[] {
				UUID.randomUUID().toString(), customer
			}).toList());
	}

	private void insertContact(final String customer, final String engagementId, final String namespace, final String contactType) {
		final var id = UUID.randomUUID().toString();
		jdbcTemplate.update("""
			insert into contact (id, customer_id, engagement_id, namespace, source, contact_type, version, created)
			values (?, ?, ?, ?, 'SUPPORT_MANAGEMENT', ?, 0, now(6))""", id, customer, engagementId, namespace, contactType);
		jdbcTemplate.update("insert into contact_channel (contact_id, type, value) values (?, 'EMAIL', ?)", id, id + "@example.com");
	}
}
