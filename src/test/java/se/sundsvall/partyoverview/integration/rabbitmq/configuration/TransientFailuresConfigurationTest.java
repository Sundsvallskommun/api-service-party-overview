package se.sundsvall.partyoverview.integration.rabbitmq.configuration;

import java.io.EOFException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.ProtocolException;
import java.net.SocketTimeoutException;
import java.util.stream.Stream;
import javax.net.ssl.SSLHandshakeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.dept44.rabbitmq.TransientFailures;
import se.sundsvall.partyoverview.integration.exception.IntegrationOutageException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;

class TransientFailuresConfigurationTest {

	private final TransientFailures transientFailures = new TransientFailuresConfiguration().transientFailures();

	@Test
	void countsAnIntegrationOutageWithoutACauseAsAnOutage() {
		final var outage = new IntegrationOutageException("legalentity answered 429 Too Many Requests");

		assertThat(transientFailures.isOutage(outage)).isTrue();
		assertThat(transientFailures.isTransient(outage)).isTrue();
	}

	@ParameterizedTest
	@MethodSource("outages")
	void countsAnIntegrationOutageWithATimeoutOrAFailedConnectionAsAnOutage(final IOException ioError) {
		assertThat(transientFailures.isOutage(new IntegrationOutageException("citizen did not answer", ioError))).isTrue();
	}

	@ParameterizedTest
	@MethodSource("otherIoErrors")
	void retriesAnIntegrationOutageWithAnotherIoErrorAsAServerError(final IOException ioError) {
		final var failure = new IntegrationOutageException("citizen did not answer", ioError);

		assertThat(transientFailures.isTransient(failure)).isTrue();
		assertThat(transientFailures.isOutage(failure)).isFalse();
	}

	@Test
	void keepsTheStartersSplitForOtherFailures() {
		assertThat(transientFailures.isTransient(new ServerProblem(BAD_GATEWAY, "citizen answered 500 Internal Server Error"))).isTrue();
		assertThat(transientFailures.isOutage(new ServerProblem(BAD_GATEWAY, "citizen answered 500 Internal Server Error"))).isFalse();
		assertThat(transientFailures.isTransient(new ClientProblem(BAD_GATEWAY, "citizen answered 401 Unauthorized"))).isFalse();
		assertThat(transientFailures.isTransient(new IllegalStateException("A bug"))).isFalse();
	}

	private static Stream<IOException> outages() {
		return Stream.of(
			new SocketTimeoutException("Read timed out"),
			new ConnectException("Failed to connect to localhost/127.0.0.1:443"));
	}

	/**
	 * As OkHttp reports them: a body that is cut off, a connection closed before the status line, and a TLS error.
	 */
	private static Stream<IOException> otherIoErrors() {
		return Stream.of(
			new ProtocolException("unexpected end of stream"),
			new EOFException("\\n not found: limit=0 content=…"),
			new SSLHandshakeException("PKIX path building failed"));
	}
}
