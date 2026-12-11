package se.sundsvall.partyoverview.integration.db;

import org.springframework.data.jpa.repository.JpaRepository;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseProfileEntity;

public interface EnterpriseProfileRepository extends JpaRepository<EnterpriseProfileEntity, String> {
}
