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
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.SourceObjectEntity;
import se.sundsvall.partyoverview.integration.db.transaction.DeadlockRetry;

import static jakarta.persistence.LockModeType.PESSIMISTIC_WRITE;

public interface SourceObjectRepository extends JpaRepository<SourceObjectEntity, String> {

	/**
	 * Reads the object's row for the source in the version register and locks it until the transaction ends
	 * ({@code SELECT … FOR UPDATE}).
	 * <p>
	 * A row that is missing is created with {@code saveAndFlush}, not {@code save}, so that the insert locks the new row
	 * at once, before the customers are locked. A read of a row that another transaction has just created waits until that
	 * transaction ends, and then finds the row. If both transactions read before either created the row, the second insert
	 * fails on the unique key, and {@link DeadlockRetry} runs the transaction again, which then finds the row.
	 *
	 * @param  municipalityId the municipality
	 * @param  objectType     the object type
	 * @param  objectId       the object's id in the source, or the customer's partyId for {@code CUSTOMER}
	 * @param  source         the source
	 * @return                the locked row, or empty if there is none
	 */
	@Lock(PESSIMISTIC_WRITE)
	Optional<SourceObjectEntity> findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdAndSource(String municipalityId, ObjectType objectType, String objectId,
		String source);

	/**
	 * Reads every source's row for an object in the version register and locks them until the transaction ends
	 * ({@code SELECT … FOR UPDATE}), in the order of the unique key, which ends with the source. A row that is missing is
	 * neither locked nor created.
	 *
	 * @param  municipalityId the municipality
	 * @param  objectType     the object type
	 * @param  objectId       the object's id in the source, or the customer's partyId for {@code CUSTOMER}
	 * @return                the locked rows, ordered by source
	 */
	@Lock(PESSIMISTIC_WRITE)
	List<SourceObjectEntity> findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdOrderBySource(String municipalityId, ObjectType objectType, String objectId);

	/**
	 * @param  municipalityId the municipality
	 * @param  objectType     the object type
	 * @param  objectId       the object's id in the source, or the customer's partyId for {@code CUSTOMER}
	 * @return                true if any source has a row for the object that is not a tombstone
	 */
	boolean existsByMunicipalityIdAndObjectTypeAndObjectIdAndDeletedFalse(String municipalityId, ObjectType objectType, String objectId);

	/**
	 * Counts every source's row for an object in the version register, without locking them or waiting for a row that
	 * another transaction has created but not yet committed.
	 *
	 * @param  municipalityId the municipality
	 * @param  objectType     the object type
	 * @param  objectId       the object's id in the source, or the customer's partyId for {@code CUSTOMER}
	 * @return                the number of committed rows, and of rows that this transaction has written
	 */
	long countByMunicipalityIdAndObjectTypeAndObjectId(String municipalityId, ObjectType objectType, String objectId);

	/**
	 * Reads, without locking them, the ids of the next tombstones of an object type in id order that have been tombstones
	 * since before a point in time: counted from {@code modified}, or from {@code created} for a row that has never been
	 * changed.
	 *
	 * @param  objectType the object type
	 * @param  before     the point in time
	 * @param  afterId    the id that the rows come after, or the empty string from the start
	 * @param  limit      the most rows to read
	 * @return            the rows' ids
	 */
	// JPQL for the parenthesised OR, which a derived query could only state by repeating three of the parameters
	@Query("""
		select s.id from SourceObjectEntity s
		where s.objectType = :objectType and s.deleted = true and s.id > :afterId
		and (s.modified < :before or (s.modified is null and s.created < :before))
		order by s.id""")
	List<String> findTombstoneIdsAfter(ObjectType objectType, OffsetDateTime before, String afterId, Limit limit);

	/**
	 * Deletes the rows among the ids that are still tombstones since before a point in time when the statement runs, as
	 * {@link #findTombstoneIdsAfter} selects them, with one statement. Must be called in a transaction.
	 *
	 * @param  ids    the rows' ids
	 * @param  before the point in time
	 * @return        the number of rows deleted
	 */
	@Modifying
	@Query("""
		delete from SourceObjectEntity s
		where s.id in :ids and s.deleted = true
		and (s.modified < :before or (s.modified is null and s.created < :before))""")
	int deleteTombstonesByIdIn(Collection<String> ids, OffsetDateTime before);
}
