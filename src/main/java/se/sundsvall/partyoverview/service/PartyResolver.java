package se.sundsvall.partyoverview.service;

import java.util.Optional;
import org.springframework.stereotype.Service;
import se.sundsvall.partyoverview.integration.citizen.CitizenIntegration;
import se.sundsvall.partyoverview.integration.legalentity.LegalEntityIntegration;
import se.sundsvall.partyoverview.service.model.ResolvedParty;
import se.sundsvall.partyoverview.service.model.ResolvedParty.EnterpriseParty;
import se.sundsvall.partyoverview.service.model.ResolvedParty.PrivateParty;

/**
 * Decides the party type of a partyId that only the caller knows, such as when a note or a contact person creates the
 * customer. Citizen is asked first, and LegalEntity only when Citizen has no person with the partyId.
 */
@Service
public class PartyResolver {

	private final CitizenIntegration citizenIntegration;
	private final LegalEntityIntegration legalEntityIntegration;

	public PartyResolver(final CitizenIntegration citizenIntegration, final LegalEntityIntegration legalEntityIntegration) {
		this.citizenIntegration = citizenIntegration;
		this.legalEntityIntegration = legalEntityIntegration;
	}

	/**
	 * Is not to be called in a transaction, since it calls Citizen and LegalEntity. A failure from either is thrown as
	 * it is, and never becomes an empty answer, so that a temporary failure is never taken for a partyId that nobody
	 * knows.
	 *
	 * @param  municipalityId the municipality
	 * @param  partyId        the partyId
	 * @return                the party with Citizen's or LegalEntity's answer, or empty when neither knows the partyId
	 */
	public Optional<ResolvedParty> resolve(final String municipalityId, final String partyId) {
		final var citizen = citizenIntegration.getCitizen(municipalityId, partyId);
		if (citizen.isPresent()) {
			return citizen.map(PrivateParty::new);
		}
		return legalEntityIntegration.getLegalEntity(municipalityId, partyId).map(EnterpriseParty::new);
	}
}
