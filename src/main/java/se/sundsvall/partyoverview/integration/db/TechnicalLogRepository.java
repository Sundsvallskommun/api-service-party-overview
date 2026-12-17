package se.sundsvall.partyoverview.integration.db;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import se.sundsvall.partyoverview.integration.db.model.TechnicalLogEntity;

public interface TechnicalLogRepository extends JpaRepository<TechnicalLogEntity, String> {

	/**
	 * Reads a page of a party's rows through {@code idx_technical_log_municipality_id_party_id_created}.
	 *
	 * @param  municipalityId the municipality
	 * @param  partyId        the party's partyId
	 * @param  pageable       the page and its order
	 * @return                the page
	 */
	Page<TechnicalLogEntity> findByMunicipalityIdAndPartyId(String municipalityId, String partyId, Pageable pageable);

	/**
	 * Reads the ids of at most {@code limit} rows that were created before a point in time, in every municipality,
	 * through {@code idx_technical_log_created}.
	 *
	 * @param  createdBefore the point in time
	 * @param  limit         the most ids to read
	 * @return               the ids, in no particular order
	 */
	List<TechnicalLogId> findIdsByCreatedBefore(OffsetDateTime createdBefore, Limit limit);

	/**
	 * Reads the ids of at most {@code limit} of a municipality's rows that were created before a point in time, through
	 * {@code idx_technical_log_municipality_id_created}, so that each batch starts at the oldest row left.
	 *
	 * @param  municipalityId the municipality
	 * @param  createdBefore  the point in time
	 * @param  limit          the most ids to read
	 * @return                the ids, in no particular order
	 */
	List<TechnicalLogId> findIdsByMunicipalityIdAndCreatedBefore(String municipalityId, OffsetDateTime createdBefore, Limit limit);

	/**
	 * Reads the ids of at most {@code limit} of a party's rows.
	 *
	 * @param  municipalityId the municipality
	 * @param  partyId        the party's partyId
	 * @param  limit          the most ids to read
	 * @return                the ids, in no particular order
	 */
	List<TechnicalLogId> findIdsByMunicipalityIdAndPartyId(String municipalityId, String partyId, Limit limit);

	/**
	 * Reads the ids of at most {@code limit} of a party's rows that were created before a point in time.
	 *
	 * @param  municipalityId the municipality
	 * @param  partyId        the party's partyId
	 * @param  createdBefore  the point in time
	 * @param  limit          the most ids to read
	 * @return                the ids, in no particular order
	 */
	List<TechnicalLogId> findIdsByMunicipalityIdAndPartyIdAndCreatedBefore(String municipalityId, String partyId, OffsetDateTime createdBefore, Limit limit);

	/**
	 * Deletes rows with one statement. Must be called in a transaction.
	 *
	 * @param  ids the rows' ids
	 * @return     the number of rows deleted, which is lower than the number of ids when another transaction has
	 *             deleted some of them
	 */
	@Modifying
	@Query("delete from TechnicalLogEntity t where t.id in :ids")
	int deleteAllByIdIn(Collection<String> ids);

	/**
	 * The id of a row.
	 */
	interface TechnicalLogId {

		String getId();
	}
}
