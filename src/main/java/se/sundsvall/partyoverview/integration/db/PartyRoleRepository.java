package se.sundsvall.partyoverview.integration.db;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import se.sundsvall.partyoverview.integration.db.model.PartyRoleEntity;
import se.sundsvall.partyoverview.integration.db.model.RoleClassification;

public interface PartyRoleRepository extends JpaRepository<PartyRoleEntity, String> {

	/**
	 * Reads the municipality's roles in the order of the unique key: by source, then by namespace with the roles without
	 * namespace first, and then by role regardless of case.
	 *
	 * @param  municipalityId the municipality
	 * @return                the roles of every source, also the unclassified ones
	 */
	List<PartyRoleEntity> findByMunicipalityIdOrderBySourceAscNamespaceKeyAscRoleKeyAsc(String municipalityId);

	/**
	 * Deletes the source's roles in the municipality with one statement, which runs at once. The same roles can therefore
	 * be created again in the same transaction. Must be called in a transaction.
	 *
	 * @param municipalityId the municipality
	 * @param source         the source
	 */
	@Modifying(flushAutomatically = true)
	@Query("delete from PartyRoleEntity r where r.municipalityId = :municipalityId and r.source = :source")
	void deleteAllByMunicipalityIdAndSource(String municipalityId, String source);

	/**
	 * Counts the roles that have the classification, in every municipality.
	 *
	 * @param  classification the classification
	 * @return                one count per municipality and source that has such roles, sorted by both
	 */
	@Query("""
		select r.municipalityId as municipalityId, r.source as source, count(r) as roleCount
		from PartyRoleEntity r
		where r.classification = :classification
		group by r.municipalityId, r.source
		order by r.municipalityId, r.source
		""")
	List<SourceRoleCount> countPerMunicipalityAndSource(RoleClassification classification);

	/**
	 * The number of roles of a source in a municipality.
	 */
	interface SourceRoleCount {

		String getMunicipalityId();

		String getSource();

		long getRoleCount();
	}
}
