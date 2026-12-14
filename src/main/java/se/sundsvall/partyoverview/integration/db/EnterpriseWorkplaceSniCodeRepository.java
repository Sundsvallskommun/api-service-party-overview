package se.sundsvall.partyoverview.integration.db;

import org.springframework.data.jpa.repository.JpaRepository;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceSniCodeEntity;

public interface EnterpriseWorkplaceSniCodeRepository extends JpaRepository<EnterpriseWorkplaceSniCodeEntity, String> {
}
