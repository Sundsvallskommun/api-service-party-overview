package se.sundsvall.partyoverview.service.util;

import java.util.regex.Pattern;

/**
 * Makes values from messages safe to put in the log.
 */
public final class LogValueUtil {

	private static final Pattern LINE_BREAKING = Pattern.compile("[\\p{Cc}\\p{Zl}\\p{Zp}]");

	private LogValueUtil() {}

	/**
	 * @param  value a value from a message
	 * @return       the value with every control character and line separator replaced by a space, so that it cannot
	 *               make a line of its own in the log, or null if the value is null
	 */
	public static String loggable(final String value) {
		return value == null ? null : LINE_BREAKING.matcher(value).replaceAll(" ");
	}
}
