package se.sundsvall.partyoverview.integration.legalentity.model;

import java.util.List;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.util.LegalIdUtil;

import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;

/**
 * A company from LegalEntity. The organization number is only kept in memory, to recognize a sole trader and to fetch
 * the officers, and is never stored, logged or written by {@link #toString()}.
 *
 * @param partyId            the company's partyId, LegalEntity's id, in lower case
 * @param organizationNumber the organization number, which for a sole trader is the owner's personal identity number
 * @param name               the name
 * @param addresses          the postal address and the visiting address, each when it is not empty
 * @param profile            the company's profile
 */
public record LegalEntity(String partyId, String organizationNumber, String name, List<AddressEmbeddable> addresses, EnterpriseProfile profile) {

	public LegalEntity {
		addresses = List.copyOf(addresses);
	}

	/**
	 * Tells by the organization number whether the company is a sole trader.
	 *
	 * @return {@link Kind#SOLE_TRADER} for a personal identity number with 10 or 12 digits, {@link Kind#COMPANY} for
	 *         another organization number, and {@link Kind#UNKNOWN} when the number is missing, has another format or
	 *         has a wrong check digit
	 */
	public Kind kind() {
		if (!LegalIdUtil.isValid(ENTERPRISE, organizationNumber)) {
			return Kind.UNKNOWN;
		}
		return LegalIdUtil.isPersonalIdentityNumber(organizationNumber) ? Kind.SOLE_TRADER : Kind.COMPANY;
	}

	/**
	 * Whether a company is a sole trader. {@link #UNKNOWN} must not be taken for {@link #COMPANY}, since a sole
	 * trader's owner can be protected.
	 */
	public enum Kind {
		/** The organization number is the owner's personal identity number */
		SOLE_TRADER,
		/** The organization number is not a personal identity number */
		COMPANY,
		/** It cannot be told from the organization number */
		UNKNOWN
	}

	@Override
	public String toString() {
		return "LegalEntity{partyId='" + partyId + "', name='" + name + "', addresses=" + addresses + ", profile=" + profile + '}';
	}
}
