package se.sundsvall.partyoverview.integration.db;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseProfileEntity;

public interface EnterpriseProfileRepository extends JpaRepository<EnterpriseProfileEntity, String> {

	/**
	 * Tells which of the companies have a profile, without loading the profiles.
	 *
	 * @param  customerIds the companies' ids
	 * @return             the ids of the companies that have a profile
	 */
	List<ProfileOwner> findOwnersByCustomerIdIn(Collection<String> customerIds);

	/**
	 * The company that a profile belongs to.
	 */
	interface ProfileOwner {

		String getCustomerId();
	}
}
