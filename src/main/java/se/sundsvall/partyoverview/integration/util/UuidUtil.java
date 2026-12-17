package se.sundsvall.partyoverview.integration.util;

import java.util.regex.Pattern;

/**
 * The form of a UUID in the message contract: 36 characters with hyphens, in any case (§3.1). The message's
 * {@code message-id}, the UUIDs in its body and the partyId that LegalEntity answers with are checked the same way.
 */
public final class UuidUtil {

	private static final Pattern CANONICAL = Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

	private UuidUtil() {}

	/**
	 * @param  value the value, or null
	 * @return       true when the value is a UUID in its form 8-4-4-4-12 with hexadecimal digits, in any case.
	 *               {@link java.util.UUID#fromString} also takes shorter groups, such as {@code 1-2-3-4-5}, a sign and
	 *               digits outside ASCII, and Jackson takes a UUID in base64.
	 */
	public static boolean isUuid(final String value) {
		return value != null && CANONICAL.matcher(value).matches();
	}
}
