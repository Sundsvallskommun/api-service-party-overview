package se.sundsvall.partyoverview.service.model;

import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;

import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNVERIFIED;

/**
 * Where a contact person's protection comes from: the population register's status of a person, or a fixed level.
 * Never both.
 *
 * @param registryPartyId    the person whose status is fetched from the population register: the contact person itself
 *                           for a person, and the owner for a sole trader, or null
 * @param fallbackProtection the level when there is no such person: {@code NONE} for a company that is not a sole
 *                           trader, and {@code UNVERIFIED} when the protection cannot be checked, or null
 */
public record ContactProtection(String registryPartyId, ProtectionLevel fallbackProtection) {

	/**
	 * @param  registryPartyId the person whose status is fetched from the population register
	 * @return                 the protection of a person, or of a sole trader by its owner
	 */
	public static ContactProtection registry(final String registryPartyId) {
		return new ContactProtection(registryPartyId, null);
	}

	/**
	 * @return the protection of a company that is not a sole trader
	 */
	public static ContactProtection company() {
		return new ContactProtection(null, NONE);
	}

	/**
	 * @return the protection of a contact person whose protection cannot be checked
	 */
	public static ContactProtection unverified() {
		return new ContactProtection(null, UNVERIFIED);
	}
}
