package se.sundsvall.partyoverview.integration.db.transaction;

import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.PersistenceException;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.hibernate.NonUniqueObjectException;
import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.ConstraintViolationException.ConstraintKind;
import org.hibernate.exception.LockAcquisitionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hibernate.exception.ConstraintViolationException.ConstraintKind.NOT_NULL;
import static org.hibernate.exception.ConstraintViolationException.ConstraintKind.UNIQUE;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED;
import static org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRED;

@ExtendWith({
	MockitoExtension.class, OutputCaptureExtension.class
})
class DeadlockRetryTest {

	@Mock
	private PlatformTransactionManager transactionManager;

	@Mock
	private Supplier<String> work;

	@Captor
	private ArgumentCaptor<TransactionDefinition> definitionCaptor;

	private DeadlockRetry deadlockRetry;

	@BeforeEach
	void setup() {
		deadlockRetry = new DeadlockRetry(transactionManager);
	}

	@Test
	void executeRunsWorkInReadCommittedTransaction() {
		when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
		when(work.get()).thenReturn("result");

		assertThat(deadlockRetry.execute(work)).isEqualTo("result");

		verify(transactionManager).getTransaction(definitionCaptor.capture());
		assertThat(definitionCaptor.getValue().getIsolationLevel()).isEqualTo(ISOLATION_READ_COMMITTED);
		assertThat(definitionCaptor.getValue().getPropagationBehavior()).isEqualTo(PROPAGATION_REQUIRED);
		verify(transactionManager).commit(any());
		verify(transactionManager, never()).rollback(any());
	}

	@ParameterizedTest
	@MethodSource("conflicts")
	void executeRunsWorkAgainInNewTransactionAfterConflict(final RuntimeException conflict, final CapturedOutput output) {
		when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
		when(work.get()).thenThrow(conflict).thenReturn("result");

		assertThat(deadlockRetry.execute(work)).isEqualTo("result");

		verify(work, times(2)).get();
		verify(transactionManager, times(2)).getTransaction(any());
		verify(transactionManager).rollback(any());
		verify(transactionManager).commit(any());
		assertThat(output).contains("attempt 1 of 3 (" + conflict.getClass().getSimpleName() + ")").doesNotContain(conflict.getMessage());
	}

	@Test
	void executeThrowsAfterThreeFailedAttempts(final CapturedOutput output) {
		final var last = new CannotAcquireLockException("Lock wait timeout exceeded");
		when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
		when(work.get())
			.thenThrow(new CannotAcquireLockException("Deadlock found when trying to get lock"))
			.thenThrow(new DuplicateKeyException("Duplicate entry"))
			.thenThrow(last);

		assertThatThrownBy(() -> deadlockRetry.execute(work)).isSameAs(last);

		verify(work, times(3)).get();
		verify(transactionManager, times(3)).rollback(any());
		verify(transactionManager, never()).commit(any());
		assertThat(output).contains("all 3 attempts (CannotAcquireLockException)").doesNotContain("Lock wait timeout");
	}

	@Test
	void executeThrowsDuplicateKeyAfterLockFailureAsConcurrencyFailure(final CapturedOutput output) {
		final var duplicate = new DataIntegrityViolationException("could not execute statement", violation(UNIQUE, 1062));
		when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
		when(work.get())
			.thenThrow(new CannotAcquireLockException("Deadlock found when trying to get lock"))
			.thenThrow(new DataIntegrityViolationException("could not execute statement", violation(UNIQUE, 1062)))
			.thenThrow(duplicate);

		assertThatThrownBy(() -> deadlockRetry.execute(work))
			.isExactlyInstanceOf(ConcurrencyFailureException.class)
			.isNotInstanceOf(DataIntegrityViolationException.class)
			.hasCause(duplicate);

		verify(work, times(3)).get();
		assertThat(output).contains("all 3 attempts (DataIntegrityViolationException)").doesNotContain("Constraint violated");
	}

	@Test
	void executeThrowsDuplicateKeyInAllAttemptsAsItIs() {
		final var last = new DuplicateKeyException("Duplicate entry");
		when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
		when(work.get())
			.thenThrow(new DataIntegrityViolationException("could not execute statement", violation(UNIQUE, 1062)))
			.thenThrow(new DuplicateKeyException("Duplicate entry"))
			.thenThrow(last);

		assertThatThrownBy(() -> deadlockRetry.execute(work)).isSameAs(last);

		verify(work, times(3)).get();
	}

	@ParameterizedTest
	@MethodSource("untranslatedConflicts")
	void executeThrowsUntranslatedConflictAsSpringExceptionAfterThreeAttempts(final RuntimeException conflict, final Class<? extends DataAccessException> translated) {
		when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
		when(work.get()).thenThrow(conflict);

		assertThatThrownBy(() -> deadlockRetry.execute(work))
			.isInstanceOf(translated)
			.hasRootCauseInstanceOf(SQLException.class);

		verify(work, times(3)).get();
	}

	@ParameterizedTest
	@MethodSource("otherFailures")
	void executeThrowsOtherExceptionsAtOnce(final RuntimeException exception) {
		when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
		when(work.get()).thenThrow(exception);

		assertThatThrownBy(() -> deadlockRetry.execute(work)).isSameAs(exception);

		verify(work).get();
		verify(transactionManager).rollback(any());
	}

	@Test
	void executeRefusesToRunInsideTransaction() {
		TransactionSynchronizationManager.setActualTransactionActive(true);
		try {
			assertThatThrownBy(() -> deadlockRetry.execute(work))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("DeadlockRetry must be called outside a transaction");
		} finally {
			TransactionSynchronizationManager.setActualTransactionActive(false);
		}

		verifyNoInteractions(work, transactionManager);
	}

	private static Stream<RuntimeException> conflicts() {
		return Stream.concat(
			Stream.of(
				new CannotAcquireLockException("Deadlock found when trying to get lock"),
				new DuplicateKeyException("Duplicate entry"),
				new DataIntegrityViolationException("could not execute statement", violation(UNIQUE, 1062))),
			untranslatedConflicts().map(arguments -> (RuntimeException) arguments.get()[0]));
	}

	private static Stream<Arguments> untranslatedConflicts() {
		final var deadlock = new SQLException("Deadlock found when trying to get lock", "40001", 1213);
		final var timeout = new SQLException("Lock wait timeout exceeded", "HY000", 1205);
		final var duplicate = violation(UNIQUE, 1062);
		return Stream.of(
			arguments(new jakarta.persistence.PessimisticLockException(deadlock.getMessage(), deadlock), PessimisticLockingFailureException.class),
			arguments(new LockTimeoutException(timeout.getMessage(), timeout), PessimisticLockingFailureException.class),
			arguments(new LockAcquisitionException(deadlock.getMessage(), deadlock), PessimisticLockingFailureException.class),
			arguments(new org.hibernate.PessimisticLockException(timeout.getMessage(), timeout), PessimisticLockingFailureException.class),
			arguments(duplicate, DataIntegrityViolationException.class),
			arguments(new PersistenceException(duplicate.getMessage(), duplicate), DataIntegrityViolationException.class));
	}

	private static Stream<RuntimeException> otherFailures() {
		final var notNull = violation(NOT_NULL, 1048);
		final var sameEntityTwice = new NonUniqueObjectException("1148c2cf-b87b-43c9-9a69-e566854819ac", "CustomerEntity");
		return Stream.of(
			new DataIntegrityViolationException("Column 'name' cannot be null"),
			new DataIntegrityViolationException("could not execute statement", notNull),
			notNull,
			new PersistenceException(notNull.getMessage(), notNull),
			new EntityNotFoundException("No customer"),
			sameEntityTwice,
			new DuplicateKeyException(sameEntityTwice.getMessage(), sameEntityTwice));
	}

	private static ConstraintViolationException violation(final ConstraintKind kind, final int errorCode) {
		final var sqlException = new SQLIntegrityConstraintViolationException("Constraint violated", "23000", errorCode);
		return new ConstraintViolationException(sqlException.getMessage(), sqlException, kind, "uq_customer_municipality_id_party_id");
	}
}
