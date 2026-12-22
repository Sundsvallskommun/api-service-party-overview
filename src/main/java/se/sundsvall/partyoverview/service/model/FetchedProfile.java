package se.sundsvall.partyoverview.service.model;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import se.sundsvall.partyoverview.integration.legalentity.model.EnterpriseProfile;

import static java.time.temporal.ChronoUnit.MICROS;

/**
 * A company's profile as it was fetched from LegalEntity, with its officers.
 *
 * @param profile  the profile
 * @param officers the officers, with their numbers looked up
 * @param fetched  when the call to LegalEntity started, which decides whether the profile is newer than the stored one.
 *                 It is kept to microseconds, as the column stores it, so that a profile from a call that
 *                 started at the same time as the stored one's is not taken for newer.
 */
public record FetchedProfile(EnterpriseProfile profile, List<OfficerContact> officers, OffsetDateTime fetched) {

	public FetchedProfile {
		officers = List.copyOf(officers);
		fetched = fetched.truncatedTo(MICROS);
	}

	/**
	 * @return the partyIds of the persons in the population register that the officers point at, once per officer
	 */
	public List<String> officerRegistryPartyIds() {
		return officers.stream()
			.map(officer -> officer.protection().registryPartyId())
			.filter(Objects::nonNull)
			.toList();
	}
}
