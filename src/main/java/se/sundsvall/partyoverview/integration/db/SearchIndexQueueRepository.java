package se.sundsvall.partyoverview.integration.db;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.partyoverview.integration.db.model.SearchIndexQueueEntity;

import static jakarta.persistence.LockModeType.PESSIMISTIC_WRITE;
import static org.springframework.transaction.annotation.Propagation.MANDATORY;

public interface SearchIndexQueueRepository extends JpaRepository<SearchIndexQueueEntity, String> {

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
