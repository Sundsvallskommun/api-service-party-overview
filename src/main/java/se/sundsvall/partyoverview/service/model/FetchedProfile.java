package se.sundsvall.partyoverview.service.model;

import java.time.OffsetDateTime;
import java.util.List;
import se.sundsvall.partyoverview.integration.legalentity.model.EnterpriseProfile;

/**
 * A company's profile as it was fetched from LegalEntity, with its officers.
 *
 * @param profile  the profile
 * @param officers the officers, with their numbers looked up
 * @param fetched  when the call to LegalEntity started, which decides whether the profile is newer than the stored one
 */
public record FetchedProfile(EnterpriseProfile profile, List<OfficerContact> officers, OffsetDateTime fetched) {

	public FetchedProfile {
		officers = List.copyOf(officers);
	}
}
