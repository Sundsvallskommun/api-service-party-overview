package se.sundsvall.partyoverview.integration.db.model;

import java.util.Set;

/**
 * The type of an address.
 */
public enum AddressType {
	POSTAL_ADDRESS,
	VISITING_ADDRESS,
	INVOICE_ADDRESS,
	POPULATION_REGISTRATION_ADDRESS,
	SEPARATE_ADDRESS;

	/**
	 * The types of a private customer's address from Citizen: a separate address when the person has one, or else the
	 * population registration address. A message never deletes them.
	 */
	public static final Set<AddressType> CITIZEN_TYPES = Set.of(POPULATION_REGISTRATION_ADDRESS, SEPARATE_ADDRESS);
}
