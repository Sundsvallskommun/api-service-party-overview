package se.sundsvall.partyoverview.integration.db;

import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.support.PersistenceExceptionTranslator;
import org.springframework.orm.jpa.hibernate.HibernateExceptionTranslator;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED;

/**
 * Runs a whole transaction again when it fails on a deadlock or a lock timeout.
 * <p>
 * Each attempt runs in a new transaction with READ COMMITTED, so that a check after a lock wait sees what other
 * transactions have committed. A lock failure rolls the attempt back, and the work is run again in a new transaction,
 * at most {@value #MAX_ATTEMPTS} times in all. A lock failure is a {@link PessimisticLockingFailureException}, or a JPA
 * or Hibernate exception that Spring translates to one, as from a direct {@code EntityManager} call. Other exceptions
 * roll the transaction back and are thrown at once.
 */
@Component
public class DeadlockRetry {

	static final int MAX_ATTEMPTS = 3;

	private static final Logger LOG = LoggerFactory.getLogger(DeadlockRetry.class);
	private static final PersistenceExceptionTranslator TRANSLATOR = new HibernateExceptionTranslator();

	private final TransactionTemplate transactionTemplate;

	public DeadlockRetry(final PlatformTransactionManager transactionManager) {
		this.transactionTemplate = new TransactionTemplate(transactionManager);
		this.transactionTemplate.setIsolationLevel(ISOLATION_READ_COMMITTED);
	}

	/**
	 * Runs the work in a transaction, and again in a new transaction if it fails on a deadlock or a lock timeout.
	 *
	 * @param  <T>                                the type of the result
	 * @param  work                               the work, which may run up to {@value #MAX_ATTEMPTS} times and must
	 *                                            therefore have no effects outside the transaction
	 * @return                                    the result of the attempt that succeeded
	 * @throws IllegalStateException              if a transaction is already active, since the work would then join it
	 *                                            and could not be run again
	 * @throws PessimisticLockingFailureException if all {@value #MAX_ATTEMPTS} attempts fail on a lock
	 */
	public <T> T execute(final Supplier<T> work) {
		if (TransactionSynchronizationManager.isActualTransactionActive()) {
			throw new IllegalStateException("DeadlockRetry must be called outside a transaction");
		}
		for (var attempt = 1;; attempt++) {
			try {
				return transactionTemplate.execute(_ -> work.get());
			} catch (final RuntimeException e) {
				final var lockFailure = asLockFailure(e);
				if (lockFailure == null) {
					throw e;
				}
				if (attempt == MAX_ATTEMPTS) {
					LOG.warn("The transaction failed on a lock in all {} attempts ({})", MAX_ATTEMPTS, e.getClass().getSimpleName());
					throw lockFailure;
				}
				LOG.info("The transaction failed on a lock in attempt {} of {} ({}) and is run again", attempt, MAX_ATTEMPTS, e.getClass().getSimpleName());
			}
		}
	}

	private static PessimisticLockingFailureException asLockFailure(final RuntimeException e) {
		if (e instanceof final PessimisticLockingFailureException lockFailure) {
			return lockFailure;
		}
		return TRANSLATOR.translateExceptionIfPossible(e) instanceof final PessimisticLockingFailureException lockFailure ? lockFailure : null;
	}
}
