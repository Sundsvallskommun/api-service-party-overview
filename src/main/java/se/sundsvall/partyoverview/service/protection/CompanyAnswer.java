package se.sundsvall.partyoverview.service.protection;

import java.time.OffsetDateTime;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity;
import se.sundsvall.partyoverview.service.model.FetchedProfile;
import se.sundsvall.partyoverview.service.model.LockKey;
import se.sundsvall.partyoverview.service.model.NewCustomer;

/**
 * What the nightly check looked up in LegalEntity, and in Citizen for a sole trader's owner, for a company customer.
 *
 * @param key         the customer
 * @param called      when the call to LegalEntity started
 * @param legalEntity LegalEntity's answer, or null when LegalEntity does not know the company
 * @param ownership   the owner that was looked up again for a customer with {@code registry_party_unknown}, or null
 *                    when the customer did not need it
 * @param profile     the profile with the officers, or null when it was not fetched or could not be
 */
record CompanyAnswer(LockKey key, OffsetDateTime called, LegalEntity legalEntity, NewCustomer ownership, FetchedProfile profile) {

	/**
	 * @param  key    the customer
	 * @param  called when the call to LegalEntity started
	 * @return        the answer for a company that LegalEntity does not know
	 */
	static CompanyAnswer notFound(final LockKey key, final OffsetDateTime called) {
		return new CompanyAnswer(key, called, null, null, null);
	}

	/**
	 * @return true if LegalEntity does not know the company
	 */
	boolean isNotFound() {
		return legalEntity == null;
	}
}
