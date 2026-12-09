package se.sundsvall.partyoverview.integration.db;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;

import static java.time.ZoneOffset.ofHours;
import static java.util.UUID.randomUUID;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hibernate.exception.ConstraintViolationException.ConstraintKind.UNIQUE;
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
	private static final String SECOND_NEVER_WAITED = "second transaction never waited";

	@Autowired
	private CustomerRepository customerRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private EntityManager entityManager;

	@Test
	void findForUpdateReadsCreatedCustomer() {
		final var customer = customer(randomUUID().toString());

		customerRepository.saveAndFlush(customer);
		entityManager.clear();

		final var stored = customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, customer.getPartyId()).orElseThrow();
		assertThat(stored)
			.usingRecursiveComparison()
			.withComparatorForType(OffsetDateTime.timeLineOrder(), OffsetDateTime.class)
			.isEqualTo(customer);
		assertThat(stored.getCreated()).isNotNull();
		assertThat(stored.getModified()).isNull();
	}

	@Test
	void findForUpdateReadsEnterpriseWhoseRegistryPartyIsUnknown() {
		final var customer = customer(randomUUID().toString())
			.withPartyType(ENTERPRISE)
			.withProtectionLevel(UNKNOWN)
			.withRegistryPartyId(null)
			.withRegistryPartyUnknown(true);

		customerRepository.saveAndFlush(customer);
		entityManager.clear();

		final var stored = customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, customer.getPartyId()).orElseThrow();
		assertThat(stored.isRegistryPartyUnknown()).isTrue();
		assertThat(stored.getRegistryPartyId()).isNull();
		assertThat(stored.getProtectionLevel()).isEqualTo(UNKNOWN);
	}

	@Test
	void findForUpdateFindsNoCustomerInOtherMunicipality() {
		final var customer = customerRepository.saveAndFlush(customer(randomUUID().toString()));

		assertThat(customerRepository.findForUpdateByMunicipalityIdAndPartyId("2260", customer.getPartyId())).isEmpty();
	}

	@Test
	void secondCustomerWithSamePartyIdInMunicipalityGivesDuplicateKey() {
		final var partyId = randomUUID().toString();
		customerRepository.saveAndFlush(customer(partyId));
		customerRepository.saveAndFlush(customer(partyId).withMunicipalityId("2260"));
		final var duplicate = customer(partyId);

		assertThatThrownBy(() -> customerRepository.saveAndFlush(duplicate))
			.isInstanceOf(DataIntegrityViolationException.class)
			.cause().isInstanceOfSatisfying(ConstraintViolationException.class, violation -> assertThat(violation.getKind()).isEqualTo(UNIQUE));
	}

	@Test
	void timestampsAreStoredInUtc() {
		final var twoThirtyInSummerTime = OffsetDateTime.of(2026, 10, 25, 2, 30, 0, 0, ofHours(2));
		final var twoThirtyInWinterTime = OffsetDateTime.of(2026, 10, 25, 2, 30, 0, 0, ofHours(1));
		final var byEntity = customerRepository.saveAndFlush(customer(randomUUID().toString()).withNameAddressSourceModified(twoThirtyInSummerTime));
		final var byNativeStatement = customerRepository.saveAndFlush(customer(randomUUID().toString()));

		entityManager.createNativeQuery("update customer set name_address_source_modified = ?1 where id = ?2")
			.setParameter(1, twoThirtyInWinterTime)
			.setParameter(2, byNativeStatement.getId())
			.executeUpdate();

		assertThat(storedNameAddressSourceModified(byEntity.getId())).isEqualTo(LocalDateTime.of(2026, 10, 25, 0, 30));
		assertThat(storedNameAddressSourceModified(byNativeStatement.getId())).isEqualTo(LocalDateTime.of(2026, 10, 25, 1, 30));
	}

	@Test
	@Transactional(propagation = NOT_SUPPORTED)
	void findForUpdateLocksCustomerUntilTransactionEnds() {
		final var template = new TransactionTemplate(transactionManager);
		final var customer = template.execute(_ -> customerRepository.saveAndFlush(customer(randomUUID().toString())));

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
	void createdCustomerIsLockedUntilTransactionEnds() {
		final var partyId = randomUUID().toString();
		final var template = new TransactionTemplate(transactionManager);

		try {
			final var id = template.execute(_ -> {
				final var created = findOrCreate(partyId);

				assertThat(isLocked(jdbcTemplate, "customer", created)).isTrue();
				return created;
			});

			assertThat(isLocked(jdbcTemplate, "customer", id)).isFalse();
		} finally {
			deleteCustomers(partyId);
		}
	}

	@Test
	@Transactional(propagation = NOT_SUPPORTED)
	void readOfCustomerCreatedByOtherTransactionWaitsAndFindsIt() throws Exception {
		final var partyId = randomUUID().toString();
		final var template = readCommitted();
		final var firstCreated = new CountDownLatch(1);

		try (final var executor = Executors.newFixedThreadPool(2)) {
			final var first = executor.submit(() -> template.execute(_ -> {
				final var id = findOrCreate(partyId);
				firstCreated.countDown();
				return awaitStatement(jdbcTemplate, "select % from customer % for update") ? id : SECOND_NEVER_WAITED;
			}));
			final var second = executor.submit(() -> {
				await(firstCreated);
				return template.execute(_ -> findOrCreate(partyId));
			});

			final var firstId = first.get(30, SECONDS);
			assertThat(firstId).isNotEqualTo(SECOND_NEVER_WAITED);
			assertThat(second.get(30, SECONDS)).isEqualTo(firstId);
			assertThat(countCustomers(partyId)).isOne();
		} finally {
			deleteCustomers(partyId);
		}
	}

	@Test
	@Transactional(propagation = NOT_SUPPORTED)
	void creationAfterBothTransactionsReadWaitsAndGivesDuplicateKey() throws Exception {
		final var partyId = randomUUID().toString();
		final var template = readCommitted();
		final var bothRead = new CyclicBarrier(2);
		final var firstCreated = new CountDownLatch(1);

		try (final var executor = Executors.newFixedThreadPool(2)) {
			final var first = executor.submit(() -> template.execute(_ -> {
				assertThat(customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, partyId)).isEmpty();
				await(bothRead);
				final var id = customerRepository.saveAndFlush(customer(partyId)).getId();
				firstCreated.countDown();
				return awaitStatement(jdbcTemplate, "insert into customer %") ? id : SECOND_NEVER_WAITED;
			}));
			final var second = executor.submit(() -> template.execute(_ -> {
				assertThat(customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, partyId)).isEmpty();
				await(bothRead);
				await(firstCreated);
				return customerRepository.saveAndFlush(customer(partyId)).getId();
			}));

			assertThat(first.get(30, SECONDS)).isNotEqualTo(SECOND_NEVER_WAITED);
			assertThatThrownBy(() -> second.get(30, SECONDS))
				.isInstanceOf(ExecutionException.class)
				.cause().isInstanceOf(DataIntegrityViolationException.class)
				.cause().isInstanceOfSatisfying(ConstraintViolationException.class, violation -> assertThat(violation.getKind()).isEqualTo(UNIQUE));
			assertThat(countCustomers(partyId)).isOne();
		} finally {
			deleteCustomers(partyId);
		}
	}

	private TransactionTemplate readCommitted() {
		final var template = new TransactionTemplate(transactionManager);
		template.setIsolationLevel(ISOLATION_READ_COMMITTED);
		return template;
	}

	private String findOrCreate(final String partyId) {
		return customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, partyId)
			.orElseGet(() -> customerRepository.saveAndFlush(customer(partyId)))
			.getId();
	}

	private static void await(final CountDownLatch latch) {
		try {
			assertThat(latch.await(10, SECONDS)).isTrue();
		} catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

	private static void await(final CyclicBarrier barrier) {
		try {
			barrier.await(10, SECONDS);
		} catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		} catch (final BrokenBarrierException | TimeoutException e) {
			throw new IllegalStateException(e);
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
		return CustomerEntity.create()
			.withMunicipalityId(MUNICIPALITY_ID)
			.withPartyId(partyId)
			.withPartyType(PRIVATE)
			.withName("Anna Andersson")
			.withNameAddressSourceModified(OffsetDateTime.of(2026, 1, 2, 3, 4, 5, 6_000_000, ofHours(5)))
			.withProtectionLevel(SECRECY_MARKING)
			.withRegistryPartyId(partyId);
	}
}
