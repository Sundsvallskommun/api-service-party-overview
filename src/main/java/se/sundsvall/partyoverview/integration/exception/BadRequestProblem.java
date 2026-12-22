package se.sundsvall.partyoverview.integration.exception;

import java.io.Serial;
import se.sundsvall.dept44.exception.ClientProblem;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;

/**
 * Citizen or LegalEntity answered 400. It concerns what the call asked for, so a call that asks for something else may
 * still be answered.
 */
public class BadRequestProblem extends ClientProblem {

	@Serial
	private static final long serialVersionUID = 1L;

	/**
	 * @param detail the integration and its answer, without anything from the request or the response
	 */
	public BadRequestProblem(final String detail) {
		super(BAD_GATEWAY, detail);
	}
}
