package se.sundsvall.partyoverview.api;

import java.util.List;

/**
 * The namespace filter of a request, from the query parameter {@code namespace} that can be given several times.
 */
final class NamespaceFilter {

	private NamespaceFilter() {}

	/**
	 * @param  namespaces the values of the parameter, or null when it is missing
	 * @return            the distinct values, or an empty list, which means no filter
	 */
	static List<String> of(final List<String> namespaces) {
		return namespaces == null ? List.of() : namespaces.stream().distinct().toList();
	}
}
