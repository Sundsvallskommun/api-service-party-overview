package se.sundsvall.partyoverview.integration.db;

import java.time.OffsetDateTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import se.sundsvall.partyoverview.integration.db.model.SearchIndexQueueEntity;

public interface SearchIndexQueueRepository extends JpaRepository<SearchIndexQueueEntity, String> {

	/**
	 * Marks the customer for indexing. A new row gets version 0. A customer that is already marked gets a higher version
	 * and zero attempts, and keeps its {@code created}, so that it keeps its place in the queue. {@code prioritized} is
	 * set by a prioritized mark and never cleared by a later one.
	 *
	 * @param customerId  the customer's id
	 * @param prioritized whether the mark is prioritized, as when the customer or one of its contact rows is deleted
	 * @param created     the time of the mark, truncated to milliseconds. Used only when the customer is not marked.
	 */
	@Modifying
	@Query(nativeQuery = true, value = """
		insert into search_index_queue (customer_id, version, attempts, prioritized, created)
		values (:customerId, 0, 0, :prioritized, :created)
		on duplicate key update version = version + 1, attempts = 0, prioritized = prioritized or :prioritized""")
	void mark(@Param("customerId") String customerId, @Param("prioritized") boolean prioritized, @Param("created") OffsetDateTime created);
}
