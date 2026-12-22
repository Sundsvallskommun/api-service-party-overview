package se.sundsvall.partyoverview.service.search.exception;

import se.sundsvall.partyoverview.service.util.SearchFailureUtil;

/**
 * Writing to the search index failed because OpenSearch or the database could not be used, not because of a document
 * (§6.2). The same write may succeed later.
 * <p>
 * The message has the failure's exception types and codes, and the exception has no cause, since the causes' messages
 * can quote values of the documents.
 */
public class SearchIndexOutageException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	/**
	 * @param description the failure's exception types and codes, as {@link SearchFailureUtil#describe} gives them
	 */
	public SearchIndexOutageException(final String description) {
		super("The search index could not be written to: " + description);
	}
}
