package se.sundsvall.partyoverview.integration.db.model;

import java.util.List;

/**
 * The values of {@code contact.source} for the rows that do not come from a source's messages. No source may have
 * these names.
 */
public final class ContactSource {

	/** A company's officers from LegalEntity. */
	public static final String LEGAL_ENTITY = "LEGAL_ENTITY";

	/** The contact persons added over REST. */
	public static final String REST = "REST";

	/** Both values. */
	public static final List<String> ALL = List.of(LEGAL_ENTITY, REST);

	private ContactSource() {}
}
