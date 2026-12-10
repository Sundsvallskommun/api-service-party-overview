package se.sundsvall.partyoverview.integration;

import java.io.Serial;

/**
 * Citizen, LegalEntity or their token endpoint did not answer, or answered 408 or 429. The message never holds the
 * request's URL, which has the partyId or the organization number in it. An I/O error, such as a timeout, is the
 * cause, so that dept44's {@code TransientFailures} classifies it. Without a cause, the service's
 * {@code TransientFailures} bean counts the exception as an outage.
 */
public class IntegrationOutageException extends RuntimeException {

	@Serial
	private static final long serialVersionUID = 1L;

	public IntegrationOutageException(final String message, final Throwable cause) {
		super(message, cause);
	}

	public IntegrationOutageException(final String message) {
		super(message);
	}
}
