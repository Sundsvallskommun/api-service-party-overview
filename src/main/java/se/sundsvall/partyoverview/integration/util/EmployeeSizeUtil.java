package se.sundsvall.partyoverview.integration.util;

import static org.apache.commons.lang3.StringUtils.isBlank;

/**
 * The size class of a workplace's employees, which LegalEntity gives as a code that is a number (§5.5).
 */
public final class EmployeeSizeUtil {

	private static final int UNKNOWN_SIZE = Integer.MIN_VALUE;

	private EmployeeSizeUtil() {}

	/**
	 * @param  employeeSizeCode the size class
	 * @return                  the size class as a number, or {@link Integer#MIN_VALUE}, smaller than every size class,
	 *                          if it is missing or not a number
	 */
	public static int sizeOf(final String employeeSizeCode) {
		if (isBlank(employeeSizeCode)) {
			return UNKNOWN_SIZE;
		}
		try {
			return Integer.parseInt(employeeSizeCode.strip());
		} catch (final NumberFormatException _) {
			return UNKNOWN_SIZE;
		}
	}
}
