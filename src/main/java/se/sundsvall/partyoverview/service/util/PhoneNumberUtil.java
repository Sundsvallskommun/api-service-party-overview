package se.sundsvall.partyoverview.service.util;

import java.util.regex.Pattern;

/**
 * Phone numbers in the form that the search index compares them in: {@code +46} and {@code 0046} at the start, also
 * with the trunk prefix as in {@code +46 (0)70}, become {@code 0}, and every character other than a digit is removed,
 * so
 * that {@code 070-123 45 67}, {@code +46 70 123 45 67}, {@code +46 (0)70-123 45 67} and {@code 0701234567} are the same
 * number. A Swedish number never starts with 0 after the country code.
 */
public final class PhoneNumberUtil {

	private static final Pattern NOT_DIGIT_OR_PLUS = Pattern.compile("[^\\d+]");
	private static final Pattern COUNTRY_CODE = Pattern.compile("^(\\+|00)460?");
	private static final Pattern NOT_DIGIT = Pattern.compile("\\D");

	private PhoneNumberUtil() {}

	/**
	 * @param  phoneNumber a phone number
	 * @return             the number's digits, with a leading {@code +46} or {@code 0046}, and the trunk prefix after it,
	 *                     as
	 *                     {@code 0}, or empty when it has no digits
	 */
	public static String normalize(final String phoneNumber) {
		final var compact = NOT_DIGIT_OR_PLUS.matcher(phoneNumber).replaceAll("");
		return NOT_DIGIT.matcher(COUNTRY_CODE.matcher(compact).replaceFirst("0")).replaceAll("");
	}
}
