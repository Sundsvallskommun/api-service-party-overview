package se.sundsvall.partyoverview.integration.db.transaction;

import jakarta.persistence.EntityManager;
import java.util.Optional;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;

import static jakarta.persistence.LockModeType.PESSIMISTIC_WRITE;
import static java.util.UUID.randomUUID;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED;
import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;
import static se.sundsvall.partyoverview.integration.db.LockProbe.awaitStatement;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;

@DataJpaTest
@AutoConfigureTestDatabase(replace = NONE)
@ActiveProfiles("junit")
@Import(DeadlockRetry.class)
@Transactional(propagation = NOT_SUPPORTED)
class DeadlockRetryDatabaseTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String SECOND_NEVER_WAITED = "second insert never waited";
	private static final String LOCK_WAIT_TIMEOUT = "select @@session.innodb_lock_wait_timeout";

	@Autowired
	private DeadlockRetry deadlockRetry;

	@Autowired
	private CustomerRepository customerRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private EntityManager entityManager;

	/**
	 * How the work reaches the database: through Spring Data, which translates a failure, or through the
	 * {@code EntityManager}, which throws it as a JPA exception.
	 */
	enum AccessPath {
		REPOSITORY,
		ENTITY_MANAGER
	}

	@ParameterizedTest
	@EnumSource(AccessPath.class)
	void transactionThatLosesDeadlockIsRunAgain(final AccessPath accessPath) throws Exception {
		final var customers = new TransactionTemplate(transactionManager).execute(_ -> new CustomerEntity[] {
			customerRepository.saveAndFlush(customer(randomUUID().toString())),
			customerRepository.saveAndFlush(customer(randomUUID().toString()))
		});
		final var first = customers[0];
		final var second = customers[1];
		final var bothHoldFirstLock = new CyclicBarrier(2);
		final var attemptsFirstToSecond = new AtomicInteger();
		final var attemptsSecondToFirst = new AtomicInteger();

		try (final var executor = Executors.newFixedThreadPool(2)) {
			final var firstToSecond = executor.submit(() -> deadlockRetry.execute(() -> lockInOrder(accessPath, first, second, attemptsFirstToSecond, bothHoldFirstLock)));
			final var secondToFirst = executor.submit(() -> deadlockRetry.execute(() -> lockInOrder(accessPath, second, first, attemptsSecondToFirst, bothHoldFirstLock)));

			assertThat(firstToSecond.get(30, SECONDS)).isEqualTo(second.getId());
			assertThat(secondToFirst.get(30, SECONDS)).isEqualTo(first.getId());
		} finally {
			jdbcTemplate.update("delete from customer where id in (?, ?)", first.getId(), second.getId());
		}
		assertThat(attemptsFirstToSecond.get() + attemptsSecondToFirst.get()).isEqualTo(3);
	}

	@Test
	void aConnectionWaitsAtMostTenSecondsForALock() {
		assertThat(jdbcTemplate.queryForObject(LOCK_WAIT_TIMEOUT, Integer.class)).isEqualTo(10);
	}

	@ParameterizedTest
	@EnumSource(AccessPath.class)
	void transactionThatKeepsTimingOutOnLockFailsAfterThreeAttempts(final AccessPath accessPath) throws Exception {
		final var customer = new TransactionTemplate(transactionManager).execute(_ -> customerRepository.saveAndFlush(customer(randomUUID().toString())));
		final var locked = new CountDownLatch(1);
		final var release = new CountDownLatch(1);
		final var attempts = new AtomicInteger();

		try (final var executor = Executors.newSingleThreadExecutor()) {
			final var holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(_ -> {
				customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, customer.getPartyId()).orElseThrow();
				locked.countDown();
				awaitQuietly(release);
			}));
			try {
				assertThat(locked.await(10, SECONDS)).isTrue();

				assertThatThrownBy(() -> deadlockRetry.execute(() -> {
					attempts.incrementAndGet();
					final var lockWaitTimeout = jdbcTemplate.queryForObject(LOCK_WAIT_TIMEOUT, Integer.class);
					jdbcTemplate.execute("set session innodb_lock_wait_timeout = 1");
					try {
						return lock(accessPath, customer);
					} finally {
						jdbcTemplate.execute("set session innodb_lock_wait_timeout = " + lockWaitTimeout);
					}
				})).isInstanceOf(PessimisticLockingFailureException.class);
			} finally {
				release.countDown();
			}
			holder.get(30, SECONDS);
		} finally {
			jdbcTemplate.update("delete from customer where id = ?", customer.getId());
		}
		assertThat(attempts).hasValue(3);
	}

	@ParameterizedTest
	@EnumSource(AccessPath.class)
	void transactionThatCreatesCustomerCreatedAtSameTimeIsRunAgainAndFindsIt(final AccessPath accessPath) throws Exception {
		final var partyId = randomUUID().toString();
		final var template = new TransactionTemplate(transactionManager);
		template.setIsolationLevel(ISOLATION_READ_COMMITTED);
		final var bothRead = new CyclicBarrier(2);
		final var firstCreated = new CountDownLatch(1);
		final var attempts = new AtomicInteger();

		try (final var executor = Executors.newFixedThreadPool(2)) {
			final var first = executor.submit(() -> template.execute(_ -> {
				assertThat(find(partyId)).isEmpty();
				await(bothRead);
				final var id = create(accessPath, partyId).getId();
				firstCreated.countDown();
				return awaitStatement(jdbcTemplate, "insert into customer %") ? id : SECOND_NEVER_WAITED;
			}));
			final var second = executor.submit(() -> deadlockRetry.execute(() -> {
				final var attempt = attempts.incrementAndGet();
				final var found = find(partyId);
				if (found.isPresent()) {
					return found.get().getId();
				}
				if (attempt == 1) {
					await(bothRead);
					awaitQuietly(firstCreated);
				}
				return create(accessPath, partyId).getId();
			}));

			final var firstId = first.get(30, SECONDS);
			assertThat(firstId).isNotEqualTo(SECOND_NEVER_WAITED);
			assertThat(second.get(30, SECONDS)).isEqualTo(firstId);
			assertThat(jdbcTemplate.queryForObject("select count(*) from customer where party_id = ?", Integer.class, partyId)).isOne();
		} finally {
			jdbcTemplate.update("delete from customer where party_id = ?", partyId);
		}
		assertThat(attempts).hasValue(2);
	}

	private static void awaitQuietly(final CountDownLatch latch) {
		try {
			assertThat(latch.await(30, SECONDS)).isTrue();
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

	private Optional<CustomerEntity> find(final String partyId) {
		return customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, partyId);
	}

	private CustomerEntity create(final AccessPath accessPath, final String partyId) {
		final var customer = customer(partyId);
		switch (accessPath) {
			case REPOSITORY -> customerRepository.saveAndFlush(customer);
			case ENTITY_MANAGER -> {
				entityManager.persist(customer);
				entityManager.flush();
			}
		}
		return customer;
	}

	private String lock(final AccessPath accessPath, final CustomerEntity customer) {
		return switch (accessPath) {
			case REPOSITORY -> customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, customer.getPartyId()).orElseThrow().getId();
			case ENTITY_MANAGER -> entityManager.find(CustomerEntity.class, customer.getId(), PESSIMISTIC_WRITE).getId();
		};
	}

	private String lockInOrder(final AccessPath accessPath, final CustomerEntity first, final CustomerEntity second, final AtomicInteger attempts,
		final CyclicBarrier bothHoldFirstLock) {
		final var attempt = attempts.incrementAndGet();
		lock(accessPath, first);
		if (attempt == 1) {
			await(bothHoldFirstLock);
		}
		return lock(accessPath, second);
	}

	private static CustomerEntity customer(final String partyId) {
		return CustomerEntity.create()
			.withMunicipalityId(MUNICIPALITY_ID)
			.withPartyId(partyId)
			.withPartyType(PRIVATE)
			.withProtectionLevel(UNKNOWN);
	}
}
