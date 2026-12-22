package se.sundsvall.partyoverview.integration.db.health;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;

/**
 * DOWN while any person in {@code registry_person} has not been checked within {@code protection.unhealthy-after},
 * whatever the reason, and UP otherwise (§12.3). The time is counted from {@code checked}, and from {@code created} for
 * a person that has never been checked. The details have the number of such persons, but no partyId. It is shown in
 * /actuator/health as protectionRefresh, and is not part of the liveness or readiness groups. If the persons cannot be
 * counted, the status is DOWN.
 */
@Component
public class ProtectionRefreshHealthIndicator extends AbstractHealthIndicator {

	private final RegistryPersonRepository registryPersonRepository;
	private final Duration unhealthyAfter;
	private final Clock clock;

	// Bound by its key rather than through ProtectionProperties, so that integration does not depend on service. The
	// value is validated there.
	public ProtectionRefreshHealthIndicator(final RegistryPersonRepository registryPersonRepository,
		@Value("${protection.unhealthy-after}") final Duration unhealthyAfter, final Clock clock) {
		super("The persons that the nightly check has not checked in time could not be counted");
		this.registryPersonRepository = registryPersonRepository;
		this.unhealthyAfter = unhealthyAfter;
		this.clock = clock;
	}

	@Override
	protected void doHealthCheck(final Health.Builder builder) {
		final var limit = OffsetDateTime.now(clock).minus(unhealthyAfter);
		final var unchecked = registryPersonRepository.countByCheckedBeforeOrCheckedIsNullAndCreatedBefore(limit, limit);
		if (unchecked == 0) {
			builder.up();
		} else {
			builder.down().withDetail("personsNotCheckedInTime", unchecked);
		}
	}
}
