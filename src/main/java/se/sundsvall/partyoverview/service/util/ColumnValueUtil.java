package se.sundsvall.partyoverview.service.util;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CodingErrorAction;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.apache.commons.lang3.StringUtils.stripToNull;

/**
 * Fits values from Citizen and LegalEntity to the columns they are stored in. A value is never cut in the middle of a
 * character, so a character outside the Basic Multilingual Plane, which Java stores as two {@code char}s, is either
 * kept whole or left out.
 */
public final class ColumnValueUtil {

	private ColumnValueUtil() {}

	/**
	 * @param  value     the value, or null
	 * @param  maxLength the column's length in characters
	 * @return           the value trimmed, with at most {@code maxLength} characters, or null when it is empty or blank
	 */
	public static String fit(final String value, final int maxLength) {
		return shorten(stripToNull(value), maxLength);
	}

	/**
	 * @param  value     the value, or null
	 * @param  maxLength the column's length in characters
	 * @return           the value with at most {@code maxLength} characters
	 */
	public static String shorten(final String value, final int maxLength) {
		if (value == null || value.codePointCount(0, value.length()) <= maxLength) {
			return value;
		}
		return value.substring(0, value.offsetByCodePoints(0, maxLength));
	}

	/**
	 * Fits a value to a {@code text} column, whose length is counted in bytes in UTF-8.
	 *
	 * @param  value    the value, or null
	 * @param  maxBytes the column's length in bytes
	 * @return          the value trimmed, with at most {@code maxBytes} bytes in UTF-8, or null when it is empty or blank
	 */
	public static String fitBytes(final String value, final int maxBytes) {
		final var trimmed = stripToNull(value);
		if (trimmed == null || trimmed.getBytes(UTF_8).length <= maxBytes) {
			return trimmed;
		}
		final var encoder = UTF_8.newEncoder()
			.onMalformedInput(CodingErrorAction.IGNORE)
			.onUnmappableCharacter(CodingErrorAction.IGNORE);
		final var bytes = ByteBuffer.allocate(maxBytes);
		final var characters = CharBuffer.wrap(trimmed);
		// The encoder stops before a character that does not fit whole
		encoder.encode(characters, bytes, true);
		return trimmed.substring(0, characters.position());
	}

	/**
	 * @param  address the address
	 * @return         a copy of the address, with each field fitted to its column as {@link #fit} does
	 */
	public static AddressEmbeddable fitAddress(final AddressEmbeddable address) {
		return AddressEmbeddable.create()
			.withAddressType(address.getAddressType())
			.withCareOf(fit(address.getCareOf(), 255))
			.withStreet(fit(address.getStreet(), 255))
			.withPostalCode(fit(address.getPostalCode(), 16))
			.withCity(fit(address.getCity(), 255))
			.withCountry(fit(address.getCountry(), 255));
	}
}
