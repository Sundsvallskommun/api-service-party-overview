package se.sundsvall.partyoverview.integration.db.transaction;

import java.util.function.Supplier;
import org.hibernate.NonUniqueObjectException;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.support.PersistenceExceptionTranslator;
import org.springframework.orm.jpa.hibernate.HibernateExceptionTranslator;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.hibernate.exception.ConstraintViolationException.ConstraintKind.UNIQUE;
import static org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED;

/**
 * Runs a whole transaction again when it fails on a deadlock, a lock timeout or a duplicate key.
 * <p>
 * Each attempt runs in a new transaction with READ COMMITTED, so that a check after a lock wait sees what other
 * transactions have committed. A failed attempt is rolled back, and the work is run again in a new transaction, at most
 * {@value #MAX_ATTEMPTS} times in all. A duplicate key comes from a row that another transaction created at the same
 * time, and the next attempt finds that row.
 * <p>
 * A lock failure is a {@link PessimisticLockingFailureException}. A duplicate key is a {@link DuplicateKeyException},
 * or a {@link DataIntegrityViolationException} caused by a Hibernate {@link ConstraintViolationException} of the kind
 * {@code UNIQUE}, which is how Spring translates a duplicate key from Hibernate. The JPA and Hibernate exceptions that
 * Spring translates to one of them, as from a direct {@code EntityManager} call, count too, except a
 * {@link NonUniqueObjectException}, which is two instances of one entity in the session. Other exceptions roll the
 * transaction back and are thrown at once.
 * <p>
 * When every attempt fails, the last failure is thrown. A duplicate key in every attempt is a bug, since a row that
 * another transaction created is found in the next attempt, and is thrown as it is. A duplicate key after a lock
 * failure is thrown as a {@link ConcurrencyFailureException}, which is transient like the lock failure.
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
	 * Runs the work in a transaction, and again in a new transaction if it fails on a deadlock, a lock timeout or a
	 * duplicate key.
	 *
	 * @param  <T>                                the type of the result
	 * @param  work                               the work, which may run up to {@value #MAX_ATTEMPTS} times and must
	 *                                            therefore have no effects outside the transaction
	 * @return                                    the result of the attempt that succeeded
	 * @throws IllegalStateException              if a transaction is already active, since the work would then join it
	 *                                            and could not be run again
	 * @throws PessimisticLockingFailureException if all {@value #MAX_ATTEMPTS} attempts fail, and the last one on a lock
	 * @throws ConcurrencyFailureException        if all {@value #MAX_ATTEMPTS} attempts fail, the last one on a duplicate
	 *                                            key, which is the cause, and an earlier one on a lock
	 * @throws DataIntegrityViolationException    if all {@value #MAX_ATTEMPTS} attempts fail on a duplicate key
	 */
	public <T> T execute(final Supplier<T> work) {
		if (TransactionSynchronizationManager.isActualTransactionActive()) {
			throw new IllegalStateException("DeadlockRetry must be called outside a transaction");
		}
		var onlyDuplicateKeys = true;
		for (var attempt = 1;; attempt++) {
			try {
				return transactionTemplate.execute(_ -> work.get());
			} catch (final RuntimeException e) {
				final var conflict = asConflict(e);
				if (conflict == null) {
					throw e;
				}
				final var duplicateKey = isDuplicateKey(conflict);
				onlyDuplicateKeys &= duplicateKey;
				if (attempt == MAX_ATTEMPTS) {
					LOG.warn("The transaction failed in all {} attempts ({})", MAX_ATTEMPTS, e.getClass().getSimpleName());
					throw duplicateKey && !onlyDuplicateKeys ? new ConcurrencyFailureException("Duplicate key after a lock failure", conflict) : conflict;
				}
				LOG.info("The transaction failed in attempt {} of {} ({}) and is run again", attempt, MAX_ATTEMPTS, e.getClass().getSimpleName());
			}
		}
	}

	/**
	 * @return the exception as Spring's lock failure or duplicate key, or null if it is neither
	 */
	private static DataAccessException asConflict(final RuntimeException e) {
		final var translated = e instanceof final DataAccessException dataAccessException ? dataAccessException : TRANSLATOR.translateExceptionIfPossible(e);
		return translated instanceof PessimisticLockingFailureException || isDuplicateKey(translated) ? translated : null;
	}

	private static boolean isDuplicateKey(final DataAccessException e) {
		return e instanceof DuplicateKeyException && !(e.getCause() instanceof NonUniqueObjectException)
			|| e instanceof DataIntegrityViolationException && e.getCause() instanceof final ConstraintViolationException violation && violation.getKind() == UNIQUE;
	}
}
