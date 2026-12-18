package se.sundsvall.partyoverview.service.search;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The relay and the reindexing of the search index, bound from {@code search} (§12).
 *
 * @param relay   the relay
 * @param reindex the reindexing
 */
@Validated
@ConfigurationProperties("search")
public record SearchProperties(@NotNull @Valid Relay relay, @NotNull @Valid Reindex reindex) {

	/**
	 * @param batchSize      the most rows of the queue that the relay writes in one batch
	 * @param maximumRunTime how long a run of the relay may go on, which must be shorter than its lock
	 */
	public record Relay(@Positive int batchSize, @NotNull @DurationMin(seconds = 1) Duration maximumRunTime) {
	}

	/**
	 * @param lockAtMostFor how long the reindexing holds the lock after its pod has died, and how often its heartbeat
	 *                      must have been written for a running job not to count as interrupted. At least 30 seconds,
	 *                      which {@code KeepAliveLockProvider} requires.
	 */
	public record Reindex(@NotNull @DurationMin(seconds = 30) Duration lockAtMostFor) {
	}
}
