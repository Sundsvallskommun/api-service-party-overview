package se.sundsvall.partyoverview.integration.db.health;

import java.util.TreeMap;
import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.db.PartyRoleRepository;
import se.sundsvall.partyoverview.integration.db.PartyRoleRepository.SourceRoleCount;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toMap;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.UNCLASSIFIED;

/**
 * RESTRICTED while any party role is unclassified, and UP otherwise. The details have the number of unclassified roles
 * per municipality and source, but not the role codes. It is shown in /actuator/health as unclassifiedRole, and is not
 * part of the liveness or readiness groups.
 * <p>
 * A role can wait for days to be classified. RESTRICTED ranks below DOWN, so a more serious fault in the meantime still
 * changes the status of the service, which is what Spring Boot Admin alerts on. If the roles cannot be read, the status
 * is DOWN.
 */
@Component
public class UnclassifiedRoleHealthIndicator extends AbstractHealthIndicator {

	private static final Status RESTRICTED = new Status("RESTRICTED");

	private final PartyRoleRepository partyRoleRepository;

	public UnclassifiedRoleHealthIndicator(final PartyRoleRepository partyRoleRepository) {
		super("The unclassified party roles could not be read");
		this.partyRoleRepository = partyRoleRepository;
	}

	@Override
	protected void doHealthCheck(final Health.Builder builder) {
		final var counts = partyRoleRepository.countPerMunicipalityAndSource(UNCLASSIFIED);
		if (counts.isEmpty()) {
			builder.up();
		} else {
			builder.status(RESTRICTED).withDetails(counts.stream()
				.collect(groupingBy(SourceRoleCount::getMunicipalityId, TreeMap::new, toMap(SourceRoleCount::getSource, SourceRoleCount::getRoleCount))));
		}
	}
}
