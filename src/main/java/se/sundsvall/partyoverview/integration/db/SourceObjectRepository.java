package se.sundsvall.partyoverview.integration.db;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.SourceObjectEntity;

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
}
