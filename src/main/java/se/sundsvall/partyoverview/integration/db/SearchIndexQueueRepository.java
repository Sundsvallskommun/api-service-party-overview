package se.sundsvall.partyoverview.integration.db;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.partyoverview.integration.db.model.SearchIndexQueueEntity;
import se.sundsvall.partyoverview.integration.db.transaction.DeadlockRetry;

import static jakarta.persistence.LockModeType.PESSIMISTIC_WRITE;
import static org.springframework.transaction.annotation.Propagation.MANDATORY;

public interface SearchIndexQueueRepository extends JpaRepository<SearchIndexQueueEntity, String> {

	/**
	 * The number of failed attempts after which the relay leaves a row alone and the health of the search is RESTRICTED.
	 */
	int MAX_ATTEMPTS = 5;

	/**
	 * Reads the oldest rows that the relay is to try, with {@code prioritized} as given and fewer than
	 * {@link #MAX_ATTEMPTS} attempts, the oldest first. The equality on {@code prioritized} lets the query read
	 * {@code idx_search_index_queue_prioritized_created_attempts} in order, without sorting, and the attempts are checked
	 * in the index, so that the failed rows are never read from the table.
	 *
	 * @param  prioritized whether to read the prioritized rows or the others
	 * @param  attempts    the number of attempts that the rows have fewer than
	 * @param  limit       the most rows to read
	 * @return             the rows, without locking them
	 */
	List<QueuedCustomer> findByPrioritizedAndAttemptsLessThanOrderByCreated(boolean prioritized, int attempts, Limit limit);

	/**
	 * Deletes a row whose customer has been written to the index, unless it has been marked again since it was read.
	 * Must be called in a transaction.
	 *
	 * @param  customerId the customer's id
	 * @param  version    the version that was read
	 * @return            1 if the row was deleted, and 0 if it has a newer mark or is gone
	 */
	@Modifying
	@Query("delete from SearchIndexQueueEntity q where q.customerId = :customerId and q.version = :version")
	int deleteByCustomerIdAndVersion(String customerId, long version);

	/**
	 * Counts a failed attempt on a row, unless it has been marked again since it was read, which resets its attempts.
	 * Must be called in a transaction.
	 *
	 * @param  customerId the customer's id
	 * @param  version    the version that was read
	 * @return            1 if the row was updated, and 0 if it has a newer mark or is gone
	 */
	@Modifying
	@Query("update SearchIndexQueueEntity q set q.attempts = q.attempts + 1 where q.customerId = :customerId and q.version = :version")
	int incrementAttempts(String customerId, long version);

	/**
	 * @param  attempts a number of attempts
	 * @return          true if any row has at least that many failed attempts
	 */
	boolean existsByAttemptsGreaterThanEqual(int attempts);

	/**
	 * Tells whether a row that the relay is to write, with fewer than {@link #MAX_ATTEMPTS} attempts, has waited since
	 * before the time. Asks once with {@code prioritized} set and once without, so that each reads
	 * {@code idx_search_index_queue_prioritized_created_attempts} as a range.
	 *
	 * @param  created the time
	 * @return         true if such a row was created before the time
	 */
	default boolean existsPendingCreatedBefore(final OffsetDateTime created) {
		return existsByPrioritizedAndAttemptsLessThanAndCreatedBefore(true, MAX_ATTEMPTS, created)
			|| existsByPrioritizedAndAttemptsLessThanAndCreatedBefore(false, MAX_ATTEMPTS, created);
	}

	/**
	 * @param  prioritized whether to look at the prioritized rows or the others
	 * @param  attempts    the number of attempts that the rows have fewer than
	 * @param  created     the time that the rows were created before
	 * @return             true if such a row exists
	 */
	boolean existsByPrioritizedAndAttemptsLessThanAndCreatedBefore(boolean prioritized, int attempts, OffsetDateTime created);

	/**
	 * @param  limit the most rows to read
	 * @return       some of the rows, in no particular order, without locking them
	 */
	List<QueuedCustomer> findBy(Limit limit);

	/**
	 * Deletes the customers' rows, whatever their version. Must be called in a transaction.
	 *
	 * @param  customerIds the customers' ids
	 * @return             the number of rows deleted
	 */
	@Modifying
	@Query("delete from SearchIndexQueueEntity q where q.customerId in :customerIds")
	int deleteByCustomerIdIn(Collection<String> customerIds);

	/**
	 * Deletes some of the rows, so that the whole queue can be deleted in batches whose locks are held for a short time.
	 * Joins the caller's transaction.
	 *
	 * @param  limit the most rows to delete
	 * @return       the number of rows deleted
	 */
	@Transactional(propagation = MANDATORY)
	default int deleteSome(final int limit) {
		final var customerIds = findBy(Limit.of(limit)).stream().map(QueuedCustomer::getCustomerId).toList();
		return customerIds.isEmpty() ? 0 : deleteByCustomerIdIn(customerIds);
	}

	/**
	 * Puts a customer that the reindexing could not index in the queue with {@link #MAX_ATTEMPTS} attempts, so that the
	 * relay leaves it alone and the health of the search is RESTRICTED until the customer is marked again. A customer
	 * that is already in the queue is left as it is: the reindexing emptied the queue before MassIndexer started, so the
	 * row is a later mark, which the relay tries. Joins the caller's transaction, and a duplicate key is handled as for
	 * {@link #mark}.
	 *
	 * @param customerId the customer's id
	 */
	@Transactional(propagation = MANDATORY)
	default void markFailed(final String customerId) {
		if (findForUpdateByCustomerId(customerId).isEmpty()) {
			saveAndFlush(SearchIndexQueueEntity.create().withCustomerId(customerId).withAttempts(MAX_ATTEMPTS));
		}
	}

	/**
	 * A row of the queue as the relay reads it.
	 */
	interface QueuedCustomer {

		String getCustomerId();

		long getVersion();
	}

	/**
	 * Reads the customer's row in the queue and locks it until the transaction ends ({@code SELECT … FOR UPDATE}).
	 *
	 * @param  customerId the customer's id
	 * @return            the locked row, or empty if the customer is not marked
	 */
	@Lock(PESSIMISTIC_WRITE)
	Optional<SearchIndexQueueEntity> findForUpdateByCustomerId(String customerId);

	/**
	 * Marks the customer for indexing. A customer that is not marked gets a row with version 0. A customer that is already
	 * marked gets a higher version and zero attempts, and keeps its {@code created}, so that it keeps its place in the
	 * queue. {@code prioritized} is set by a prioritized mark and never cleared by a later one.
	 * <p>
	 * The mark joins the caller's transaction, and the row stays locked until it ends. A call outside a transaction throws
	 * {@code IllegalTransactionStateException}. If two transactions mark a customer that is not marked, and both read
	 * before either created the row, the second insert fails on the primary key, and {@link DeadlockRetry} runs the
	 * transaction again, which then finds the row.
	 *
	 * @param customerId  the customer's id
	 * @param prioritized whether the mark is prioritized, as when the customer or one of its contact rows is deleted
	 */
	@Transactional(propagation = MANDATORY)
	default void mark(final String customerId, final boolean prioritized) {
		findForUpdateByCustomerId(customerId).ifPresentOrElse(
			marked -> {
				marked.setVersion(marked.getVersion() + 1);
				marked.setAttempts(0);
				marked.setPrioritized(marked.isPrioritized() || prioritized);
			},
			() -> saveAndFlush(SearchIndexQueueEntity.create().withCustomerId(customerId).withPrioritized(prioritized)));
	}
}
