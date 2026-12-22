package se.sundsvall.partyoverview.integration.util;

import feign.FeignException;
import feign.Request;
import feign.Response;
import feign.RetryableException;
import feign.codec.DecodeException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.oauth2.client.ClientAuthorizationException;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.integration.exception.AccessRefusedProblem;
import se.sundsvall.partyoverview.integration.exception.BadRequestProblem;
import se.sundsvall.partyoverview.integration.exception.IntegrationOutageException;
import tools.jackson.core.exc.StreamReadException;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.apache.commons.lang3.exception.ExceptionUtils.getStackTrace;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.REQUEST_TIMEOUT;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@ExtendWith(OutputCaptureExtension.class)
class IntegrationFailureUtilTest {

	private static final String CLIENT_ID = "legalentity";
	private static final String ORGANIZATION_NUMBER = "5563793586";
	private static final Request REQUEST = Request.create(Request.HttpMethod.GET, "http://localhost/legalentity/2281/" + ORGANIZATION_NUMBER + "/guid", Map.of(), null, UTF_8,
		null);

	@ParameterizedTest
	@EnumSource(value = HttpStatus.class, names = {
		"BAD_REQUEST", "UNAUTHORIZED", "NOT_FOUND", "REQUEST_TIMEOUT", "TOO_MANY_REQUESTS"
	})
	void decodesA4xxToAClientProblemWithItsOwnStatus(final HttpStatus status) {
		final var failure = decode(status);

		assertThat(failure).isInstanceOf(ClientProblem.class);
		assertThat(IntegrationFailureUtil.hasStatus(failure, status)).isTrue();
	}

	@ParameterizedTest
	@EnumSource(value = HttpStatus.class, names = {
		"INTERNAL_SERVER_ERROR"
	})
	void decodesA5xxToAServerProblemWithItsOwnStatus(final HttpStatus status) {
		final var failure = decode(status);

		assertThat(failure).isInstanceOf(ServerProblem.class);
		assertThat(IntegrationFailureUtil.hasStatus(failure, status)).isTrue();
	}

	@ParameterizedTest
	@EnumSource(value = HttpStatus.class, names = {
		"UNAUTHORIZED", "FORBIDDEN"
	})
	void translates401And403ToRefusedAccess(final HttpStatus status) {
		final var failure = IntegrationFailureUtil.translate(CLIENT_ID, decode(status));

		assertThat(failure)
			.isInstanceOf(AccessRefusedProblem.class)
			.hasMessage("Bad Gateway: legalentity answered %d %s".formatted(status.value(), status.getReasonPhrase()));
		assertThat(getStackTrace(failure)).doesNotContain(ORGANIZATION_NUMBER);
	}

	@Test
	void translatesAnother4xxToAClientProblem() {
		assertThat(IntegrationFailureUtil.translate(CLIENT_ID, decode(HttpStatus.CONFLICT)))
			.isExactlyInstanceOf(ClientProblem.class)
			.hasMessage("Bad Gateway: legalentity answered 409 Conflict");
	}

	@Test
	void translates400ToABadRequestWithoutTheDetail() {
		final var failure = IntegrationFailureUtil.translate(CLIENT_ID, decode(BAD_REQUEST));

		assertThat(failure).isInstanceOf(BadRequestProblem.class);
		assertThat(((ClientProblem) failure).getStatus()).isEqualTo(BAD_GATEWAY);
		assertThat(failure.getMessage()).isEqualTo("Bad Gateway: legalentity answered 400 Bad Request");
		assertThat(getStackTrace(failure)).doesNotContain(ORGANIZATION_NUMBER);
	}

	@Test
	void translatesA5xxToAServerProblemWithoutTheDetail() {
		final var failure = IntegrationFailureUtil.translate(CLIENT_ID, decode(INTERNAL_SERVER_ERROR));

		assertThat(failure).isInstanceOf(ServerProblem.class);
		assertThat(((ServerProblem) failure).getStatus()).isEqualTo(BAD_GATEWAY);
		assertThat(failure.getMessage()).isEqualTo("Bad Gateway: legalentity answered 500 Internal Server Error");
		assertThat(getStackTrace(failure)).doesNotContain(ORGANIZATION_NUMBER);
	}

	@ParameterizedTest
	@EnumSource(value = HttpStatus.class, names = {
		"REQUEST_TIMEOUT", "TOO_MANY_REQUESTS"
	})
	void translates408And429ToAnOutage(final HttpStatus status) {
		final var failure = IntegrationFailureUtil.translate(CLIENT_ID, decode(status));

		assertThat(failure).isInstanceOf(IntegrationOutageException.class)
			.hasMessage("legalentity answered %d %s".formatted(status.value(), status.getReasonPhrase()))
			.hasNoCause();
		assertThat(getStackTrace(failure)).doesNotContain(ORGANIZATION_NUMBER);
	}

	@Test
	void translatesAnIoErrorToAnOutageWithoutTheUrl() {
		final var timeout = new SocketTimeoutException("Read timed out");
		final var retryable = new RetryableException(-1, "Read timed out executing GET " + REQUEST.url(), REQUEST.httpMethod(), timeout, (Long) null, REQUEST);

		final var failure = IntegrationFailureUtil.translate(CLIENT_ID, retryable);

		assertThat(failure).isInstanceOf(IntegrationOutageException.class)
			.hasMessage("legalentity did not answer")
			.hasCause(timeout);
		assertThat(getStackTrace(failure)).doesNotContain(ORGANIZATION_NUMBER);
	}

	@Test
	void translatesAnIoErrorWhileTheResponseIsReadToAnOutageWithoutTheUrl() {
		final var timeout = new SocketTimeoutException("Read timed out");
		// As the Feign logger reads the body, and as the decoder does when the body is too large to be logged
		final var readByTheLogger = new FeignException(200, "Read timed out reading GET " + REQUEST.url(), REQUEST, timeout) {};
		final var readByTheDecoder = new DecodeException(200, "Error while extracting response", REQUEST, new RestClientException("Error while extracting response", timeout));

		assertThat(List.of(readByTheLogger, readByTheDecoder)).allSatisfy(readError -> {
			final var failure = IntegrationFailureUtil.translate(CLIENT_ID, readError);

			assertThat(failure).isInstanceOf(IntegrationOutageException.class)
				.hasMessage("legalentity did not answer")
				.hasCause(timeout);
			assertThat(getStackTrace(failure)).doesNotContain(ORGANIZATION_NUMBER);
		});
	}

	@Test
	void translatesATokenEndpointThatDoesNotAnswerToAnOutage() {
		final var timeout = new SocketTimeoutException("Read timed out");

		final var failure = IntegrationFailureUtil.translate(CLIENT_ID, tokenFailure(new ResourceAccessException("I/O error on POST request", timeout)));

		assertThat(failure).isInstanceOf(IntegrationOutageException.class)
			.hasMessage("legalentity's token endpoint did not answer")
			.hasCause(timeout);
	}

	@Test
	void translatesATokenEndpointsAnswerByItsStatus() {
		assertThat(IntegrationFailureUtil.translate(CLIENT_ID, tokenFailure(new HttpServerErrorException(SERVICE_UNAVAILABLE))))
			.isInstanceOf(ServerProblem.class)
			.hasMessage("Bad Gateway: legalentity's token endpoint answered 503 Service Unavailable");
		assertThat(IntegrationFailureUtil.translate(CLIENT_ID, tokenFailure(new HttpClientErrorException(UNAUTHORIZED))))
			.isInstanceOf(AccessRefusedProblem.class)
			.hasMessage("Bad Gateway: legalentity's token endpoint answered 401 Unauthorized");
		assertThat(IntegrationFailureUtil.translate(CLIENT_ID, tokenFailure(new HttpClientErrorException(BAD_REQUEST))))
			.isInstanceOf(AccessRefusedProblem.class);
		assertThat(IntegrationFailureUtil.translate(CLIENT_ID, tokenFailure(new HttpClientErrorException(TOO_MANY_REQUESTS))))
			.isInstanceOf(IntegrationOutageException.class);
	}

	@Test
	void translatesATokenEndpointsRefusalToRefusedAccess() {
		final var refusal = new ClientAuthorizationException(new OAuth2Error("invalid_client"), CLIENT_ID);

		assertThat(IntegrationFailureUtil.translate(CLIENT_ID, refusal))
			.isInstanceOf(AccessRefusedProblem.class)
			.hasMessage("Bad Gateway: legalentity's token endpoint gave no token: invalid_client");
	}

	@Test
	void readsTheStatusOfAProblemThatWasRetriedForANewToken() {
		final var problem = new ClientProblem(UNAUTHORIZED, "invalid_token for " + ORGANIZATION_NUMBER);
		final var retryable = new RetryableException(401, problem.getMessage(), REQUEST.httpMethod(), problem, (Long) null, REQUEST);

		assertThat(IntegrationFailureUtil.hasStatus(retryable, UNAUTHORIZED)).isTrue();
		assertThat(IntegrationFailureUtil.hasStatus(retryable, NOT_FOUND)).isFalse();

		final var failure = IntegrationFailureUtil.translate(CLIENT_ID, retryable);

		assertThat(failure).isInstanceOf(AccessRefusedProblem.class).hasMessage("Bad Gateway: legalentity answered 401 Unauthorized");
		assertThat(getStackTrace(failure)).doesNotContain(ORGANIZATION_NUMBER);
	}

	@Test
	void translatesAResponseThatCouldNotBeReadToAServerProblem() {
		final var parseError = new HttpMessageNotReadableException("JSON parse error", new StreamReadException("Unexpected character"), null);
		final var failure = IntegrationFailureUtil.translate(CLIENT_ID, new DecodeException(200, "Could not read " + ORGANIZATION_NUMBER, REQUEST, new RestClientException("Error while extracting response", parseError)));

		assertThat(failure).isInstanceOf(ServerProblem.class).hasMessage("Bad Gateway: legalentity answered with a response that could not be read");
		assertThat(getStackTrace(failure)).doesNotContain(ORGANIZATION_NUMBER);
	}

	@Test
	void translatesAProblemWithAnUnknownStatusToAServerProblem() {
		final var problem = new ThrowableProblem(null, "Unknown", 599, "No company with " + ORGANIZATION_NUMBER, null) {};

		assertThat(problem.getStatus()).isNull();

		assertThat(IntegrationFailureUtil.hasStatus(problem, NOT_FOUND)).isFalse();
		assertThat(IntegrationFailureUtil.translate(CLIENT_ID, problem)).isInstanceOf(ServerProblem.class)
			.hasMessage("Bad Gateway: legalentity answered with an unknown status");
	}

	@Test
	void keepsAnOpenCircuitBreaker() {
		final var circuitBreaker = CircuitBreaker.ofDefaults(CLIENT_ID);
		circuitBreaker.transitionToOpenState();
		final var failure = CallNotPermittedException.createCallNotPermittedException(circuitBreaker);

		assertThat(IntegrationFailureUtil.translate(CLIENT_ID, failure)).isSameAs(failure);
	}

	@Test
	void keepsAnyOtherFailure() {
		final var failure = new IllegalStateException("Something else");

		assertThat(IntegrationFailureUtil.translate(CLIENT_ID, failure)).isSameAs(failure);
		assertThat(IntegrationFailureUtil.hasStatus(failure, SERVICE_UNAVAILABLE)).isFalse();
	}

	@Test
	void tellsNoAnswerFromAFault() {
		final var circuitBreaker = CircuitBreaker.ofDefaults(CLIENT_ID);
		circuitBreaker.transitionToOpenState();

		assertThat(IntegrationFailureUtil.isNoAnswer(new IntegrationOutageException("No answer"))).isTrue();
		assertThat(IntegrationFailureUtil.isNoAnswer(new ServerProblem(BAD_GATEWAY, "5xx"))).isTrue();
		assertThat(IntegrationFailureUtil.isNoAnswer(CallNotPermittedException.createCallNotPermittedException(circuitBreaker))).isTrue();
		assertThat(IntegrationFailureUtil.isNoAnswer(new ClientProblem(UNAUTHORIZED, "401"))).isFalse();
		assertThat(IntegrationFailureUtil.isNoAnswer(new IllegalStateException("Something else"))).isFalse();
	}

	@Test
	void givesTheCaller503WhenTheIntegrationDidNotAnswer() {
		final var problem = IntegrationFailureUtil.toCallerProblem(new IntegrationOutageException("No answer"), "Citizen", "the customer could not be looked up");

		assertThat(problem).isInstanceOfSatisfying(ThrowableProblem.class, answer -> {
			assertThat(answer.getStatus()).isEqualTo(SERVICE_UNAVAILABLE);
			assertThat(answer.getDetail()).isEqualTo("Citizen did not answer, so the customer could not be looked up");
		});
	}

	@Test
	void givesTheCaller502WithoutTheIntegrationsDetailWhenTheIntegrationRefusedTheCall(final CapturedOutput output) {
		final var problem = IntegrationFailureUtil.toCallerProblem(new ClientProblem(UNAUTHORIZED, "Citizen answered 401 Unauthorized"), "Citizen",
			"the customer could not be looked up");

		assertThat(problem).isInstanceOfSatisfying(ThrowableProblem.class, answer -> {
			assertThat(answer.getStatus()).isEqualTo(BAD_GATEWAY);
			assertThat(answer.getDetail()).isEqualTo("Citizen refused the call, so the customer could not be looked up");
		});
		assertThat(output).contains("Citizen refused the call, so the customer could not be looked up: Citizen answered 401 Unauthorized");
	}

	@Test
	void givesTheCallerAnyOtherFailureAsItIs() {
		final var failure = new IllegalStateException("Something else");

		assertThat(IntegrationFailureUtil.toCallerProblem(failure, "Citizen", "the customer could not be looked up")).isSameAs(failure);
	}

	@Test
	void doesNotSeeAStatusInAnIoError() {
		final var retryable = new RetryableException(-1, "Connection refused", REQUEST.httpMethod(), new IOException("Connection refused"), (Long) null, REQUEST);

		assertThat(IntegrationFailureUtil.hasStatus(retryable, REQUEST_TIMEOUT)).isFalse();
		assertThat(IntegrationFailureUtil.hasStatus(retryable, TOO_MANY_REQUESTS)).isFalse();
	}

	/**
	 * A token that could not be fetched, as Spring Security wraps the token endpoint's failure.
	 */
	private static ClientAuthorizationException tokenFailure(final RestClientException cause) {
		final var error = new OAuth2Error("invalid_token_response");
		return new ClientAuthorizationException(error, CLIENT_ID, new OAuth2AuthorizationException(error, cause));
	}

	private static RuntimeException decode(final HttpStatus status) {
		final var response = Response.builder()
			.status(status.value())
			.reason(status.getReasonPhrase())
			.request(REQUEST)
			.headers(Map.of("Content-Type", List.of("application/problem+json")))
			.body("{\"title\":\"%s\",\"status\":%d,\"detail\":\"No company with %s\"}".formatted(status.getReasonPhrase(), status.value(), ORGANIZATION_NUMBER), UTF_8)
			.build();
		return (RuntimeException) IntegrationFailureUtil.errorDecoder(CLIENT_ID).decode("LegalEntityClient#getPartyId(String,String)", response);
	}
}
