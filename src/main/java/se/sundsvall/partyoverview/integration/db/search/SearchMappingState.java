package se.sundsvall.partyoverview.integration.db.search;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Remembers in this pod that the mapping of the search index could not be updated after the start, so that the health
 * can show it (§6.2). Is thread-safe.
 */
@Component
public class SearchMappingState {

	private final Clock clock;
	private volatile OffsetDateTime updateFailedAt;

	public SearchMappingState(final Clock clock) {
		this.clock = clock;
	}

	/**
	 * Records that the update of the mapping failed now.
	 */
	public void updateFailed() {
		updateFailedAt = OffsetDateTime.now(clock);
	}

	/**
	 * @return when the update of the mapping failed, or empty if it has not failed since the pod started
	 */
	public Optional<OffsetDateTime> updateFailedAt() {
		return Optional.ofNullable(updateFailedAt);
	}
}
