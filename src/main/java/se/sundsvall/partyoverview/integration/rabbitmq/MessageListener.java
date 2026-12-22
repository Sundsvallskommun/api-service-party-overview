package se.sundsvall.partyoverview.integration.rabbitmq;

import generated.se.sundsvall.partyoverview.ObjectMessage;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.RabbitListenerConfigurer;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerEndpoint;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistrar;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.rabbitmq.configuration.SourceProperties;
import se.sundsvall.partyoverview.service.message.MessageService;

import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;
import static se.sundsvall.partyoverview.integration.util.UuidUtil.isUuid;

/**
 * Listens to the sources' queue and applies each message with {@link MessageService} (§3.3).
 * <p>
 * The endpoint is a {@link SimpleRabbitListenerEndpoint}, registered in Spring's listener registry so that it gets
 * dept44's log line, request id and retry. Its listener gets the raw message: a {@code MethodRabbitListenerEndpoint}
 * would convert the body before the source is checked, and dead-letter a body it cannot read. When RabbitMQ is off,
 * dept44's starter leaves Spring Boot's RabbitMQ auto-configuration out, {@code @EnableRabbit} with it, and this
 * configurer is never called.
 * <p>
 * The message is checked in the order of §3.1:
 * <ol>
 * <li>Without {@code cloudEvents:source}, or with a blank one, it is dead-lettered.</li>
 * <li>From a source that is not in {@code integration.sources} it is acknowledged without being applied, without
 * checking the other headers or reading the body (decision 116). The source's name is logged at WARN the first time
 * after start, for at most {@value #UNKNOWN_SOURCES_LOGGED} sources.</li>
 * <li>Without {@code message-id} or another required header, or with a header that breaks §3.1, it is
 * dead-lettered.</li>
 * <li>The body is read strictly, and {@code cloudEvents:type} must be its object type and operation.</li>
 * </ol>
 * A message is dead-lettered by throwing {@link AmqpRejectAndDontRequeueException}, which names the header but not its
 * value. The routing key, {@code cloudEvents:time} and {@code cloudEvents:subject} are not checked (decision 80).
 */
@Component
public class MessageListener implements RabbitListenerConfigurer {

	static final int UNKNOWN_SOURCES_LOGGED = 100;

	private static final Logger LOG = LoggerFactory.getLogger(MessageListener.class);

	private static final String ENDPOINT_ID = "sources";
	private static final String SOURCE = "cloudEvents:source";
	private static final String SPECVERSION = "cloudEvents:specversion";
	private static final String ID = "cloudEvents:id";
	private static final String TYPE = "cloudEvents:type";
	private static final String SPECVERSION_1_0 = "1.0";
	private static final List<String> REQUIRED_HEADERS = List.of(SPECVERSION, ID, TYPE);

	private final SourceProperties sourceProperties;
	private final MessageBodyReader messageBodyReader;
	private final MessageService messageService;

	/**
	 * The unknown sources logged since start, as they were logged. Guarded by {@code this}.
	 */
	private final Set<String> loggedUnknownSources = new HashSet<>();

	public MessageListener(final SourceProperties sourceProperties, final MessageBodyReader messageBodyReader, final MessageService messageService) {
		this.sourceProperties = sourceProperties;
		this.messageBodyReader = messageBodyReader;
		this.messageService = messageService;
	}

	@Override
	public void configureRabbitListeners(final RabbitListenerEndpointRegistrar registrar) {
		final var endpoint = new SimpleRabbitListenerEndpoint();
		endpoint.setId(ENDPOINT_ID);
		endpoint.setQueueNames(sourceProperties.queue());
		endpoint.setMessageListener(this::onMessage);
		registrar.registerEndpoint(endpoint);
	}

	/**
	 * Checks the message and applies it, or skips it when its source is not configured.
	 *
	 * @param  message                           the raw message
	 * @throws AmqpRejectAndDontRequeueException if the message breaks §3.1, so that it is dead-lettered at once
	 */
	public void onMessage(final Message message) {
		final var properties = message.getMessageProperties();
		final var sourceHeader = properties.getHeader(SOURCE);
		// A blank source counts as missing, so that a publisher whose source name resolved to nothing is caught
		if (sourceHeader == null || sourceHeader instanceof final String text && text.isBlank()) {
			throw lacks("the header " + SOURCE);
		}
		if (!(sourceHeader instanceof final String source) || !sourceProperties.sources().contains(source)) {
			logUnknownSource(sourceHeader);
			return;
		}

		final var messageId = checkHeaders(properties);
		final var body = messageBodyReader.read(message.getBody());
		checkCloudEventsType(properties, body);
		messageService.handle(source, messageId, body);
	}

	/**
	 * Checks that {@code cloudEvents:type} is the body's object type and operation, in lower case with a dot between.
	 */
	private static void checkCloudEventsType(final MessageProperties properties, final ObjectMessage body) {
		if (body.getObjectType() == null || body.getOperation() == null) {
			throw new AmqpRejectAndDontRequeueException("The body lacks objectType or operation");
		}
		if (!typeOfCloudEvent(body.getObjectType().value(), body.getOperation().value()).equals(properties.getHeader(TYPE))) {
			throw new AmqpRejectAndDontRequeueException("The header " + TYPE + " is not the body's objectType and operation");
		}
	}

	/**
	 * @return the message-id, once every required header is there and follows §3.1
	 */
	private static String checkHeaders(final MessageProperties properties) {
		final var messageId = properties.getMessageId();
		if (messageId == null) {
			throw lacks("the property message-id");
		}
		for (final var header : REQUIRED_HEADERS) {
			if (properties.getHeader(header) == null) {
				throw lacks("the header " + header);
			}
		}
		if (!isUuid(messageId)) {
			throw new AmqpRejectAndDontRequeueException("The message-id is not a UUID");
		}
		if (!messageId.equals(properties.getHeader(ID))) {
			throw new AmqpRejectAndDontRequeueException("The header " + ID + " is not the message-id");
		}
		if (!SPECVERSION_1_0.equals(properties.getHeader(SPECVERSION))) {
			throw new AmqpRejectAndDontRequeueException("The header " + SPECVERSION + " is not " + SPECVERSION_1_0);
		}
		return messageId;
	}

	private static String typeOfCloudEvent(final String objectType, final String operation) {
		return objectType.toLowerCase(Locale.ROOT) + "." + operation.toLowerCase(Locale.ROOT);
	}

	private static AmqpRejectAndDontRequeueException lacks(final String what) {
		return new AmqpRejectAndDontRequeueException("The message lacks " + what);
	}

	/**
	 * @return the source's name as it is logged: sanitized with dept44's {@code sanitizeForLogging}, on one line, and cut
	 *         to {@value SourceProperties#SOURCE_NAME_LENGTH} characters, the longest a source name may be. A header that
	 *         is not a string is named by its type.
	 */
	private static String nameOf(final Object sourceHeader) {
		final String name;
		if (sourceHeader instanceof final String string) {
			name = sanitizeForLogging(string);
		} else {
			name = "<" + sourceHeader.getClass().getSimpleName() + ">";
		}
		if (name.length() > SourceProperties.SOURCE_NAME_LENGTH) {
			return name.substring(0, SourceProperties.SOURCE_NAME_LENGTH);
		}
		return name;
	}

	/**
	 * Logs an unknown source the first time after start. The set of logged sources is capped, since the header is the
	 * producer's and CloudEvents allows a source per object.
	 */
	private synchronized void logUnknownSource(final Object sourceHeader) {
		final var name = nameOf(sourceHeader);
		if (loggedUnknownSources.size() >= UNKNOWN_SOURCES_LOGGED || !loggedUnknownSources.add(name)) {
			return;
		}
		if (sourceHeader instanceof final String string && !string.equals(name)) {
			// Otherwise a configured name with a stray character, such as a zero-width space, logs as the name itself
			LOG.warn("Skipped a message from the source '{}', which is not in integration.sources: the header has other characters, left out or cut here. "
				+ "Its later messages are skipped without another WARN", name);
		} else {
			LOG.warn("Skipped a message from the source '{}', which is not in integration.sources. Its later messages are skipped without another WARN", name);
		}
		if (loggedUnknownSources.size() == UNKNOWN_SOURCES_LOGGED) {
			LOG.warn("{} sources that are not in integration.sources have been logged since start. The messages of any other such source are skipped without a WARN until the service restarts",
				UNKNOWN_SOURCES_LOGGED);
		}
	}
}
