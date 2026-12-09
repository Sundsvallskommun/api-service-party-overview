package se.sundsvall.partyoverview.integration.db.model;

/**
 * The type of an object in a source. An engagement is an {@link #ERRAND}, an {@link #ASSET} or a {@link #CONTRACT}.
 */
public enum ObjectType {
	ERRAND,
	ASSET,
	CONTRACT,
	CUSTOMER,
	CONTACT_SETTING
}
