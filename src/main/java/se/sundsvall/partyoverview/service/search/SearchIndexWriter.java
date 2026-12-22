package se.sundsvall.partyoverview.service.search;

import jakarta.persistence.EntityManager;
import java.io.IOException;
import java.util.Collection;
import java.util.HashSet;
import org.hibernate.search.mapper.orm.Search;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.search.OpenSearchClient;
import se.sundsvall.partyoverview.service.search.exception.SearchIndexOutageException;
import se.sundsvall.partyoverview.service.search.exception.SearchIndexRejectedException;
import se.sundsvall.partyoverview.service.util.SearchFailureUtil;

import static org.hibernate.search.mapper.pojo.work.IndexingPlanSynchronizationStrategy.writeSync;

/**
 * Writes customers to the search index with an explicit indexing plan, which is the only way the service indexes
 * outside a reindexing, since Hibernate Search's listeners are turned off (§6.2).
 */
@Component
public class SearchIndexWriter {

	static final String INDEX_MISSING = "the index is missing and is created by a reindexing";

	private final EntityManager entityManager;
	private final OpenSearchClient openSearchClient;
	private final TransactionTemplate readOnlyTransaction;

	public SearchIndexWriter(final EntityManager entityManager, final OpenSearchClient openSearchClient, final PlatformTransactionManager transactionManager) {
		this.entityManager = entityManager;
		this.openSearchClient = openSearchClient;
		this.readOnlyTransaction = new TransactionTemplate(transactionManager);
		this.readOnlyTransaction.setReadOnly(true);
	}

	/**
	 * Writes the customers' documents in one read-only transaction, and returns when OpenSearch has written them
	 * ({@code writeSync}). A customer that exists is added or updated, and one that does not is removed from the index.
	 * Nothing is written while the index is missing. Must only be called when the search is turned on.
	 *
	 * @param  customerIds                  the customers' ids
	 * @throws SearchIndexOutageException   if the index is missing, OpenSearch could not be reached, timed out or
	 *                                      answered 5xx, 429, {@code cluster_block_exception} or
	 *                                      {@code index_not_found_exception}, or the database could not be used. Some
	 *                                      of the documents may have been written.
	 * @throws SearchIndexRejectedException if OpenSearch rejected a document or a document could not be built. The other
	 *                                      documents may have been written.
	 */
	public void write(final Collection<String> customerIds) {
		verifyIndexExists();
		try {
			readOnlyTransaction.executeWithoutResult(_ -> {
				final var session = Search.session(entityManager);
				session.indexingPlanSynchronizationStrategy(writeSync());
				final var plan = session.indexingPlan();
				final var found = new HashSet<String>();
				entityManager.createQuery("select c from CustomerEntity c where c.id in :ids", CustomerEntity.class)
					.setParameter("ids", customerIds)
					.getResultList()
					.forEach(customer -> {
						found.add(customer.getId());
						plan.addOrUpdate(customer);
					});
				customerIds.stream()
					.filter(customerId -> !found.contains(customerId))
					.forEach(customerId -> plan.purge(CustomerEntity.class, customerId, null));
				plan.execute();
			});
		} catch (final RuntimeException e) {
			throw classified(e);
		}
	}

	private void verifyIndexExists() {
		final boolean exists;
		try {
			exists = openSearchClient.indexExists();
		} catch (final IOException | RuntimeException e) {
			throw new SearchIndexOutageException(SearchFailureUtil.describe(e));
		}
		if (!exists) {
			throw new SearchIndexOutageException(INDEX_MISSING);
		}
	}

	private static RuntimeException classified(final RuntimeException e) {
		final var description = SearchFailureUtil.describe(e);
		return SearchFailureUtil.isOutage(e) ? new SearchIndexOutageException(description) : new SearchIndexRejectedException(description);
	}
}
