package se.sundsvall.partyoverview.integration.db;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.PartyType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;

/**
 * Checks with EXPLAIN that the nightly check's queries use the indexes of §4.3. Most customers have an engagement, and
 * most persons were checked the night before, as in production. The statements are the ones the repositories send,
 * recorded by {@link RecordingStatementInspector}, and the data is committed and analyzed so that the optimizer sees
 * realistic statistics.
 */
@DataJpaTest(properties = "spring.jpa.properties.hibernate.session_factory.statement_inspector=se.sundsvall.partyoverview.integration.db.RecordingStatementInspector")
@AutoConfigureTestDatabase(replace = NONE)
@ActiveProfiles("junit")
@Transactional(propagation = NOT_SUPPORTED)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProtectionRefreshQueryPlanTest {

	private static final String MUNICIPALITY_ID = "2260";
	private static final int CUSTOMERS = 2000;
	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 17, 0, 0);
	private static final OffsetDateTime LIMIT = OffsetDateTime.of(2026, 12, 15, 18, 0, 0, 0, ZoneOffset.UTC);

	private final List<String> customerIds = IntStream.range(0, CUSTOMERS).mapToObj(_ -> UUID.randomUUID().toString()).sorted().toList();
	private final List<String> partyIds = IntStream.range(0, CUSTOMERS).mapToObj(_ -> UUID.randomUUID().toString()).toList();

	@Autowired
	private CustomerRepository customerRepository;

	@Autowired
	private ContactRepository contactRepository;

	@Autowired
	private RegistryPersonRepository registryPersonRepository;

	@Autowired
	private SourceObjectRepository sourceObjectRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@BeforeAll
	void insertData() {
		final var now = Timestamp.valueOf(NOW);
		final var customers = new ArrayList<Object[]>();
		final var engagements = new ArrayList<Object[]>();
		final var notes = new ArrayList<Object[]>();
		final var contacts = new ArrayList<Object[]>();
		final var sourceObjects = new ArrayList<Object[]>();
		final var persons = new ArrayList<Object[]>();
		for (var i = 0; i < CUSTOMERS; i++) {
			final var privateCustomer = i % 4 != 0;
			customers.add(new Object[] {
				customerIds.get(i), partyIds.get(i), privateCustomer ? "PRIVATE" : "ENTERPRISE", privateCustomer ? partyIds.get(i) : null, now
			});
			if (i % 10 != 0) {
				engagements.add(new Object[] {
					UUID.randomUUID().toString(), customerIds.get(i), "errand-" + i, now, now
				});
			}
			if (i % 7 == 0) {
				notes.add(new Object[] {
					UUID.randomUUID().toString(), customerIds.get(i), now
				});
			}
			if (i % 5 == 0) {
				contacts.add(new Object[] {
					UUID.randomUUID().toString(), customerIds.get(i), i % 3 == 0 ? "REST" : "CASE_DATA", partyIds.get((i + 1) % CUSTOMERS), now
				});
			}
			sourceObjects.add(new Object[] {
				UUID.randomUUID().toString(), "ERRAND", "errand-" + i, i % 20 == 0, now, now
			});
			if (i % 8 == 0) {
				sourceObjects.add(new Object[] {
					UUID.randomUUID().toString(), "CUSTOMER", partyIds.get(i), i % 16 == 0, now, now
				});
			}
			if (privateCustomer) {
				persons.add(new Object[] {
					UUID.randomUUID().toString(), partyIds.get(i), i % 50 == 0 ? null : Timestamp.valueOf(NOW.minusHours(i % 50 == 1 ? 40 : 3)), now
				});
			}
		}
		jdbcTemplate.batchUpdate("""
			insert into customer (id, municipality_id, party_id, party_type, protection_level, registry_party_id, registry_party_unknown, created)
			values (?, '2260', ?, ?, 'NONE', ?, false, ?)""", customers);
		jdbcTemplate.batchUpdate("""
			insert into engagement (id, customer_id, municipality_id, object_type, source, object_id, source_modified, created)
			values (?, ?, '2260', 'ERRAND', 'CASE_DATA', ?, ?, ?)""", engagements);
		jdbcTemplate.batchUpdate("insert into note (id, customer_id, body, created, created_by, version) values (?, ?, 'Anteckning', ?, 'joe01doe', 0)", notes);
		jdbcTemplate.batchUpdate("""
			insert into contact (id, customer_id, source, contact_type, registry_party_id, name, version, created)
			values (?, ?, ?, 'CONTACT_PERSON', ?, 'Anna', 0, ?)""", contacts);
		jdbcTemplate.batchUpdate("""
			insert into source_object (id, municipality_id, object_type, source, object_id, version, deleted, created, modified)
			values (?, '2260', ?, 'CASE_DATA', ?, 1, ?, ?, ?)""", sourceObjects);
		jdbcTemplate.batchUpdate("insert into registry_person (id, party_id, municipality_id, protection, checked, created) values (?, ?, '2260', 'NONE', ?, ?)", persons);
		jdbcTemplate.execute("analyze table customer, engagement, note, contact, source_object, registry_person");
	}

	@AfterAll
	void deleteData() {
		jdbcTemplate.update("delete from customer where municipality_id = ?", MUNICIPALITY_ID);
		jdbcTemplate.update("delete from source_object where municipality_id = ?", MUNICIPALITY_ID);
		jdbcTemplate.update("delete from registry_person where municipality_id = ?", MUNICIPALITY_ID);
	}

	@BeforeEach
	void clearStatements() {
		RecordingStatementInspector.clear();
	}

	/**
	 * The customers are read in id order, and each customer is looked up in the indexes that start with the customer and in
	 * the key of {@code source_object}, without a table being read whole.
	 */
	@Test
	void theCleanupsSelectionLooksUpEachCustomerInTheIndexesThatStartWithTheCustomer() {
		read(() -> customerRepository.findUnusedAfter("", "REST", ObjectType.CUSTOMER, Limit.of(100)));

		final var plan = explain(single(RecordingStatementInspector.selectsFrom("customer")), "REST", "CUSTOMER", "", 100);

		assertThat(plan).extracting(row -> row.get("key")).containsExactly("PRIMARY", "idx_engagement_customer_id_source_modified", "idx_note_customer_id_namespace_created",
			"idx_contact_customer_id_engagement_id_namespace", "uq_source_object_municipality_id_object_type_object_id_source");
		assertAntiJoins(plan);
	}

	@Test
	void theCompaniesAreReadInPrimaryKeyOrderWithARangeOnThePrimaryKey() {
		read(() -> customerRepository.findStatesByPartyTypeAndIdGreaterThanOrderByIdAsc(PartyType.ENTERPRISE, customerIds.get(CUSTOMERS / 2), Limit.of(100)));

		final var plan = explain(single(RecordingStatementInspector.selectsFrom("customer")), "ENTERPRISE", customerIds.get(CUSTOMERS / 2), 100);

		assertThat(plan).singleElement().satisfies(row -> {
			assertThat(row)
				.containsEntry("key", "PRIMARY")
				.containsEntry("type", "range");
			assertThat(row.get("Extra")).asString().doesNotContain("filesort");
		});
	}

	@Test
	void theTombstonesAreReadThroughTheIndexOnObjectTypeAndDeleted() {
		final var before = timestamp(LIMIT);
		read(() -> sourceObjectRepository.findTombstoneIdsAfter(ObjectType.CUSTOMER, LIMIT, "", Limit.of(100)));

		final var plan = explain(single(RecordingStatementInspector.selectsFrom("source_object")), "CUSTOMER", "", before, before, 100);

		assertThat(plan).singleElement().satisfies(row -> {
			assertThat(row).containsEntry("key", "idx_source_object_object_type_deleted");
			assertThat(row.get("Extra")).asString().doesNotContain("filesort");
		});
	}

	/**
	 * The persons that nothing points at, and those that are missing, are found through the indexes on
	 * {@code registry_party_id}, which also lock the customers and contact rows that point at persons.
	 */
	@Test
	void theChecksOfThePersonsRowsUseTheIndexesOnRegistryPartyId() {
		read(() -> registryPersonRepository.findUnreferencedAfter("", Limit.of(100)));
		final var unreferenced = explain(single(RecordingStatementInspector.selectsFrom("registry_person")), "", 100);
		assertThat(unreferenced).extracting(row -> row.get("key")).containsExactly("PRIMARY", "idx_customer_registry_party_id", "idx_contact_registry_party_id");
		assertAntiJoins(unreferenced);

		RecordingStatementInspector.clear();
		read(() -> customerRepository.findMissingPersonsAfter("", Limit.of(100)));
		final var missingForCustomers = explain(single(RecordingStatementInspector.selectsFrom("customer")), "", 100);
		assertThat(missingForCustomers).extracting(row -> row.get("key")).containsExactly("idx_customer_registry_party_id", "uq_registry_person_party_id");
		assertAntiJoins(missingForCustomers);

		RecordingStatementInspector.clear();
		read(() -> contactRepository.findMissingPersonsAfter("", Limit.of(100)));
		final var missingForContacts = explain(single(RecordingStatementInspector.selectsFrom("contact")), "", 100);
		assertThat(missingForContacts).extracting(row -> row.get("key")).containsExactly("idx_contact_registry_party_id", "uq_registry_person_party_id", "PRIMARY");
		assertThat(missingForContacts.getFirst().get("Extra")).asString().doesNotContain("filesort");
		assertThat(missingForContacts.get(1).get("Extra")).asString().contains("Not exists");

		RecordingStatementInspector.clear();
		write(() -> customerRepository.findForUpdateByRegistryPartyIdIn(partyIds.subList(1, 3)));
		assertThat(explainLock(single(RecordingStatementInspector.selectsFrom("customer")), partyIds.get(1), partyIds.get(2))).singleElement()
			.satisfies(row -> assertThat(row).containsEntry("key", "idx_customer_registry_party_id"));

		RecordingStatementInspector.clear();
		write(() -> contactRepository.findForUpdateByRegistryPartyIdIn(partyIds.subList(1, 3)));
		assertThat(explainLock(single(RecordingStatementInspector.selectsFrom("contact")), partyIds.get(1), partyIds.get(2))).singleElement()
			.satisfies(row -> assertThat(row).containsEntry("key", "idx_contact_registry_party_id"));

		RecordingStatementInspector.clear();
		write(() -> registryPersonRepository.deleteUnreferencedByIdIn(List.of("no-such-row")));
		final var delete = explain(single(RecordingStatementInspector.deletesFrom("registry_person")), "no-such-row");
		assertThat(delete).extracting(row -> row.get("key")).containsExactlyInAnyOrder("PRIMARY", "idx_customer_registry_party_id", "idx_contact_registry_party_id");
		assertThat(delete).extracting(row -> row.get("select_type")).containsExactly("PRIMARY", "DEPENDENT SUBQUERY", "DEPENDENT SUBQUERY");
	}

	@Test
	void thePersonsToCheckAreReadInPrimaryKeyOrder() {
		final var started = NOW.atOffset(ZoneOffset.UTC);
		read(() -> registryPersonRepository.findByIdGreaterThanAndCheckedIsNullOrIdGreaterThanAndCheckedLessThanOrderByIdAsc("", "", started, Limit.of(100)));

		final var plan = explain(single(RecordingStatementInspector.selectsFrom("registry_person")), "", "", timestamp(started), 100);

		assertThat(plan).singleElement().satisfies(row -> {
			assertThat(row).containsEntry("key", "PRIMARY");
			assertThat(row.get("Extra")).asString().doesNotContain("filesort");
		});
	}

	@Test
	void theIndicatorsCountIsARangeOnTheIndexOnCheckedAndCreated() {
		final var limit = timestamp(LIMIT);
		read(() -> registryPersonRepository.countByCheckedBeforeOrCheckedIsNullAndCreatedBefore(LIMIT, LIMIT));

		final var plan = explain(single(RecordingStatementInspector.selectsFrom("registry_person")), limit, limit);

		assertThat(plan).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("key", "idx_registry_person_checked_created")
			.containsEntry("type", "range"));
	}

	private void read(final Runnable read) {
		final var template = new TransactionTemplate(transactionManager);
		template.setReadOnly(true);
		template.executeWithoutResult(_ -> read.run());
	}

	private void write(final Runnable write) {
		new TransactionTemplate(transactionManager).executeWithoutResult(_ -> write.run());
	}

	/**
	 * Asserts that the first table is read without a sort and that each of the other tables is looked up per row, and stops
	 * at the first match.
	 */
	private static void assertAntiJoins(final List<Map<String, Object>> plan) {
		assertThat(plan).as("%s", plan).allSatisfy(row -> assertThat(row).containsEntry("select_type", "SIMPLE"));
		assertThat(plan.getFirst().get("Extra")).asString().doesNotContain("filesort");
		assertThat(plan.subList(1, plan.size())).as("%s", plan).allSatisfy(row -> {
			assertThat(row.get("type")).isIn("ref", "eq_ref");
			assertThat(row.get("Extra")).asString().contains("Not exists");
		});
	}

	private static String single(final List<String> statements) {
		assertThat(statements).hasSize(1);
		return statements.getFirst();
	}

	/**
	 * Explains a statement that locks the rows it reads, as the same statement without the lock.
	 */
	private List<Map<String, Object>> explainLock(final String sql, final Object... arguments) {
		final var lock = sql.toLowerCase(Locale.ROOT).lastIndexOf(" for update");
		assertThat(lock).as("the lock in %s", sql).isPositive();
		return explain(sql.substring(0, lock), arguments);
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
