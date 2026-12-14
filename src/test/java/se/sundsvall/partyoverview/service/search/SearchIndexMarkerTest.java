package se.sundsvall.partyoverview.service.search;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;
import se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class SearchIndexMarkerTest {

	@Mock
	private SearchIndexQueueRepository searchIndexQueueRepository;

	@InjectMocks
	private SearchIndexMarker marker;

	@AfterEach
	void tearDown() {
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.clearSynchronization();
		}
		TransactionSynchronizationManager.setActualTransactionActive(false);
		TransactionSynchronizationManager.unbindResourceIfPossible(marker);
	}

	@Test
	void theMarksAreWrittenBeforeCommitInTheOrderOfTheCustomersIds() {
		startTransaction();

		marker.mark("c", false);
		marker.mark("a", false);
		marker.mark("b", true);
		marker.mark("a", true);
		marker.mark("b", false);
		verifyNoInteractions(searchIndexQueueRepository);

		TransactionSynchronizationUtils.triggerBeforeCommit(false);
		final var order = inOrder(searchIndexQueueRepository);
		order.verify(searchIndexQueueRepository).mark("a", true);
		order.verify(searchIndexQueueRepository).mark("b", true);
		order.verify(searchIndexQueueRepository).mark("c", false);
		order.verifyNoMoreInteractions();

		TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_COMMITTED);
		assertThat(TransactionSynchronizationManager.hasResource(marker)).isFalse();
	}

	@Test
	void aRollbackWritesNoMarks() {
		startTransaction();

		marker.mark("a", true);
		TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);

		verifyNoInteractions(searchIndexQueueRepository);
		assertThat(TransactionSynchronizationManager.hasResource(marker)).isFalse();
	}

	@Test
	void aMarkNeedsATransaction() {
		assertThatIllegalStateException().isThrownBy(() -> marker.mark("a", false));
		TransactionSynchronizationManager.initSynchronization();
		assertThatIllegalStateException().isThrownBy(() -> marker.mark("a", false));
	}

	private static void startTransaction() {
		TransactionSynchronizationManager.initSynchronization();
		TransactionSynchronizationManager.setActualTransactionActive(true);
	}
}
