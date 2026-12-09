package se.sundsvall.partyoverview.integration.db.model;

/**
 * Protection level of a customer or contact person. A level other than {@link #NONE} means that the details must not be
 * disclosed without an assessment. The constants are declared from the lowest to the highest level.
 */
public enum ProtectionLevel {

	/** No protection. */
	NONE,

	/** The protection of a contact person cannot be checked. Never used for a customer. */
	UNVERIFIED,

	/** The population register's status could not be fetched. The party is handled as protected. */
	UNKNOWN,

	/** Secrecy marking: an assessment is required before the details are disclosed. */
	SECRECY_MARKING,

	/** Protected registration: the highest level, where the real address is not in the population register. */
	PROTECTED_REGISTRATION
}
