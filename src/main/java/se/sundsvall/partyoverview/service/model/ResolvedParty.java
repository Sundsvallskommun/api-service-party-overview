package se.sundsvall.partyoverview.service.model;

import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.integration.db.model.PartyType;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity;

/**
 * A partyId whose party type is known, with the answer that decided it.
 */
public sealed interface ResolvedParty {

	/**
	 * @return the party type
	 */
	PartyType partyType();

	/**
	 * A person that Citizen knows.
	 *
	 * @param citizen Citizen's answer
	 */
	record PrivateParty(Citizen citizen)
		implements
		ResolvedParty {

		@Override
		public PartyType partyType() {
			return PartyType.PRIVATE;
		}
	}

	/**
	 * A company that LegalEntity knows and Citizen does not.
	 *
	 * @param legalEntity LegalEntity's answer
	 */
	record EnterpriseParty(LegalEntity legalEntity)
		implements
		ResolvedParty {

		@Override
		public PartyType partyType() {
			return PartyType.ENTERPRISE;
		}
	}
}
