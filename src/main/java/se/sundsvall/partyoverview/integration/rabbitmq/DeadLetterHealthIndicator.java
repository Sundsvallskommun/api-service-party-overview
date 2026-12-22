package se.sundsvall.partyoverview.integration.rabbitmq;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.ShutdownSignalException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.rabbitmq.configuration.SourceProperties;

/**
 * Alerts on the sources' dead letter queue (§12.1): {@code DOWN} when it has messages, and when it or the sources'
 * queue is missing. The details name each such queue, with its number of messages, {@code missing}, or the reply code
 * when the broker refuses the check for another reason, such as a missing permission (403).
 * <p>
 * The direct container retries a missing queue without alerting, and dept44's {@code rabbitListeners} shows a container
 * that retries as {@code UP}, so this indicator is what shows that a queue is missing. Each queue is declared passively
 * in a call of its own, since a queue that is missing closes the channel, and the next call then gets another. A broker
 * that cannot be reached, or that refuses the AMQP user, gives {@code DOWN} with the error.
 * <p>
 * The check runs on the listeners' connection, as dept44's own rabbit health does. Spring Boot's {@code RabbitTemplate}
 * bean publishes on a connection of its own, which the service would open for nothing, and which the broker blocks
 * during a memory or disk alarm once it publishes.
 * <p>
 * The indicator exists only when RabbitMQ is on, read as dept44's starter reads it. {@code @ConditionalOnBean} on the
 * {@code ConnectionFactory} does not work on a component the service scans, since the condition is evaluated before the
 * auto-configuration creates it (§9). It is not part of {@code liveness} or {@code readiness}, so the service keeps
 * taking traffic.
 */
@Component
@ConditionalOnBooleanProperty("dept44.rabbitmq.enabled")
public class DeadLetterHealthIndicator extends AbstractHealthIndicator {

	private static final String MISSING = "missing";

	private final RabbitTemplate rabbitTemplate;
	private final SourceProperties sourceProperties;

	public DeadLetterHealthIndicator(final ConnectionFactory connectionFactory, final SourceProperties sourceProperties) {
		super("The queues could not be checked");
		// Not a bean, so dept44 does not move it to the publisher connection
		this.rabbitTemplate = new RabbitTemplate(connectionFactory);
		this.sourceProperties = sourceProperties;
	}

	@Override
	protected void doHealthCheck(final Health.Builder builder) {
		final var problems = new LinkedHashMap<String, Object>();
		check(sourceProperties.queue(), problems);
		if (problems.isEmpty()) {
			builder.up();
		} else {
			builder.down().withDetails(problems);
		}
	}

	/**
	 * Adds the problems of a queue and its dead letter queue: a queue that is missing or refused, and a dead letter queue
	 * that has messages.
	 */
	private void check(final String queue, final Map<String, Object> problems) {
		messageCount(queue, problems);
		final var deadLetterQueue = queue + sourceProperties.deadLetterSuffix();
		final var deadLetters = messageCount(deadLetterQueue, problems);
		if (deadLetters.isPresent() && deadLetters.getAsInt() > 0) {
			problems.put(deadLetterQueue, deadLetters.getAsInt());
		}
	}

	/**
	 * @return the queue's number of messages, or empty when the broker closed the channel, after adding {@code missing}
	 *         or the reply code to the problems. Anything else, such as a broker that cannot be reached, is thrown.
	 */
	private OptionalInt messageCount(final String queue, final Map<String, Object> problems) {
		try {
			return OptionalInt.of(rabbitTemplate.execute(channel -> channel.queueDeclarePassive(queue).getMessageCount()));
		} catch (final AmqpException e) {
			final int replyCode = channelCloseCode(e).orElseThrow(() -> e);
			problems.put(queue, describe(replyCode));
			return OptionalInt.empty();
		}
	}

	private static String describe(final int replyCode) {
		if (replyCode == AMQP.NOT_FOUND) {
			return MISSING;
		}
		return "reply code " + replyCode;
	}

	private static Optional<Integer> channelCloseCode(final Throwable failure) {
		return ExceptionUtils.getThrowableList(failure).stream()
			.filter(ShutdownSignalException.class::isInstance)
			.map(cause -> ((ShutdownSignalException) cause).getReason())
			.filter(AMQP.Channel.Close.class::isInstance)
			.map(reason -> ((AMQP.Channel.Close) reason).getReplyCode())
			.findFirst();
	}
}
