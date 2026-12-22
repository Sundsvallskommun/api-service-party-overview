package se.sundsvall.partyoverview.service.search.exception;

import se.sundsvall.partyoverview.service.util.SearchFailureUtil;

/**
 * Writing to the search index failed because of a document: OpenSearch rejected it, or it could not be built (§6.2).
 * <p>
 * The message has the failure's exception types and codes, and the exception has no cause, since the causes' messages
 * can quote values of the documents.
 */
public class SearchIndexRejectedException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	/**
	 * @param description the failure's exception types and codes, as {@link SearchFailureUtil#describe} gives them
	 */
	public SearchIndexRejectedException(final String description) {
		super("A document could not be written to the search index: " + description);
	}
}
