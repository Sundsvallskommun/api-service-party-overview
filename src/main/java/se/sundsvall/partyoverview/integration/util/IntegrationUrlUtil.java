package se.sundsvall.partyoverview.integration.util;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Map;

/**
 * The URLs of Citizen and LegalEntity, from which {@code logbook.excluded.paths} builds the patterns that leave their
 * calls out of the payload log (decision 94). Logbook matches a pattern against the called URL as it writes it: with
 * the scheme, without the scheme's default port, and without the query. A URL written in another way would leave the
 * calls, with partyIds, organization numbers and personal data, in the payload log.
 */
public final class IntegrationUrlUtil {

	private static final Map<String, Integer> DEFAULT_PORTS = Map.of("http", 80, "https", 443);

	private IntegrationUrlUtil() {}

	/**
	 * @param  url                      the URL of Citizen or LegalEntity
	 * @return                          the URL
	 * @throws IllegalArgumentException if the URL is missing, has no {@code http} or {@code https} scheme or no host, has
	 *                                  the scheme's default port, a user, a query or a fragment, or ends with {@code /}
	 */
	public static String requireLogbookForm(final String url) {
		if (url == null) {
			throw new IllegalArgumentException("The URL is missing");
		}
		// Neither the URL nor the parse error, whose message holds it, goes into the failure: its user part can be a password
		final URI uri;
		try {
			uri = new URI(url);
		} catch (final URISyntaxException _) {
			throw new IllegalArgumentException("The URL is not a URL");
		}
		final var defaultPort = uri.getScheme() == null ? null : DEFAULT_PORTS.get(uri.getScheme());
		if (defaultPort == null || uri.getHost() == null || uri.getPort() == defaultPort || uri.getRawUserInfo() != null || uri.getRawQuery() != null
			|| uri.getRawFragment() != null || url.endsWith("/")) {
			throw new IllegalArgumentException("Write the URL with http or https and a host, without the default port, a user, a query, a fragment and a "
				+ "trailing slash, so that logbook.excluded.paths leaves its calls out of the payload log");
		}
		return url;
	}
}
