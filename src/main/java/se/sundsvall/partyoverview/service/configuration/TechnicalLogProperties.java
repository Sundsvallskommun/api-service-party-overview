package se.sundsvall.partyoverview.service.configuration;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Period;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The deletion of the technical log, bound from {@code technical-log} (§8.2).
 *
 * @param retention       how long a row is kept before the nightly purge deletes it, such as {@code P5Y}
 * @param deleteBatchSize the most rows that each transaction of a deletion deletes
 */
@Validated
@ConfigurationProperties("technical-log")
public record TechnicalLogProperties(@NotNull Period retention, @Positive int deleteBatchSize) {

	/**
	 * A retention that is zero or negative would make the purge delete the whole log.
	 *
	 * @return true if the retention is missing, which {@code @NotNull} rejects, or longer than zero
	 */
	@AssertTrue(message = "The retention must be longer than zero")
	public boolean isRetentionPositive() {
		return retention == null || !retention.isZero() && !retention.isNegative();
	}
}
