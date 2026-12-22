package se.sundsvall.partyoverview.service.configuration;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import java.time.Period;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The nightly check of protected identity, bound from {@code protection} (§5.4, §12).
 *
 * @param batchSize                  the most customers or persons that each transaction of the nightly check reads and
 *                                   writes
 * @param legalEntityNotFoundBackoff how long LegalEntity is not called for a customer after it answered 404
 * @param profileRefreshInterval     how often each company's profile is fetched again while the change queue is not
 *                                   configured, in whole days
 * @param unhealthyAfter             how long a person may go without a check before
 *                                   {@code ProtectionRefreshHealthIndicator} is DOWN
 */
@Validated
@ConfigurationProperties("protection")
public record ProtectionProperties(@Positive int batchSize, @NotNull Period legalEntityNotFoundBackoff, @NotNull Period profileRefreshInterval,
	@NotNull Duration unhealthyAfter) {

	/**
	 * A refetch night is a day number modulo the interval's days, so the interval cannot have months or years.
	 *
	 * @return true if the interval is missing, which {@code @NotNull} rejects, or a whole number of days, at least one
	 */
	@AssertTrue(message = "The profile refresh interval must be a whole number of days, at least one")
	public boolean isProfileRefreshIntervalWholeDays() {
		return profileRefreshInterval == null
			|| profileRefreshInterval.getYears() == 0 && profileRefreshInterval.getMonths() == 0 && profileRefreshInterval.getDays() >= 1;
	}

	/**
	 * @return true if the backoff is missing, which {@code @NotNull} rejects, or not negative
	 */
	@AssertTrue(message = "The backoff after 404 from LegalEntity must not be negative")
	public boolean isLegalEntityNotFoundBackoffNotNegative() {
		return legalEntityNotFoundBackoff == null || !legalEntityNotFoundBackoff.isNegative();
	}

	/**
	 * A limit that is zero or negative would make the alarm go off for every person.
	 *
	 * @return true if the limit is missing, which {@code @NotNull} rejects, or longer than zero
	 */
	@AssertTrue(message = "The limit for the nightly check's alarm must be longer than zero")
	public boolean isUnhealthyAfterPositive() {
		return unhealthyAfter == null || unhealthyAfter.isPositive();
	}

	/**
	 * @return the number of days in {@code profileRefreshInterval}
	 */
	public int profileRefreshDays() {
		return profileRefreshInterval.getDays();
	}
}
