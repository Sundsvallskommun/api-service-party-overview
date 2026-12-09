package se.sundsvall.partyoverview.integration.db;

import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockTimeoutException;
import java.sql.SQLException;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.hibernate.exception.LockAcquisitionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
	@MethodSource("lockFailures")
	void executeRunsWorkAgainInNewTransactionAfterLockFailure(final RuntimeException lockFailure, final CapturedOutput output) {
		when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
		when(work.get()).thenThrow(lockFailure).thenReturn("result");

		assertThat(deadlockRetry.execute(work)).isEqualTo("result");

		verify(work, times(2)).get();
		verify(transactionManager, times(2)).getTransaction(any());
		verify(transactionManager).rollback(any());
		verify(transactionManager).commit(any());
		assertThat(output).contains("attempt 1 of 3 (" + lockFailure.getClass().getSimpleName() + ")").doesNotContain(lockFailure.getMessage());
	}

	@Test
	void executeThrowsAfterThreeFailedAttempts(final CapturedOutput output) {
		final var last = new CannotAcquireLockException("Lock wait timeout exceeded");
		when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
		when(work.get())
			.thenThrow(new CannotAcquireLockException("Deadlock found when trying to get lock"))
			.thenThrow(new PessimisticLockingFailureException("Deadlock found when trying to get lock"))
			.thenThrow(last);

		assertThatThrownBy(() -> deadlockRetry.execute(work)).isSameAs(last);

		verify(work, times(3)).get();
		verify(transactionManager, times(3)).rollback(any());
		verify(transactionManager, never()).commit(any());
		assertThat(output).contains("all 3 attempts (CannotAcquireLockException)").doesNotContain("Lock wait timeout");
	}

	@ParameterizedTest
	@MethodSource("untranslatedLockFailures")
	void executeThrowsUntranslatedLockFailureAsSpringExceptionAfterThreeAttempts(final RuntimeException lockFailure) {
		when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
		when(work.get()).thenThrow(lockFailure);

		assertThatThrownBy(() -> deadlockRetry.execute(work))
			.isInstanceOf(PessimisticLockingFailureException.class)
			.hasCause(lockFailure);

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

	private static Stream<RuntimeException> lockFailures() {
		return Stream.concat(Stream.of(new CannotAcquireLockException("Deadlock found when trying to get lock")), untranslatedLockFailures());
	}

	private static Stream<RuntimeException> untranslatedLockFailures() {
		final var deadlock = new SQLException("Deadlock found when trying to get lock", "40001", 1213);
		final var timeout = new SQLException("Lock wait timeout exceeded", "HY000", 1205);
		return Stream.of(
			new jakarta.persistence.PessimisticLockException(deadlock.getMessage(), deadlock),
			new LockTimeoutException(timeout.getMessage(), timeout),
			new LockAcquisitionException(deadlock.getMessage(), deadlock),
			new org.hibernate.PessimisticLockException(timeout.getMessage(), timeout));
	}

	private static Stream<RuntimeException> otherFailures() {
		return Stream.of(new DataIntegrityViolationException("Duplicate entry"), new EntityNotFoundException("No customer"));
	}
}
