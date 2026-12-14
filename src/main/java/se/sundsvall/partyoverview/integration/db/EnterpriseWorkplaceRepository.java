package se.sundsvall.partyoverview.integration.db;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceEntity;

public interface EnterpriseWorkplaceRepository extends JpaRepository<EnterpriseWorkplaceEntity, String> {

	/**
	 * Deletes the profile's workplaces with one statement, which runs after the pending changes are written, and the
	 * database's cascade deletes their addresses and SNI codes. Must be called in a transaction.
	 *
	 * @param customerId the id of the customer whose profile it is
	 */
	@Modifying(flushAutomatically = true)
	@Query("delete from EnterpriseWorkplaceEntity w where w.profile.customerId = :customerId")
	void deleteAllByCustomerId(String customerId);

	/**
	 * @param  customerId the id of the customer whose profile it is
	 * @param  pageable   the page and its order
	 * @return            a page of the profile's workplaces
	 */
	Page<EnterpriseWorkplaceEntity> findByProfileCustomerId(String customerId, Pageable pageable);
}
