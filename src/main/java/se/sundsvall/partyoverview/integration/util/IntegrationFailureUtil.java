package se.sundsvall.partyoverview.integration.util;

import feign.FeignException;
import feign.RetryableException;
import feign.codec.ErrorDecoder;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.web.client.RestClientResponseException;
import se.sundsvall.dept44.configuration.feign.decoder.ProblemErrorDecoder;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.integration.exception.AccessRefusedProblem;
import se.sundsvall.partyoverview.integration.exception.BadRequestProblem;
import se.sundsvall.partyoverview.integration.exception.IntegrationOutageException;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.REQUEST_TIMEOUT;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

/**
 * The failures of the Feign clients for Citizen and LegalEntity, as the integrations throw them. Their messages hold
 * neither the request's URL, which has a partyId or an organization number in it, nor anything from the response,
 * whose detail may hold a legalId.
 */
public final class IntegrationFailureUtil {

	private static final Logger LOG = LoggerFactory.getLogger(IntegrationFailureUtil.class);

	/**
	 * Every error status keeps its own code in the decoded problem, so that the integrations can tell them apart. A
	 * 4xx is still a {@link ClientProblem}, and a 5xx a {@link ServerProblem}.
	 */
	private static final List<Integer> ERROR_STATUSES = Arrays.stream(HttpStatus.values())
		.filter(HttpStatus::isError)
		.map(HttpStatus::value)
		.distinct()
		.toList();

	private IntegrationFailureUtil() {}

	/**
	 * @param  clientId the client's id, which starts the problems' messages
	 * @return          dept44's error decoder, with every error status kept
	 */
	public static ErrorDecoder errorDecoder(final String clientId) {
		return new ProblemErrorDecoder(clientId, ERROR_STATUSES);
	}

	/**
	 * @param  failure a failure from a Feign client
	 * @param  status  a status
	 * @return         true if the failure is an answer with the status, also after a retry for a new token
	 */
	public static boolean hasStatus(final RuntimeException failure, final HttpStatus status) {
		return problemOf(failure) instanceof final ThrowableProblem problem && problem.getStatus() == status;
	}

	/**
	 * Tells a failure where the integration gave no usable answer from one that is a fault, such as a missing permission.
	 *
	 * @param  failure the failure that a method of an integration threw
	 * @return         true for an {@link IntegrationOutageException}, a {@link ServerProblem} and an open circuit
	 *                 breaker, false for a {@link ClientProblem} and any other failure
	 */
	public static boolean isNoAnswer(final RuntimeException failure) {
		return failure instanceof IntegrationOutageException || failure instanceof ServerProblem || failure instanceof CallNotPermittedException;
	}

	/**
	 * Gives the problem for a failed call that a REST answer depends on: 503 when the integration did not answer, and 502
	 * when it refused the call, such as for a missing permission. The integration's own detail of a refusal is meant for
	 * the operators, so it is logged and the problem gets a detail of its own.
	 *
	 * @param  failure     the failure that a method of the integration threw
	 * @param  integration the integration's name
	 * @param  consequence what could not be done, which ends the problem's detail
	 * @return             the problem, or the failure as it is when the integration neither failed to answer nor refused
	 */
	public static RuntimeException toCallerProblem(final RuntimeException failure, final String integration, final String consequence) {
		if (isNoAnswer(failure)) {
			return Problem.valueOf(SERVICE_UNAVAILABLE, "%s did not answer, so %s".formatted(integration, consequence));
		}
		if (failure instanceof final ClientProblem refusal) {
			final var detail = "%s refused the call, so %s".formatted(integration, consequence);
			LOG.error("{}: {}", detail, refusal.getDetail());
			return Problem.valueOf(BAD_GATEWAY, detail);
		}
		return failure;
	}

	/**
	 * Translates a failure from a Feign client:
	 * <ul>
	 * <li>An I/O error, such as a timeout, also one while the response is read, becomes an
	 * {@link IntegrationOutageException} with the I/O error as the cause. 408 and 429 become one without a cause.</li>
	 * <li>401 and 403 become an {@link AccessRefusedProblem}, 400 a {@link BadRequestProblem}, another 4xx a
	 * {@link ClientProblem}, and a 5xx, or a response that cannot be read, a {@link ServerProblem}, all with the status
	 * 502 and the original status in the detail.</li>
	 * <li>A token that cannot be fetched is translated by the token endpoint's answer in the same way, but every 4xx
	 * except 408 and 429, and an OAuth 2.0 error without a status, becomes an {@link AccessRefusedProblem}.</li>
	 * <li>An open circuit breaker, and any other failure, are returned as they are.</li>
	 * </ul>
	 *
	 * @param  clientId the client's id, which starts the message
	 * @param  failure  the failure
	 * @return          the failure to throw
	 */
	public static RuntimeException translate(final String clientId, final RuntimeException failure) {
		if (failure instanceof CallNotPermittedException) {
			return failure;
		}
		if (problemOf(failure) instanceof final ThrowableProblem problem) {
			final var status = problem.getStatus();
			if (status == UNAUTHORIZED || status == FORBIDDEN) {
				return new AccessRefusedProblem(answered(clientId, status));
			}
			return status == BAD_REQUEST ? new BadRequestProblem(answered(clientId, status)) : fromStatus(clientId, status);
		}
		if (failure instanceof final RetryableException retryable) {
			// The retryable exception's own message has the URL, so only its cause is kept
			return noAnswer(clientId, retryable.getCause());
		}
		if (failure instanceof FeignException) {
			// The connection failed while the body was read, after the status had come. Jackson's own errors are no
			// IOException.
			final var ioError = ExceptionUtils.throwableOfType(failure, IOException.class);
			return ioError != null
				? noAnswer(clientId, ioError)
				: new ServerProblem(BAD_GATEWAY, clientId + " answered with a response that could not be read");
		}
		if (failure instanceof final OAuth2AuthorizationException tokenFailure) {
			return fromTokenFailure(clientId + "'s token endpoint", tokenFailure);
		}
		return failure;
	}

	private static RuntimeException fromStatus(final String source, final HttpStatus status) {
		if (status == null) {
			return new ServerProblem(BAD_GATEWAY, source + " answered with an unknown status");
		}
		final var message = answered(source, status);
		if (status == REQUEST_TIMEOUT || status == TOO_MANY_REQUESTS) {
			return new IntegrationOutageException(message);
		}
		return status.is4xxClientError() ? new ClientProblem(BAD_GATEWAY, message) : new ServerProblem(BAD_GATEWAY, message);
	}

	private static String answered(final String source, final HttpStatus status) {
		return "%s answered %d %s".formatted(source, status.value(), status.getReasonPhrase());
	}

	/**
	 * The token is fetched by Spring Security before the call is sent, so its failure is no Feign exception. The token
	 * endpoint's answer, or the I/O error, is in the cause chain. Their messages hold only the token endpoint's URL.
	 */
	private static RuntimeException fromTokenFailure(final String tokenEndpoint, final OAuth2AuthorizationException failure) {
		final var ioError = ExceptionUtils.throwableOfType(failure, IOException.class);
		if (ioError != null) {
			return noAnswer(tokenEndpoint, ioError);
		}
		final var answer = ExceptionUtils.throwableOfType(failure, RestClientResponseException.class);
		if (answer != null) {
			final var translated = fromStatus(tokenEndpoint, HttpStatus.resolve(answer.getStatusCode().value()));
			return translated instanceof final ClientProblem refusal ? new AccessRefusedProblem(refusal.getDetail()) : translated;
		}
		return new AccessRefusedProblem("%s gave no token: %s".formatted(tokenEndpoint, failure.getError().getErrorCode()));
	}

	private static IntegrationOutageException noAnswer(final String source, final Throwable cause) {
		return new IntegrationOutageException(source + " did not answer", cause);
	}

	/**
	 * A 401 that is retried with a new token, and answered with 401 again, is a {@link RetryableException} with the
	 * problem as its cause.
	 */
	private static Throwable problemOf(final RuntimeException failure) {
		return failure instanceof RetryableException && failure.getCause() instanceof final ThrowableProblem problem ? problem : failure;
	}
}
