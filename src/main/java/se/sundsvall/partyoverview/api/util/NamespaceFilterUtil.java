package se.sundsvall.partyoverview.api.util;

import java.util.List;

/**
 * The namespace filter of a request, from the query parameter {@code namespace} that can be given several times.
 */
public final class NamespaceFilterUtil {

	private NamespaceFilterUtil() {}

	/**
	 * @param  namespaces the values of the parameter, or null when it is missing
	 * @return            the distinct values, or an empty list, which means no filter
	 */
	public static List<String> of(final List<String> namespaces) {
		return namespaces == null ? List.of() : namespaces.stream().distinct().toList();
	}
}
