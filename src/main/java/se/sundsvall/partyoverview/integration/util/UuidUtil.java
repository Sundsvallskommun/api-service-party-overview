package se.sundsvall.partyoverview.integration.util;

import java.util.UUID;

/**
 * The form of a UUID in the message contract: 36 characters with hyphens, in any case (§3.1). The message's
 * {@code message-id} and the UUIDs in its body are checked the same way.
 */
public final class UuidUtil {

	private static final int LENGTH = 36;

	private UuidUtil() {}

	/**
	 * @param  value the value, not null
	 * @return       true when the value is a UUID with 36 characters and hyphens. {@link UUID#fromString} also takes
	 *               shorter forms, such as {@code 1-2-3-4-5}, and Jackson takes a UUID in base64.
	 */
	public static boolean isUuid(final String value) {
		if (value.length() != LENGTH) {
			return false;
		}
		try {
			return UUID.fromString(value).toString().equalsIgnoreCase(value);
		} catch (final IllegalArgumentException _) {
			return false;
		}
	}
}
