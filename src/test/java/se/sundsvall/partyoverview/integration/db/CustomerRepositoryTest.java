package se.sundsvall.partyoverview.integration.db;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;

import static java.time.ZoneOffset.ofHours;
import static java.time.temporal.ChronoUnit.MILLIS;
import static java.util.UUID.randomUUID;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED;
import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;
import static se.sundsvall.partyoverview.integration.db.LockProbe.awaitStatement;
import static se.sundsvall.partyoverview.integration.db.LockProbe.isLocked;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;

@DataJpaTest
@AutoConfigureTestDatabase(replace = NONE)
@ActiveProfiles("junit")
class CustomerRepositoryTest {

	private static final String MUNICIPALITY_ID = "2281";

	@Autowired
	private CustomerRepository customerRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private EntityManager entityManager;

	@Test
	void insertIfAbsentCreatesCustomer() {
		final var customer = customer(randomUUID().toString())
			.withLegalEntityNotFoundChecked(OffsetDateTime.now())
			.withModified(OffsetDateTime.now());

		customerRepository.insertIfAbsent(customer);
		entityManager.clear();

		final var stored = customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, customer.getPartyId()).orElseThrow();
		assertThat(stored)
			.usingRecursiveComparison()
			.withComparatorForType(OffsetDateTime.timeLineOrder(), OffsetDateTime.class)
			.ignoringFields("legalEntityNotFoundChecked", "modified")
			.isEqualTo(customer);
		assertThat(stored.getLegalEntityNotFoundChecked()).isNull();
		assertThat(stored.getModified()).isNull();
	}

	@Test
	void insertIfAbsentCreatesEnterpriseWhoseRegistryPartyIsUnknown() {
		final var customer = customer(randomUUID().toString())
			.withPartyType(ENTERPRISE)
			.withProtectionLevel(UNKNOWN)
			.withRegistryPartyId(null)
			.withRegistryPartyUnknown(true);

		customerRepository.insertIfAbsent(customer);
		entityManager.clear();

		final var stored = customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, customer.getPartyId()).orElseThrow();
		assertThat(stored.isRegistryPartyUnknown()).isTrue();
		assertThat(stored.getRegistryPartyId()).isNull();
		assertThat(stored.getProtectionLevel()).isEqualTo(UNKNOWN);
	}

	@Test
	void insertIfAbsentLeavesExistingCustomerUnchanged() {
		final var partyId = randomUUID().toString();
		final var existing = customer(partyId);
		final var duplicate = customer(partyId)
			.withName("Another name")
			.withProtectionLevel(ProtectionLevel.NONE)
			.withRegistryPartyUnknown(true)
			.withCreated(existing.getCreated().plusDays(1));

		customerRepository.insertIfAbsent(existing);
		customerRepository.insertIfAbsent(duplicate);
		entityManager.clear();

		final var stored = customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, partyId).orElseThrow();
		assertThat(stored)
			.usingRecursiveComparison()
			.withComparatorForType(OffsetDateTime.timeLineOrder(), OffsetDateTime.class)
			.isEqualTo(existing);
		assertThat(countCustomers(partyId)).isOne();
	}

	@Test
	void timestampsAreStoredInUtc() {
		final var twoThirtyInSummerTime = OffsetDateTime.of(2026, 10, 25, 2, 30, 0, 0, ofHours(2));
		final var twoThirtyInWinterTime = OffsetDateTime.of(2026, 10, 25, 2, 30, 0, 0, ofHours(1));
		final var byEntity = customer(randomUUID().toString()).withId(null).withNameAddressSourceModified(twoThirtyInSummerTime);
		final var byNativeStatement = customer(randomUUID().toString()).withNameAddressSourceModified(twoThirtyInWinterTime);

		customerRepository.saveAndFlush(byEntity);
		customerRepository.insertIfAbsent(byNativeStatement);

		assertThat(storedNameAddressSourceModified(byEntity.getId())).isEqualTo(LocalDateTime.of(2026, 10, 25, 0, 30));
		assertThat(storedNameAddressSourceModified(byNativeStatement.getId())).isEqualTo(LocalDateTime.of(2026, 10, 25, 1, 30));
	}

	@Test
	@Transactional(propagation = NOT_SUPPORTED)
	void findForUpdateLocksCustomerUntilTransactionEnds() {
		final var customer = customer(randomUUID().toString());
		final var template = new TransactionTemplate(transactionManager);
		template.executeWithoutResult(_ -> customerRepository.insertIfAbsent(customer));

		try {
			template.executeWithoutResult(_ -> {
				customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, customer.getPartyId()).orElseThrow();

				assertThat(isLocked(jdbcTemplate, "customer", customer.getId())).isTrue();
			});

			assertThat(isLocked(jdbcTemplate, "customer", customer.getId())).isFalse();
		} finally {
			deleteCustomers(customer.getPartyId());
		}
	}

	@Test
	@Transactional(propagation = NOT_SUPPORTED)
	void concurrentInsertsOfSameCustomerGiveOneCustomer() throws Exception {
		final var partyId = randomUUID().toString();
		final var first = customer(partyId);
		final var second = customer(partyId);
		final var template = new TransactionTemplate(transactionManager);
		template.setIsolationLevel(ISOLATION_READ_COMMITTED);
		final var firstInserted = new CountDownLatch(1);

		try (final var executor = Executors.newFixedThreadPool(2)) {
			final var firstResult = executor.submit(() -> template.execute(_ -> {
				customerRepository.insertIfAbsent(first);
				firstInserted.countDown();
				final var secondWaited = awaitStatement(jdbcTemplate, "insert into customer ");
				final var id = customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, partyId).orElseThrow().getId();
				return secondWaited ? id : "second insert never waited";
			}));
			final var secondResult = executor.submit(() -> {
				assertThat(firstInserted.await(10, SECONDS)).isTrue();
				return template.execute(_ -> {
					customerRepository.insertIfAbsent(second);
					return customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, partyId).orElseThrow().getId();
				});
			});

			assertThat(firstResult.get(30, SECONDS)).isEqualTo(first.getId());
			assertThat(secondResult.get(30, SECONDS)).isEqualTo(first.getId());
			assertThat(countCustomers(partyId)).isOne();
		} finally {
			deleteCustomers(partyId);
		}
	}

	private Integer countCustomers(final String partyId) {
		return jdbcTemplate.queryForObject("select count(*) from customer where municipality_id = ? and party_id = ?", Integer.class, MUNICIPALITY_ID, partyId);
	}

	private LocalDateTime storedNameAddressSourceModified(final String id) {
		return jdbcTemplate.queryForObject("select name_address_source_modified from customer where id = ?", LocalDateTime.class, id);
	}

	private void deleteCustomers(final String partyId) {
		jdbcTemplate.update("delete from customer where municipality_id = ? and party_id = ?", MUNICIPALITY_ID, partyId);
	}

	private static CustomerEntity customer(final String partyId) {
		final var offset = ofHours(5);
		return CustomerEntity.create()
			.withId(randomUUID().toString())
			.withMunicipalityId(MUNICIPALITY_ID)
			.withPartyId(partyId)
			.withPartyType(PRIVATE)
			.withName("Anna Andersson")
			.withNameAddressSourceModified(OffsetDateTime.of(2026, 1, 2, 3, 4, 5, 6_000_000, offset))
			.withProtectionLevel(SECRECY_MARKING)
			.withRegistryPartyId(partyId)
			.withCreated(OffsetDateTime.now(offset).truncatedTo(MILLIS));
	}
}
