package se.sundsvall.partyoverview.integration.db;

import jakarta.persistence.EntityManager;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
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
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;

import static jakarta.persistence.LockModeType.PESSIMISTIC_WRITE;
import static java.time.OffsetDateTime.now;
import static java.time.temporal.ChronoUnit.MILLIS;
import static java.util.UUID.randomUUID;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;

@DataJpaTest
@AutoConfigureTestDatabase(replace = NONE)
@ActiveProfiles("junit")
@Import(DeadlockRetry.class)
@Transactional(propagation = NOT_SUPPORTED)
class DeadlockRetryDatabaseTest {

	private static final String MUNICIPALITY_ID = "2281";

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
	 * How the work locks a customer: through Spring Data, which translates the lock failure, or through the
	 * {@code EntityManager}, which throws it as a JPA exception.
	 */
	enum LockPath {
		REPOSITORY,
		ENTITY_MANAGER
	}

	@ParameterizedTest
	@EnumSource(LockPath.class)
	void transactionThatLosesDeadlockIsRunAgain(final LockPath lockPath) throws Exception {
		final var first = customer();
		final var second = customer();
		new TransactionTemplate(transactionManager).executeWithoutResult(_ -> {
			customerRepository.insertIfAbsent(first);
			customerRepository.insertIfAbsent(second);
		});
		final var bothHoldFirstLock = new CyclicBarrier(2);
		final var attemptsFirstToSecond = new AtomicInteger();
		final var attemptsSecondToFirst = new AtomicInteger();

		try (final var executor = Executors.newFixedThreadPool(2)) {
			final var firstToSecond = executor.submit(() -> deadlockRetry.execute(() -> lockInOrder(lockPath, first, second, attemptsFirstToSecond, bothHoldFirstLock)));
			final var secondToFirst = executor.submit(() -> deadlockRetry.execute(() -> lockInOrder(lockPath, second, first, attemptsSecondToFirst, bothHoldFirstLock)));

			assertThat(firstToSecond.get(30, SECONDS)).isEqualTo(second.getId());
			assertThat(secondToFirst.get(30, SECONDS)).isEqualTo(first.getId());
		} finally {
			jdbcTemplate.update("delete from customer where id in (?, ?)", first.getId(), second.getId());
		}
		assertThat(attemptsFirstToSecond.get() + attemptsSecondToFirst.get()).isEqualTo(3);
	}

	@ParameterizedTest
	@EnumSource(LockPath.class)
	void transactionThatKeepsTimingOutOnLockFailsAfterThreeAttempts(final LockPath lockPath) throws Exception {
		final var customer = customer();
		new TransactionTemplate(transactionManager).executeWithoutResult(_ -> customerRepository.insertIfAbsent(customer));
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
					jdbcTemplate.execute("set session innodb_lock_wait_timeout = 1");
					try {
						return lock(lockPath, customer);
					} finally {
						jdbcTemplate.execute("set session innodb_lock_wait_timeout = default");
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

	private static void awaitQuietly(final CountDownLatch latch) {
		try {
			assertThat(latch.await(30, SECONDS)).isTrue();
		} catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

	private String lock(final LockPath lockPath, final CustomerEntity customer) {
		return switch (lockPath) {
			case REPOSITORY -> customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, customer.getPartyId()).orElseThrow().getId();
			case ENTITY_MANAGER -> entityManager.find(CustomerEntity.class, customer.getId(), PESSIMISTIC_WRITE).getId();
		};
	}

	private String lockInOrder(final LockPath lockPath, final CustomerEntity first, final CustomerEntity second, final AtomicInteger attempts,
		final CyclicBarrier bothHoldFirstLock) {
		final var attempt = attempts.incrementAndGet();
		lock(lockPath, first);
		if (attempt == 1) {
			try {
				bothHoldFirstLock.await(10, SECONDS);
			} catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException(e);
			} catch (final BrokenBarrierException | TimeoutException e) {
				throw new IllegalStateException(e);
			}
		}
		return lock(lockPath, second);
	}

	private static CustomerEntity customer() {
		return CustomerEntity.create()
			.withId(randomUUID().toString())
			.withMunicipalityId(MUNICIPALITY_ID)
			.withPartyId(randomUUID().toString())
			.withPartyType(PRIVATE)
			.withProtectionLevel(UNKNOWN)
			.withCreated(now().truncatedTo(MILLIS));
	}
}
