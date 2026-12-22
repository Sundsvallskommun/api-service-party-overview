package se.sundsvall.partyoverview.service.message;

import generated.se.sundsvall.partyoverview.ObjectMessage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.dept44.requestid.RequestId;
import se.sundsvall.partyoverview.Application;
import se.sundsvall.partyoverview.integration.citizen.CitizenIntegration;
import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.integration.legalentity.LegalEntityIntegration;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity;
import se.sundsvall.partyoverview.integration.legalentity.model.Officer;

import static java.time.temporal.ChronoUnit.MICROS;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static se.sundsvall.partyoverview.service.message.MessageTestData.MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.TEST_PARTY_ID_PREFIX;

/**
 * Runs messages through {@link MessageService} against the database, with Citizen and LegalEntity answering from maps
 * that each test fills.
 */
@SpringBootTest(classes = Application.class)
@ActiveProfiles("junit")
public abstract class AbstractMessageFlowTest {

	protected static final String REQUEST_ID = "the-request-id";
	/** The process list's text of a statement that waits for a customer's lock, as a LIKE pattern */
	protected static final String WAITS_FOR_A_CUSTOMER = "%from customer %for update%";
	protected static final String LOCK_CUSTOMER = "select id from customer where id = ? for update";

	@MockitoBean
	protected CitizenIntegration citizenIntegration;

	@MockitoBean
	protected LegalEntityIntegration legalEntityIntegration;

	@Autowired
	protected MessageService messageService;

	@Autowired
	protected JdbcTemplate jdbcTemplate;

	@Autowired
	protected PlatformTransactionManager transactionManager;

	/** Citizen's level per person. A person that is missing has no record. */
	protected final Map<String, ProtectionLevel> citizenLevels = new HashMap<>();
	/** The partyIds that Citizen maps personal identity numbers to */
	protected final Map<String, String> personPartyIds = new HashMap<>();
	/** The partyIds that LegalEntity maps organization numbers to */
	protected final Map<String, String> enterprisePartyIds = new HashMap<>();
	/** The companies that LegalEntity knows */
	protected final Map<String, LegalEntity> legalEntities = new HashMap<>();
	/** The officers per organization number */
	protected final Map<String, List<Officer>> officers = new HashMap<>();
	/** Whether a transaction was active, for each call that the stubs of Citizen and LegalEntity answer */
	protected final List<Boolean> transactionActiveOnCalls = Collections.synchronizedList(new ArrayList<>());

	@BeforeEach
	protected void setupFlow() {
		emptyTables();
		for (final var source : List.of(SOURCE, OTHER_SOURCE)) {
			addRole(source, null, "APPLICANT", "CUSTOMER");
			addRole(source, null, "CONTACT", "CONTACT_PERSON");
			addRole(source, null, "OBSERVER", "IGNORED");
		}
		lenient().when(citizenIntegration.getCitizens(anyString(), anyCollection())).thenAnswer(recorded(invocation -> {
			final Collection<String> partyIds = invocation.getArgument(1);
			final var answer = new LinkedHashMap<String, Citizen>();
			partyIds.stream()
				.filter(citizenLevels::containsKey)
				.forEach(partyId -> answer.put(partyId, new Citizen(partyId, citizenLevels.get(partyId), null, null, null, List.of())));
			return answer;
		}));
		lenient().when(citizenIntegration.getPartyIds(anyString(), anyCollection())).thenAnswer(recorded(invocation -> {
			final Collection<String> numbers = invocation.getArgument(1);
			final var answer = new LinkedHashMap<String, String>();
			numbers.stream().filter(personPartyIds::containsKey).forEach(number -> answer.put(number, personPartyIds.get(number)));
			return answer;
		}));
		lenient().when(legalEntityIntegration.getPartyId(anyString(), anyString()))
			.thenAnswer(recorded(invocation -> Optional.ofNullable(enterprisePartyIds.get(invocation.<String>getArgument(1)))));
		lenient().when(legalEntityIntegration.getLegalEntity(anyString(), anyString()))
			.thenAnswer(recorded(invocation -> Optional.ofNullable(legalEntities.get(invocation.<String>getArgument(1)))));
		lenient().when(legalEntityIntegration.getOfficers(anyString(), anyString()))
			.thenAnswer(recorded(invocation -> officers.getOrDefault(invocation.<String>getArgument(1), List.of())));
	}

	/**
	 * A stub of a call to Citizen or LegalEntity, which notes in {@link #transactionActiveOnCalls} whether a transaction is
	 * active, and returns once the system clock has passed the microsecond that the call started in. The flows read the
	 * system clock before each call and keep an answer only when its reading is later than the stored one's. A real call
	 * takes longer than a step of the clock, which is up to 15.6 ms on Windows, so a stub that returned at once could
	 * give two calls the same reading.
	 *
	 * @param  answer the stub's answer
	 * @return        the answer, recorded and timed as a call
	 */
	protected Answer<Object> recorded(final Answer<Object> answer) {
		return invocation -> {
			transactionActiveOnCalls.add(TransactionSynchronizationManager.isActualTransactionActive());
			final var started = Instant.now().truncatedTo(MICROS);
			try {
				return answer.answer(invocation);
			} finally {
				while (!Instant.now().truncatedTo(MICROS).isAfter(started)) {
					Thread.onSpinWait();
				}
			}
		};
	}

	@AfterEach
	protected void tearDownFlow() {
		emptyTables();
	}

	/**
	 * Empties the tables that the flow writes in the tests' municipality, and removes the tests' customers and log rows
	 * in other municipalities.
	 */
	private void emptyTables() {
		jdbcTemplate.update("delete from search_index_queue");
		jdbcTemplate.update("delete from customer where municipality_id = ? or party_id like ?", MUNICIPALITY_ID, TEST_PARTY_ID_PREFIX + "%");
		jdbcTemplate.update("delete from source_object where municipality_id = ?", MUNICIPALITY_ID);
		jdbcTemplate.update("delete from technical_log where municipality_id = ? or party_id like ?", MUNICIPALITY_ID, TEST_PARTY_ID_PREFIX + "%");
		jdbcTemplate.update("delete from party_role where municipality_id = ?", MUNICIPALITY_ID);
		jdbcTemplate.update("delete from registry_person");
	}

	protected void addRole(final String source, final String namespace, final String role, final String classification) {
		jdbcTemplate.update("insert into party_role (id, municipality_id, source, namespace, role, classification, created) values (uuid(), ?, ?, ?, ?, ?, now())",
			MUNICIPALITY_ID, source, namespace, role, classification);
	}

	/**
	 * @return the message's id
	 */
	protected String handle(final ObjectMessage message) {
		return handle(SOURCE, message);
	}

	/**
	 * Handles the message with the request-id {@link #REQUEST_ID}.
	 *
	 * @return the message's id
	 */
	protected String handle(final String source, final ObjectMessage message) {
		final var messageId = UUID.randomUUID().toString();
		RequestId.init(REQUEST_ID);
		try {
			messageService.handle(source, messageId, message);
		} finally {
			RequestId.reset();
		}
		return messageId;
	}

	protected Map<String, Object> customer(final String partyId) {
		return customer(MUNICIPALITY_ID, partyId);
	}

	protected Map<String, Object> customer(final String municipalityId, final String partyId) {
		final var rows = jdbcTemplate.queryForList("select * from customer where municipality_id = ? and party_id = ?", municipalityId, partyId);
		return rows.isEmpty() ? null : rows.getFirst();
	}

	protected String customerId(final String partyId) {
		return (String) customer(partyId).get("id");
	}

	protected List<String> outcomes(final String partyId) {
		return jdbcTemplate.queryForList("select outcome from technical_log where municipality_id = ? and party_id = ?", String.class, MUNICIPALITY_ID, partyId);
	}

	protected List<String> outcomes(final String partyId, final String messageId) {
		return jdbcTemplate.queryForList("select outcome from technical_log where municipality_id = ? and party_id = ? and message_id = ?", String.class,
			MUNICIPALITY_ID, partyId, messageId);
	}

	protected List<Map<String, Object>> logRows(final String municipalityId, final String partyId) {
		return jdbcTemplate.queryForList("select * from technical_log where municipality_id = ? and party_id = ?", municipalityId, partyId);
	}

	protected Map<String, Object> engagement(final String partyId, final String source, final String objectId) {
		final var rows = jdbcTemplate.queryForList("""
			select e.* from engagement e join customer c on c.id = e.customer_id
			where c.municipality_id = ? and c.party_id = ? and e.source = ? and e.object_id = ?
			""", MUNICIPALITY_ID, partyId, source, objectId);
		return rows.isEmpty() ? null : rows.getFirst();
	}

	protected List<String> roles(final String partyId, final String source, final String objectId) {
		return jdbcTemplate.queryForList("select r.role from engagement_role r where r.engagement_id = ? order by r.role", String.class,
			engagement(partyId, source, objectId).get("id"));
	}

	protected List<String> history(final String partyId, final String source, final String objectId) {
		return jdbcTemplate.queryForList("select h.description from engagement_history h where h.engagement_id = ? order by h.occurred", String.class,
			engagement(partyId, source, objectId).get("id"));
	}

	/**
	 * Inserts a contact person named Anna on the customer, whose protection is read from {@code registry_person} by the
	 * partyId.
	 */
	protected void insertContact(final String customerId, final String source, final String partyId) {
		insertContact(customerId, source, partyId, partyId);
	}

	protected void insertContact(final String customerId, final String source, final String partyId, final String registryPartyId) {
		jdbcTemplate.update("""
			insert into contact (id, customer_id, source, contact_type, party_id, registry_party_id, name, version, created)
			values (uuid(), ?, ?, 'CONTACT_PERSON', ?, ?, 'Anna', 0, now(6))
			""", customerId, source, partyId, registryPartyId);
	}

	/**
	 * @return the customer's contact rows, the customer's own first, then by the contact person's partyId and name
	 */
	protected List<Map<String, Object>> contacts(final String customerPartyId) {
		return jdbcTemplate.queryForList("""
			select c.* from contact c join customer cu on cu.id = c.customer_id
			where cu.municipality_id = ? and cu.party_id = ?
			order by c.contact_type desc, c.source, c.party_id, c.name
			""", MUNICIPALITY_ID, customerPartyId);
	}

	protected List<String> channels(final Object contactId) {
		return jdbcTemplate.queryForList("select concat(type, ':', value) from contact_channel where contact_id = ? order by type, value", String.class, contactId);
	}

	protected List<String> customerAddresses(final String partyId) {
		return jdbcTemplate.queryForList("""
			select concat(a.address_type, ':', coalesce(a.street, '')) from customer_address a join customer c on c.id = a.customer_id
			where c.municipality_id = ? and c.party_id = ? order by a.address_type, a.street
			""", String.class, MUNICIPALITY_ID, partyId);
	}

	protected Map<String, Object> registryPerson(final String partyId) {
		final var rows = jdbcTemplate.queryForList("select * from registry_person where party_id = ?", partyId);
		return rows.isEmpty() ? null : rows.getFirst();
	}

	protected Map<String, Object> profile(final String partyId) {
		final var rows = jdbcTemplate.queryForList("select p.* from enterprise_profile p join customer c on c.id = p.customer_id where c.municipality_id = ? and c.party_id = ?",
			MUNICIPALITY_ID, partyId);
		return rows.isEmpty() ? null : rows.getFirst();
	}

	/**
	 * @return the officers' rows by name, with an empty string for a missing value
	 */
	protected List<Map<String, Object>> officerRows(final String partyId) {
		return jdbcTemplate.queryForList("""
			select c.name, c.role, coalesce(c.party_id, '') party_id, coalesce(c.registry_party_id, '') registry_party_id,
			coalesce(c.fallback_protection, '') fallback_protection
			from contact c join customer cu on cu.id = c.customer_id
			where cu.municipality_id = ? and cu.party_id = ? and c.source = 'LEGAL_ENTITY' and c.engagement_id is null and c.contact_type = 'CONTACT_PERSON'
			order by c.name
			""", MUNICIPALITY_ID, partyId);
	}

	protected Map<String, Object> sourceObject(final String source, final String objectId) {
		final var rows = jdbcTemplate.queryForList("select * from source_object where municipality_id = ? and source = ? and object_id = ?", MUNICIPALITY_ID, source,
			objectId);
		return rows.isEmpty() ? null : rows.getFirst();
	}

	protected Map<String, Boolean> marks() {
		final var marks = new LinkedHashMap<String, Boolean>();
		jdbcTemplate.queryForList("select customer_id, prioritized from search_index_queue order by customer_id")
			.forEach(row -> marks.put((String) row.get("customer_id"), (Boolean) row.get("prioritized")));
		return marks;
	}

	protected List<Map<String, Object>> partyRoles(final String role) {
		return new ArrayList<>(jdbcTemplate.queryForList("select * from party_role where municipality_id = ? and lower(role) = lower(?)", MUNICIPALITY_ID, role));
	}

	protected String insertCustomer(final String municipalityId, final String partyId, final String partyType, final ProtectionLevel level, final String registryPartyId) {
		final var id = UUID.randomUUID().toString();
		jdbcTemplate.update("""
			insert into customer (id, municipality_id, party_id, party_type, protection_level, registry_party_id, registry_party_unknown, created)
			values (?, ?, ?, ?, ?, ?, false, now(6))
			""", id, municipalityId, partyId, partyType, level.name(), registryPartyId);
		return id;
	}

	protected void insertRegistryPerson(final String partyId, final ProtectionLevel level) {
		jdbcTemplate.update("insert into registry_person (id, party_id, municipality_id, protection, created) values (uuid(), ?, ?, ?, now(6))", partyId,
			MUNICIPALITY_ID, level.name());
	}

	/**
	 * Looks for the numbers in every text column of every table.
	 */
	protected void assertNoNumberIsStored(final String... numbers) {
		final var columns = jdbcTemplate.queryForList("""
			select table_name, column_name from information_schema.columns
			where table_schema = database() and data_type in ('char', 'varchar', 'text', 'mediumtext', 'longtext')
			""");
		assertThat(columns).isNotEmpty();
		for (final var column : columns) {
			for (final var number : numbers) {
				final var sql = "select count(*) from `%s` where `%s` like ?".formatted(column.get("table_name"), column.get("column_name"));
				assertThat(jdbcTemplate.queryForObject(sql, Integer.class, "%" + number + "%"))
					.as("%s.%s contains a number", column.get("table_name"), column.get("column_name"))
					.isZero();
			}
		}
	}

	/**
	 * Locks a row in a transaction of its own, and keeps the lock until it is released.
	 *
	 * @param  lockSql      the statement that locks the row by its id
	 * @param  beforeCommit run in the transaction when the lock is released
	 * @return              the transaction, which completes when it is committed
	 */
	protected CompletableFuture<Void> holdLock(final String lockSql, final String id, final CountDownLatch release, final Runnable beforeCommit) throws InterruptedException {
		final var locked = new CountDownLatch(1);
		final var holder = CompletableFuture.runAsync(() -> new TransactionTemplate(transactionManager).executeWithoutResult(_ -> {
			jdbcTemplate.queryForList(lockSql, id);
			locked.countDown();
			try {
				assertThat(release.await(30, SECONDS)).isTrue();
			} catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException(e);
			}
			beforeCommit.run();
		}));
		assertThat(locked.await(30, SECONDS)).isTrue();
		return holder;
	}

	protected void awaitWaiting(final String statement, final int count) {
		await().atMost(30, SECONDS).pollInterval(20, MILLISECONDS).until(() -> jdbcTemplate.queryForObject(
			"select count(*) from information_schema.processlist where id <> connection_id() and info like ?", Integer.class, statement) >= count);
	}
}
