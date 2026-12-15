package se.sundsvall.partyoverview.integration.db;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import se.sundsvall.partyoverview.integration.db.model.EngagementHistoryEntity;

public interface EngagementHistoryRepository extends JpaRepository<EngagementHistoryEntity, String> {

	/**
	 * Reads a page of the engagement's history through {@code idx_engagement_history_engagement_id_occurred}.
	 *
	 * @param  engagementId the engagement's id
	 * @param  pageable     the page and its order
	 * @return              the page
	 */
	Page<EngagementHistoryEntity> findByEngagementId(String engagementId, Pageable pageable);
}
