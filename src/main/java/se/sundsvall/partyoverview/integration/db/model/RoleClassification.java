package se.sundsvall.partyoverview.integration.db.model;

/**
 * The classification of a source's role code. {@link #UNCLASSIFIED} is a role that the message flow has saved because
 * it was missing, and it counts as missing.
 */
public enum RoleClassification {
	CUSTOMER,
	CONTACT_PERSON,
	IGNORED,
	UNCLASSIFIED
}
