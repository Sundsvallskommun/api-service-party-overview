package se.sundsvall.partyoverview.integration.exception;

import java.io.Serial;
import se.sundsvall.dept44.exception.ClientProblem;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;

/**
 * Citizen or LegalEntity answered 401 or 403, or the token endpoint gave no token. It concerns the service's access and
 * not what the call asked for, so every other call to the integration is refused too until the access is corrected.
 */
public class AccessRefusedProblem extends ClientProblem {

	@Serial
	private static final long serialVersionUID = 1L;

	/**
	 * @param detail the integration and its answer, without anything from the request or the response
	 */
	public AccessRefusedProblem(final String detail) {
		super(BAD_GATEWAY, detail);
	}
}
