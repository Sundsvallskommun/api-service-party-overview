package se.sundsvall.partyoverview.service.model;

import se.sundsvall.partyoverview.integration.db.model.PartyType;

import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;

/**
 * How a customer that did not exist when its write was prepared is created.
 *
 * @param registryPartyId      the person whose protection is fetched from the population register: the customer itself
 *                             for a person, the owner for a sole trader, and null for another company
 * @param registryPartyUnknown true if it could not be told whether a company is a sole trader, or who owns it
 * @param profile              the company's profile, or null for a person and when LegalEntity did not answer
 */
public record NewCustomer(String registryPartyId, boolean registryPartyUnknown, FetchedProfile profile) {

	/**
	 * How a customer that existed when its write was prepared, but was deleted since, is created without answers. A
	 * person points at itself. A company gets {@code registryPartyUnknown}, since it was never checked for being a sole
	 * trader, and the nightly check fills in the rest.
	 *
	 * @param  partyId   the customer's partyId
	 * @param  partyType the customer's party type
	 * @return           the customer to create
	 */
	public static NewCustomer withoutAnswers(final String partyId, final PartyType partyType) {
		return partyType == PRIVATE ? new NewCustomer(partyId, false, null) : new NewCustomer(null, true, null);
	}
}
