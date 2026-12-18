package se.sundsvall.partyoverview.service.message;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import se.sundsvall.dept44.requestid.RequestId;
import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.DeadlockRetry;
import se.sundsvall.partyoverview.integration.db.EnterpriseProfileRepository;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.SourceObjectRepository;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.AddressType;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.service.CustomerDeletion;
import se.sundsvall.partyoverview.service.PartyLookup;
import se.sundsvall.partyoverview.service.protection.ProtectionProperties;
import se.sundsvall.partyoverview.service.protection.ProtectionRefreshService;
import se.sundsvall.partyoverview.service.protection.ProtectionRefreshWriter;

import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static se.sundsvall.partyoverview.service.message.MessageTestData.MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOURCE;

/**
 * Runs the nightly check of protected identity against the database, in batches of two, with Citizen and LegalEntity
 * answering from maps that each test fills (§5.4). The service is built for each test with a clock that the test can
 * set, in the context that the other message flow tests share. The change queue is configured, so that no company's
 * profile is fetched again because it happens to be its night, unless a test builds the service without the queue.
 */
abstract class AbstractProtectionRefreshFlowTest extends AbstractMessageFlowTest {

	static final ZoneId STOCKHOLM = ZoneId.of("Europe/Stockholm");
	static final String JOB_NAME = "protection-refresh";
	private static final String REGISTRY_CHANGES_QUEUE = "registry-changes";

	final TestClock clock = new TestClock(new AtomicReference<>(), STOCKHOLM);

	@Autowired
	CustomerRepository customerRepository;

	@Autowired
	ContactRepository contactRepository;

	@Autowired
	RegistryPersonRepository registryPersonRepository;

	@Autowired
	SourceObjectRepository sourceObjectRepository;

	@Autowired
	EnterpriseProfileRepository enterpriseProfileRepository;

	@Autowired
	CustomerDeletion customerDeletion;

	@Autowired
	ProtectionRefreshWriter protectionRefreshWriter;

	@Autowired
	PartyLookup partyLookup;

	@Autowired
	DeadlockRetry deadlockRetry;

	@Autowired
	ProtectionProperties properties;

	ProtectionRefreshService protectionRefreshService;

	/** Citizen's records with name and addresses, which go before {@link #citizenLevels} */
	final Map<String, Citizen> citizens = new HashMap<>();
	/** The persons that Citizen fails for, with the failure that each call that asks for one of them gets */
	final Map<String, RuntimeException> citizenFailures = new HashMap<>();
	/** The calls to Citizen for persons' records: the municipality and the partyIds of each call */
	final List<CitizenCall> citizenCalls = Collections.synchronizedList(new ArrayList<>());

	@BeforeEach
	void setupRefresh() {
		// Flyway creates the table in production, and the junit profile's schema from the entities does not have it
		jdbcTemplate.execute("""
			create table if not exists shedlock (
			    name       varchar(64)  not null,
			    lock_until timestamp(3) not null,
			    locked_at  timestamp(3) not null default current_timestamp(3),
			    locked_by  varchar(255) not null,
			    primary key (name)
			) engine = InnoDB""");
		releaseTheJobsLock();
		protectionRefreshService = service(REGISTRY_CHANGES_QUEUE);
		lenient().when(citizenIntegration.getCitizens(anyString(), anyCollection())).thenAnswer(invocation -> {
			transactionActiveOnCalls.add(TransactionSynchronizationManager.isActualTransactionActive());
			final String municipalityId = invocation.getArgument(0);
			final Collection<String> partyIds = invocation.getArgument(1);
			citizenCalls.add(new CitizenCall(municipalityId, Set.copyOf(partyIds)));
			for (final var partyId : partyIds) {
				if (citizenFailures.containsKey(partyId)) {
					throw citizenFailures.get(partyId);
				}
			}
			final var answer = new LinkedHashMap<String, Citizen>();
			partyIds.forEach(partyId -> {
				if (citizens.containsKey(partyId)) {
					answer.put(partyId, citizens.get(partyId));
				} else if (citizenLevels.containsKey(partyId)) {
					answer.put(partyId, new Citizen(partyId, citizenLevels.get(partyId), null, null, null, List.of()));
				}
			});
			return answer;
		});
	}

	@AfterEach
	void tearDownRefresh() {
		releaseTheJobsLock();
	}

	/**
	 * Releases the job's lock, if a test left it held. The lock's row is kept, since ShedLock only updates a row that it
	 * has once created.
	 */
	private void releaseTheJobsLock() {
		jdbcTemplate.update("update shedlock set lock_until = utc_timestamp(3) where name = ?", JOB_NAME);
	}

	/**
	 * Runs the nightly check with the request-id {@link #REQUEST_ID}.
	 */
	void run() {
		run(protectionRefreshService);
	}

	/**
	 * @param  registryChangesQueue the change queue, or the empty string when it is not configured
	 * @return                      the nightly check in batches of two, with the test's clock
	 */
	ProtectionRefreshService service(final String registryChangesQueue) {
		final var batchesOfTwo = new ProtectionProperties(2, properties.legalEntityNotFoundBackoff(), properties.profileRefreshInterval(), properties.unhealthyAfter());
		return new ProtectionRefreshService(customerRepository, contactRepository, registryPersonRepository, sourceObjectRepository, enterpriseProfileRepository,
			customerDeletion, protectionRefreshWriter, partyLookup, deadlockRetry, batchesOfTwo, clock, registryChangesQueue);
	}

	void run(final ProtectionRefreshService service) {
		RequestId.init(REQUEST_ID);
		try {
			service.refresh();
		} finally {
			RequestId.reset();
		}
	}

	void setClock(final Instant instant) {
		clock.fix(instant);
	}

	/**
	 * @return the partyIds that Citizen was asked for persons' records
	 */
	Set<String> citizenAskedFor() {
		final var partyIds = new HashSet<String>();
		citizenCalls.forEach(call -> partyIds.addAll(call.partyIds()));
		return partyIds;
	}

	String insertCompany(final String partyId, final String registryPartyId, final boolean registryPartyUnknown) {
		final var id = UUID.randomUUID().toString();
		jdbcTemplate.update("""
			insert into customer (id, municipality_id, party_id, party_type, protection_level, registry_party_id, registry_party_unknown, created)
			values (?, ?, ?, 'ENTERPRISE', ?, ?, ?, now(6))
			""", id, MUNICIPALITY_ID, partyId, registryPartyUnknown ? "UNKNOWN" : "NONE", registryPartyId, registryPartyUnknown);
		return id;
	}

	void insertEngagement(final String customerId, final String objectId) {
		jdbcTemplate.update("""
			insert into engagement (id, customer_id, municipality_id, object_type, source, object_id, source_modified, created)
			values (uuid(), ?, ?, 'ERRAND', ?, ?, now(6), now(6))
			""", customerId, MUNICIPALITY_ID, SOURCE, objectId);
	}

	void insertNote(final String customerId) {
		jdbcTemplate.update("""
			insert into note (id, customer_id, body, created, created_by, version)
			values (uuid(), ?, 'Ringde om fakturan', now(6), 'joe01doe', 0)
			""", customerId);
	}

	String insertSourceObject(final String objectType, final String objectId, final boolean deleted, final Instant created, final Instant modified) {
		final var id = UUID.randomUUID().toString();
		jdbcTemplate.update("""
			insert into source_object (id, municipality_id, object_type, source, object_id, version, deleted, created, modified)
			values (?, ?, ?, ?, ?, 1, ?, ?, ?)
			""", id, MUNICIPALITY_ID, objectType, SOURCE, objectId, deleted, utc(created), modified == null ? null : utc(modified));
		return id;
	}

	void insertAddress(final String customerId, final AddressType type, final String street) {
		// The postal code and the city are those of {@link #address}
		jdbcTemplate.update("""
			insert into customer_address (id, customer_id, address_type, street, postal_code, city, created)
			values (uuid(), ?, ?, ?, '85230', 'Sundsvall', now(6))
			""", customerId, type.name(), street);
	}

	/**
	 * Gives the customer a name, as a message does.
	 */
	void setNameFromASource(final String customerId, final String name) {
		jdbcTemplate.update("update customer set name = ?, name_address_source_modified = now(6) where id = ?", name, customerId);
	}

	void setLegalEntityNotFoundChecked(final String customerId, final Instant checked) {
		jdbcTemplate.update("update customer set legal_entity_not_found_checked = ? where id = ?", utc(checked), customerId);
	}

	void setChecked(final String partyId, final Instant checked) {
		jdbcTemplate.update("update registry_person set checked = ? where party_id = ?", checked == null ? null : utc(checked), partyId);
	}

	void setCreated(final String partyId, final Instant created) {
		jdbcTemplate.update("update registry_person set created = ? where party_id = ?", utc(created), partyId);
	}

	void insertRegistryPerson(final String partyId, final String municipalityId, final ProtectionLevel level) {
		jdbcTemplate.update("insert into registry_person (id, party_id, municipality_id, protection, created) values (uuid(), ?, ?, ?, now(6))", partyId,
			municipalityId, level.name());
	}

	/**
	 * Inserts a person's row with a given id, which decides the batch that the row is read in.
	 */
	void insertRegistryPersonWithId(final String id, final String partyId, final ProtectionLevel level) {
		jdbcTemplate.update("insert into registry_person (id, party_id, municipality_id, protection, created) values (?, ?, ?, ?, now(6))", id, partyId, MUNICIPALITY_ID,
			level.name());
	}

	/**
	 * @return the time in a column that is stored in UTC, as an instant
	 */
	static Instant instant(final Object column) {
		return switch (column) {
			case null -> null;
			case final LocalDateTime local -> local.toInstant(ZoneOffset.UTC);
			case final Timestamp timestamp -> timestamp.toLocalDateTime().toInstant(ZoneOffset.UTC);
			default -> throw new IllegalArgumentException("Not a time: " + column.getClass());
		};
	}

	static AddressEmbeddable address(final AddressType type, final String street) {
		return AddressEmbeddable.create().withAddressType(type).withStreet(street).withPostalCode("85230").withCity("Sundsvall");
	}

	static Timestamp utc(final Instant instant) {
		return Timestamp.valueOf(OffsetDateTime.ofInstant(instant, ZoneOffset.UTC).toLocalDateTime());
	}

	/**
	 * A call to Citizen for persons' records.
	 */
	record CitizenCall(String municipalityId, Set<String> partyIds) {
	}

	/**
	 * A clock that follows the system clock until a test fixes it. The clocks that {@link #withZone} gives share the fixed
	 * point in time.
	 */
	static final class TestClock extends Clock {

		private final AtomicReference<Instant> fixed;
		private final ZoneId zone;

		TestClock(final AtomicReference<Instant> fixed, final ZoneId zone) {
			this.fixed = fixed;
			this.zone = zone;
		}

		/**
		 * @param instant the point in time that the clock stays at
		 */
		void fix(final Instant instant) {
			fixed.set(instant);
		}

		@Override
		public ZoneId getZone() {
			return zone;
		}

		@Override
		public Clock withZone(final ZoneId otherZone) {
			return new TestClock(fixed, otherZone);
		}

		@Override
		public Instant instant() {
			return Optional.ofNullable(fixed.get()).orElseGet(Instant::now);
		}
	}
}
