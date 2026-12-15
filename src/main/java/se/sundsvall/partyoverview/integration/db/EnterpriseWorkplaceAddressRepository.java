package se.sundsvall.partyoverview.integration.db;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceAddressEntity;

public interface EnterpriseWorkplaceAddressRepository extends JpaRepository<EnterpriseWorkplaceAddressEntity, String> {

	/**
	 * Reads the addresses of workplaces in one query.
	 *
	 * @param  workplaceIds the workplaces' ids, never empty
	 * @return              the addresses, by street and then by id
	 */
	List<EnterpriseWorkplaceAddressEntity> findByWorkplaceIdInOrderByAddressStreetAscIdAsc(Collection<String> workplaceIds);
}
