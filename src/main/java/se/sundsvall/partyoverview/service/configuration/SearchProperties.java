package se.sundsvall.partyoverview.service.configuration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The customer search, the relay and the reindexing of the search index, bound from {@code search} (§12).
 *
 * @param timeout how long OpenSearch may take to answer a search before it is given up with 504
 * @param relay   the relay
 * @param reindex the reindexing
 */
@Validated
@ConfigurationProperties("search")
public record SearchProperties(@NotNull @DurationMin(millis = 1) Duration timeout, @NotNull @Valid Relay relay, @NotNull @Valid Reindex reindex) {

	/**
	 * @param batchSize        the most rows of the queue that the relay writes in one batch
	 * @param maximumRunTime   how long a run of the relay may go on, which must be shorter than its lock
	 * @param pauseAfterOutage how long a pod skips the runs after commit once a run has stopped because OpenSearch or the
	 *                         database could not be used, so that only the scheduled run tries again until then
	 * @param unhealthyAfter   how long a row that the relay is to write may wait in the queue before the health of the
	 *                         search is RESTRICTED
	 */
	public record Relay(@Positive int batchSize, @NotNull @DurationMin(seconds = 1) Duration maximumRunTime, @NotNull @DurationMin(seconds = 0) Duration pauseAfterOutage,
		@NotNull @DurationMin(minutes = 1) Duration unhealthyAfter) {
	}

	/**
	 * @param lockAtMostFor how long the reindexing holds the lock after its pod has died, and how often its heartbeat
	 *                      must have been written for a running job not to count as interrupted. At least 30 seconds,
	 *                      which {@code KeepAliveLockProvider} requires.
	 */
	public record Reindex(@NotNull @DurationMin(seconds = 30) Duration lockAtMostFor) {
	}
}
