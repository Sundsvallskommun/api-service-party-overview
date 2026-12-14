package se.sundsvall.partyoverview.integration.db;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceSniCodeEntity;

public interface EnterpriseWorkplaceSniCodeRepository extends JpaRepository<EnterpriseWorkplaceSniCodeEntity, String> {

	/**
	 * Reads all the SNI codes of a profile's workplaces, with their workplaces, in one query.
	 *
	 * @param  customerId the id of the customer whose profile it is
	 * @return            the codes, with their workplaces
	 */
	@EntityGraph(attributePaths = "workplace")
	List<EnterpriseWorkplaceSniCodeEntity> findByWorkplaceProfileCustomerId(String customerId);

	/**
	 * Reads the SNI codes of workplaces in one query.
	 *
	 * @param  workplaceIds the workplaces' ids, never empty
	 * @return              the codes, in LegalEntity's order within each workplace
	 */
	List<EnterpriseWorkplaceSniCodeEntity> findByWorkplaceIdInOrderByOrdinalAsc(Collection<String> workplaceIds);
}
