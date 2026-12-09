package se.sundsvall.partyoverview.integration.db;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.SourceObjectEntity;

import static jakarta.persistence.LockModeType.PESSIMISTIC_WRITE;

public interface SourceObjectRepository extends JpaRepository<SourceObjectEntity, String> {

	/**
	 * Inserts the row in the version register, unless the object already has a row for the source. An existing row is
	 * left unchanged. Either way, the row is locked until the transaction ends.
	 * <p>
	 * The statement runs no {@code @PrePersist}, so the caller sets {@code id} and {@code created}, with
	 * {@code created} truncated to milliseconds. After
	 * {@link #findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdAndSource},
	 * the row is new if it has the id given here.
	 *
	 * @param sourceObject the row as it is created: id, municipality, object type, object id, source, version,
	 *                     {@code deleted} and {@code created}. Other values are not written.
	 */
	@Modifying
	@Query(nativeQuery = true, value = """
		insert into source_object (id, municipality_id, object_type, object_id, source, version, deleted, created)
		values (:#{#sourceObject.id}, :#{#sourceObject.municipalityId}, :#{#sourceObject.objectType?.name()},
			:#{#sourceObject.objectId}, :#{#sourceObject.source}, :#{#sourceObject.version}, :#{#sourceObject.deleted},
			:#{#sourceObject.created})
		on duplicate key update id = id""")
	void insertIfAbsent(@Param("sourceObject") SourceObjectEntity sourceObject);

	/**
	 * Reads the object's row for the source and locks it until the transaction ends ({@code SELECT … FOR UPDATE}).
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
}
