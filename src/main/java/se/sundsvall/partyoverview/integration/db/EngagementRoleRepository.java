package se.sundsvall.partyoverview.integration.db;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import se.sundsvall.partyoverview.integration.db.model.EngagementRoleEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementRoleId;

public interface EngagementRoleRepository extends JpaRepository<EngagementRoleEntity, EngagementRoleId> {

	/**
	 * Deletes the engagement's roles with one statement, which runs after the pending changes are written. The roles can
	 * therefore be written again in the same transaction. Must be called in a transaction.
	 *
	 * @param engagementId the engagement's id
	 */
	@Modifying(flushAutomatically = true)
	@Query("delete from EngagementRoleEntity r where r.id.engagementId = :engagementId")
	void deleteAllByEngagementId(String engagementId);
}
