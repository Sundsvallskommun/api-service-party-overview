package se.sundsvall.partyoverview.integration.db;

import org.springframework.data.jpa.repository.JpaRepository;
import se.sundsvall.partyoverview.integration.db.model.EngagementHistoryEntity;

public interface EngagementHistoryRepository extends JpaRepository<EngagementHistoryEntity, String> {
}
