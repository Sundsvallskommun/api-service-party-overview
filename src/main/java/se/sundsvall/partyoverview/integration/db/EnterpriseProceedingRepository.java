package se.sundsvall.partyoverview.integration.db;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseProceedingEntity;

public interface EnterpriseProceedingRepository extends JpaRepository<EnterpriseProceedingEntity, String> {

	/**
	 * Deletes the profile's proceedings with one statement, which runs after the pending changes are written. Must be
	 * called in a transaction.
	 *
	 * @param customerId the id of the customer whose profile it is
	 */
	@Modifying(flushAutomatically = true)
	@Query("delete from EnterpriseProceedingEntity p where p.profile.customerId = :customerId")
	void deleteAllByCustomerId(String customerId);
}
