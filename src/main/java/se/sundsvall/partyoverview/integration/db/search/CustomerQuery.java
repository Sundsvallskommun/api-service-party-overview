package se.sundsvall.partyoverview.integration.db.search;

import java.time.Duration;
import java.util.List;
import org.springframework.data.domain.Sort.Direction;
import se.sundsvall.partyoverview.integration.db.model.PartyType;

/**
 * A free-text search for a municipality's customers in the search index (§6.2).
 *
 * @param municipalityId the municipality whose customers are searched
 * @param partyType      the kind of party, or null for both
 * @param text           the query, without surrounding white space
 * @param namespaces     the namespaces whose fields are searched besides the global ones, or empty for every namespace
 * @param phone          whether the phone fields are searched too
 * @param reference      whether the reference fields are searched too
 * @param order          the order of the hits
 * @param timeout        how long OpenSearch may take to answer
 */
public record CustomerQuery(String municipalityId, PartyType partyType, String text, List<String> namespaces, boolean phone, boolean reference, List<Order> order,
	Duration timeout) {

	/**
	 * A key that the hits are sorted by.
	 */
	public enum SortKey {
		/** How well the customer matches the query. */
		RELEVANCE,
		/** The name, lowercased and with å, ä and ö after z. */
		NAME,
		/** The customer's id. */
		ID
	}

	/**
	 * @param key       the key
	 * @param direction the direction
	 */
	public record Order(SortKey key, Direction direction) {
	}
}
