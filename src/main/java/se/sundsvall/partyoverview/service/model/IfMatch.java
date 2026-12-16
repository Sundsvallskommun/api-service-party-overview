package se.sundsvall.partyoverview.service.model;

import java.util.Set;

/**
 * The entity tags in an {@code If-Match} header, without quotes and without the weak prefix, so that a strong ETag that
 * a proxy has made weak still matches.
 *
 * @param tags the tags, empty when none could be parsed
 */
public record IfMatch(Set<String> tags) {

	public IfMatch {
		tags = Set.copyOf(tags);
	}

	/**
	 * @param  version the stored version
	 * @return         true if one of the tags is the version
	 */
	public boolean matches(final long version) {
		return tags.contains(Long.toString(version));
	}
}
