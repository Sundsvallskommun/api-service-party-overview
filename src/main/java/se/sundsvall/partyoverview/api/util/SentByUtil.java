package se.sundsvall.partyoverview.api.util;

import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.support.Identifier;

/**
 * Gives the caller of the current request, taken from the X-Sent-By header. The value is parsed and stored by dept44's
 * IdentifierFilter before the resource is reached; this class only requires that it exists and is at most 255
 * characters long.
 * <p>
 * A resource calls {@link #getCaller()} before it changes anything, so a request without a usable caller is rejected
 * with
 * 400 Bad Request. The problem detail never contains the header value.
 * <p>
 * An endpoint that changes anything also declares the header with {@code @RequestHeader}, with an example in
 * {@code @Parameter}, so that the OpenAPI document shows that it is required, and reads the parsed value with
 * {@link #getCaller()}.
 */
public final class SentByUtil {

	private static final int MAX_LENGTH = 255;

	private SentByUtil() {}

	/**
	 * @return the identifier of the caller of the current request
	 */
	public static Identifier getCaller() {
		final var identifier = Identifier.get();
		if (identifier == null) {
			throw Problem.badRequest("X-Sent-By is missing or cannot be parsed, expected e.g. 'joe01doe; type=adAccount'");
		}
		if (identifier.getValue().length() > MAX_LENGTH) {
			throw Problem.badRequest("X-Sent-By is longer than " + MAX_LENGTH + " characters");
		}
		return identifier;
	}
}
