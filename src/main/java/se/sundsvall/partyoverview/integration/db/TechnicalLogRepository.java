package se.sundsvall.partyoverview.integration.db;

import org.springframework.data.jpa.repository.JpaRepository;
import se.sundsvall.partyoverview.integration.db.model.TechnicalLogEntity;

public interface TechnicalLogRepository extends JpaRepository<TechnicalLogEntity, String> {
}
