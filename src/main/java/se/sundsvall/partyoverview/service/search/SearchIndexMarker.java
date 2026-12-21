package se.sundsvall.partyoverview.service.search;

import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import se.sundsvall.partyoverview.integration.db.SearchIndexQueueRepository;

/**
 * Marks customers for indexing in {@code search_index_queue}. The marks of a transaction are gathered, and written
 * just before it commits, in the order of the customers' ids, so that two transactions never take the queue's row locks
 * in different orders. Several marks of a customer in one transaction become one, which is prioritized if any of them
 * is. A transaction that rolls back writes no marks, and one that commits with marks starts a run of the relay.
 */
@Component
public class SearchIndexMarker {

	private final SearchIndexQueueRepository searchIndexQueueRepository;
	private final SearchIndexRelayTrigger searchIndexRelayTrigger;

	public SearchIndexMarker(final SearchIndexQueueRepository searchIndexQueueRepository, final SearchIndexRelayTrigger searchIndexRelayTrigger) {
		this.searchIndexQueueRepository = searchIndexQueueRepository;
		this.searchIndexRelayTrigger = searchIndexRelayTrigger;
	}

	/**
	 * Marks the customer for indexing when the current transaction commits.
	 *
	 * @param  customerId            the customer's id, also of a customer that the transaction deletes
	 * @param  prioritized           whether the mark is prioritized, as when the customer or one of its contact rows is
	 *                               deleted
	 * @throws IllegalStateException if no transaction is active
	 */
	public void mark(final String customerId, final boolean prioritized) {
		if (!TransactionSynchronizationManager.isActualTransactionActive() || !TransactionSynchronizationManager.isSynchronizationActive()) {
			throw new IllegalStateException("A customer can only be marked for indexing in a transaction");
		}
		marksOfTransaction().merge(customerId, prioritized, Boolean::logicalOr);
	}

	@SuppressWarnings("unchecked")
	private Map<String, Boolean> marksOfTransaction() {
		final var bound = (Map<String, Boolean>) TransactionSynchronizationManager.getResource(this);
		if (bound != null) {
			return bound;
		}
		final var marks = new TreeMap<String, Boolean>();
		TransactionSynchronizationManager.bindResource(this, marks);
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

			@Override
			public void beforeCommit(final boolean readOnly) {
				marks.forEach(searchIndexQueueRepository::mark);
			}

			@Override
			public void afterCommit() {
				searchIndexRelayTrigger.runAfterCommit();
			}

			@Override
			public void afterCompletion(final int status) {
				TransactionSynchronizationManager.unbindResourceIfPossible(SearchIndexMarker.this);
			}
		});
		return marks;
	}
}
