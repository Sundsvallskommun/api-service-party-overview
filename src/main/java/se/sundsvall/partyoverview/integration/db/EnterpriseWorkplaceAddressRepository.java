package se.sundsvall.partyoverview.integration.db;

import org.springframework.data.jpa.repository.JpaRepository;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceAddressEntity;

public interface EnterpriseWorkplaceAddressRepository extends JpaRepository<EnterpriseWorkplaceAddressEntity, String> {
}
