package se.sundsvall.partyoverview.api.model;

/**
 * The OpenAPI descriptions of the protection of a customer or a contact person, the same wherever they occur. An
 * engagement and a workplace have the customer's level.
 */
final class ProtectionDescriptions {

	private static final String LEVELS = """
		A level other than NONE means that the details must not be disclosed without an assessment, \
		which the consumer is responsible for. \
		NONE: no protection is known. \
		UNVERIFIED: only for contact persons, never for a customer. The protection cannot be checked, since the contact person \
		has neither partyId nor legalId, it could not be told whether a company is a sole trader or who owns it, or an officer \
		has a number that is not found or an unknown identity type. The level is not replaced until the source writes the \
		contact person again, or, for an officer, until the company's profile is written again. \
		UNKNOWN: unknown protection status, which is to be handled as protected. The population register's status could not \
		be fetched: Citizen did not answer, has no record of the person or gave a protection flag a value other than J and N, \
		or it could not be told whether a company is a sole trader or who owns it. The nightly check replaces it with the \
		population register's level. \
		SECRECY_MARKING: secrecy marking, in the population register or stated by a source. \
		PROTECTED_REGISTRATION: protected registration, in the population register or stated by a source. The highest level.""";

	static final String PROTECTION_LEVEL = "The protection level. " + LEVELS;

	static final String CUSTOMER_PROTECTION_LEVEL = "The customer's protection level, the same as on the customer, which applies to the customer's details here too. " + LEVELS;

	static final String CLASSIFIED = """
		Citizen's value of classified for the person, as Citizen gave it, trimmed: J when it is set. For a sole trader, the \
		owner's value. Missing when Citizen has not answered or has no record of the person, and for a company that is not a \
		sole trader""";

	static final String PROTECTED_NR = """
		Citizen's value of protectedNR for the person, as Citizen gave it, trimmed: J when it is set. For a sole trader, the \
		owner's value. Missing when Citizen has not answered or has no record of the person, and for a company that is not a \
		sole trader""";

	private ProtectionDescriptions() {}
}
