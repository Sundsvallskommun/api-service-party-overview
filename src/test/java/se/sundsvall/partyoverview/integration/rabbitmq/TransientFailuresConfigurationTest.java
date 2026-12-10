package se.sundsvall.partyoverview.integration.rabbitmq;

import java.io.EOFException;
import java.net.SocketTimeoutException;
import org.junit.jupiter.api.Test;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.dept44.rabbitmq.TransientFailures;
import se.sundsvall.partyoverview.integration.IntegrationOutageException;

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

	@Test
	void leavesAnIntegrationOutageWithAnIoErrorToTheStartersSplit() {
		final var timeout = new IntegrationOutageException("citizen did not answer", new SocketTimeoutException("Read timed out"));
		final var endOfStream = new IntegrationOutageException("citizen did not answer", new EOFException("unexpected end of stream"));

		assertThat(transientFailures.isOutage(timeout)).isTrue();
		assertThat(transientFailures.isOutage(endOfStream)).isFalse();
		assertThat(transientFailures.isTransient(endOfStream)).isTrue();
	}

	@Test
	void keepsTheStartersSplitForOtherFailures() {
		assertThat(transientFailures.isTransient(new ServerProblem(BAD_GATEWAY, "citizen answered 500 Internal Server Error"))).isTrue();
		assertThat(transientFailures.isOutage(new ServerProblem(BAD_GATEWAY, "citizen answered 500 Internal Server Error"))).isFalse();
		assertThat(transientFailures.isTransient(new ClientProblem(BAD_GATEWAY, "citizen answered 401 Unauthorized"))).isFalse();
		assertThat(transientFailures.isTransient(new IllegalStateException("A bug"))).isFalse();
	}
}
