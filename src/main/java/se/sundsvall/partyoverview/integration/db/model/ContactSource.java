package se.sundsvall.partyoverview.integration.db.model;

/**
 * The values of {@code contact.source} for the rows that do not come from a source's messages. No source may have
 * these names.
 */
public final class ContactSource {

	/** A company's officers from LegalEntity. */
	public static final String LEGAL_ENTITY = "LEGAL_ENTITY";

	/** The contact persons added over REST. */
	public static final String REST = "REST";

	private ContactSource() {}
}
