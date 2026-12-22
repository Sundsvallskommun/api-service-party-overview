package se.sundsvall.partyoverview.integration.rabbitmq;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.ShutdownSignalException;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.connection.Connection;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import se.sundsvall.partyoverview.integration.rabbitmq.configuration.SourceProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.boot.health.contributor.Status.DOWN;
import static org.springframework.boot.health.contributor.Status.UP;

@ExtendWith(MockitoExtension.class)
class DeadLetterHealthIndicatorTest {

	private static final String QUEUE = "api-fabriken.party-overview.crm-object";
	private static final String DEAD_LETTER_QUEUE = QUEUE + ".dlq";

	@Mock
	private ConnectionFactory connectionFactoryMock;

	@Mock
	private Connection connectionMock;

	@Mock
	private Channel channelMock;

	private DeadLetterHealthIndicator indicator;

	@BeforeEach
	void setUp() {
		indicator = new DeadLetterHealthIndicator(connectionFactoryMock, new SourceProperties(QUEUE, Set.of("CASE_DATA"), ".dlq"));
	}

	@Test
	void isUpWhenBothQueuesExistAndTheDeadLetterQueueIsEmpty() throws IOException {
		givenTheQueues(Map.of(QUEUE, 7, DEAD_LETTER_QUEUE, 0));

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(UP);
		assertThat(health.getDetails()).isEmpty();
	}

	/**
	 * The publisher connection, which dept44 gives Spring Boot's RabbitTemplate, is blocked during a memory alarm once it
	 * publishes, and the service publishes nothing, so the check would open a connection of its own.
	 */
	@Test
	void checksOnTheListenersConnection() throws IOException {
		givenTheQueues(Map.of(QUEUE, 0, DEAD_LETTER_QUEUE, 0));

		indicator.health();

		verify(connectionFactoryMock, never()).getPublisherConnectionFactory();
	}

	@Test
	void isDownWithTheCountWhenTheDeadLetterQueueHasMessages() throws IOException {
		givenTheQueues(Map.of(QUEUE, 0, DEAD_LETTER_QUEUE, 3));

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(DOWN);
		assertThat(health.getDetails()).containsExactly(Map.entry(DEAD_LETTER_QUEUE, 3));
	}

	/**
	 * The dead letter queue is still checked, in a call of its own, since the missing queue closed the channel.
	 */
	@Test
	void isDownWhenTheQueueIsMissing() throws IOException {
		givenTheQueues(Map.of(DEAD_LETTER_QUEUE, 3));

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(DOWN);
		assertThat(health.getDetails()).containsExactly(Map.entry(QUEUE, "missing"), Map.entry(DEAD_LETTER_QUEUE, 3));
		verify(connectionMock, times(2)).createChannel(false);
	}

	@Test
	void isDownWhenTheDeadLetterQueueIsMissing() throws IOException {
		givenTheQueues(Map.of(QUEUE, 0));

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(DOWN);
		assertThat(health.getDetails()).containsExactly(Map.entry(DEAD_LETTER_QUEUE, "missing"));
	}

	/**
	 * Only a 404 means missing. RabbitAdmin.getQueueInfo would report a refused permission as a missing queue too.
	 */
	@Test
	void isDownWithTheReplyCodeWhenThePassiveDeclarationIsRefused() throws IOException {
		givenTheQueues(Map.of(QUEUE, 0));
		doThrow(channelClose(AMQP.ACCESS_REFUSED)).when(channelMock).queueDeclarePassive(DEAD_LETTER_QUEUE);

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(DOWN);
		assertThat(health.getDetails()).containsExactly(Map.entry(DEAD_LETTER_QUEUE, "reply code 403"));
	}

	@Test
	void isDownWithTheErrorWhenTheBrokerDoesNotAnswer() {
		when(connectionFactoryMock.createConnection()).thenThrow(new AmqpConnectException(new IOException("Connection refused")));

		final var health = indicator.health();

		assertThat(health.getStatus()).isEqualTo(DOWN);
		assertThat(health.getDetails()).containsKey("error");
	}

	/**
	 * A passive declaration that fails closes the channel with the reply code, as the broker does.
	 */
	private void givenTheQueues(final Map<String, Integer> counts) throws IOException {
		when(connectionFactoryMock.createConnection()).thenReturn(connectionMock);
		when(connectionMock.createChannel(anyBoolean())).thenReturn(channelMock);
		when(channelMock.queueDeclarePassive(any())).thenAnswer(invocation -> {
			final String queue = invocation.getArgument(0);
			if (!counts.containsKey(queue)) {
				throw channelClose(AMQP.NOT_FOUND);
			}
			return new AMQP.Queue.DeclareOk.Builder().queue(queue).messageCount(counts.get(queue)).consumerCount(0).build();
		});
	}

	private static IOException channelClose(final int replyCode) {
		final var close = new AMQP.Channel.Close.Builder().replyCode(replyCode).replyText("refused").build();
		return new IOException(new ShutdownSignalException(false, false, close, null));
	}
}
