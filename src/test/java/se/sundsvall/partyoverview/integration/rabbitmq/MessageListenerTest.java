package se.sundsvall.partyoverview.integration.rabbitmq;

import generated.se.sundsvall.partyoverview.ObjectMessage;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageBuilderSupport;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerEndpoint;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpoint;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistrar;
import org.springframework.amqp.rabbit.listener.api.ChannelAwareMessageListener;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.annotation.MergedAnnotations;
import org.springframework.core.annotation.MergedAnnotations.SearchStrategy;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import se.sundsvall.dept44.util.ResourceUtils;
import se.sundsvall.partyoverview.integration.rabbitmq.configuration.SourceProperties;
import se.sundsvall.partyoverview.service.message.MessageService;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith({
	MockitoExtension.class, OutputCaptureExtension.class
})
class MessageListenerTest {

	private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();
	private static final String QUEUE = "api-fabriken.party-overview.crm-object";
	private static final String MESSAGE_ID = "6f1c2c4e-9a51-4c8e-8f0e-6b5f3f9d2a10";
	private static final String SOURCE = "cloudEvents:source";
	private static final String SPECVERSION = "cloudEvents:specversion";
	private static final String ID = "cloudEvents:id";
	private static final String TYPE = "cloudEvents:type";

	@Mock
	private MessageService messageServiceMock;

	@Mock
	private RabbitListenerEndpointRegistrar registrarMock;

	private MessageListener listener;

	@BeforeEach
	void setUp() {
		final var sourceProperties = new SourceProperties(QUEUE, Set.of("CASE_DATA", "SUPPORT_MANAGEMENT"), ".dlq");
		listener = new MessageListener(sourceProperties, new MessageBodyReader(JSON_MAPPER), messageServiceMock);
	}

	@Test
	void registersOneSimpleEndpointForTheQueue() {
		listener.configureRabbitListeners(registrarMock);

		final var endpoint = ArgumentCaptor.forClass(RabbitListenerEndpoint.class);
		verify(registrarMock).registerEndpoint(endpoint.capture());
		assertThat(endpoint.getValue()).isInstanceOf(SimpleRabbitListenerEndpoint.class);
		final var registered = (SimpleRabbitListenerEndpoint) endpoint.getValue();
		assertThat(registered.getQueueNames()).containsExactly(QUEUE);
		// A listener that takes the channel makes the container roll back with basic.nack, which delivery-limit does not
		// count, so a message that keeps failing would never be dead-lettered
		assertThat(registered.getMessageListener()).isNotInstanceOf(ChannelAwareMessageListener.class);
		registered.getMessageListener().onMessage(message(body()).build());
		verify(messageServiceMock).handle(eq("CASE_DATA"), eq(MESSAGE_ID), any(ObjectMessage.class));
	}

	@Test
	void appliesAMessageFromAKnownSource() {
		listener.onMessage(message(body()).build());

		final var message = ArgumentCaptor.forClass(ObjectMessage.class);
		verify(messageServiceMock).handle(eq("CASE_DATA"), eq(MESSAGE_ID), message.capture());
		assertThat(message.getValue().getObjectId()).isEqualTo("f0882f1d-06bc-47fd-b017-1d8307f5ce95");
	}

	@Test
	void deadLettersAMessageWithoutSource() {
		final var message = message(body()).removeHeader(SOURCE).build();

		assertDeadLettered(message, "The message lacks the header cloudEvents:source");
	}

	/**
	 * A publisher whose source name resolved to nothing is caught, instead of having every message skipped.
	 */
	@ParameterizedTest
	@ValueSource(strings = {
		"", "  "
	})
	void deadLettersABlankSource(final String source) {
		final var message = message(body()).setHeader(SOURCE, source).build();

		assertDeadLettered(message, "The message lacks the header cloudEvents:source");
	}

	@Test
	void skipsAnUnknownSourceWithoutType() {
		final var message = message(body()).setHeader(SOURCE, "OTHER").removeHeader(TYPE).build();

		assertSkipped(message);
	}

	@Test
	void skipsAnUnknownSourceWithABodyThatIsNotJson() {
		final var message = message("not json".getBytes(UTF_8)).setHeader(SOURCE, "OTHER").build();

		assertSkipped(message);
	}

	@Test
	void skipsAnUnknownSourceWithAValueOfTheWrongType() {
		final var body = fixture();
		body.put("version", "5");
		final var message = message(bytes(body)).setHeader(SOURCE, "OTHER").build();

		assertSkipped(message);
	}

	@Test
	void skipsASourceThatIsNotAString(final CapturedOutput output) {
		final var message = message(body()).setHeader(SOURCE, "CASE_DATA".getBytes(UTF_8)).build();

		assertSkipped(message);
		assertThat(output).contains("<byte[]>");
	}

	@Test
	void deadLettersAMessageWithoutMessageId() {
		final var message = message(body()).build();
		message.getMessageProperties().setMessageId(null);

		assertDeadLettered(message, "The message lacks the property message-id");
	}

	@ParameterizedTest
	@ValueSource(strings = {
		SPECVERSION, ID, TYPE
	})
	void deadLettersAMessageWithoutARequiredHeader(final String header) {
		final var message = message(body()).removeHeader(header).build();

		assertDeadLettered(message, "The message lacks the header " + header);
	}

	@Test
	void deadLettersAMessageIdThatIsNotAUuid() {
		final var message = message(body()).setMessageId("1-2-3-4-5").setHeader(ID, "1-2-3-4-5").build();

		assertDeadLettered(message, "The message-id is not a UUID");
	}

	@Test
	void deadLettersAnIdThatIsNotTheMessageId() {
		final var message = message(body()).setHeader(ID, "0e4ab1c4-7d02-4d36-9c35-7a3d1bb0b39e").build();

		assertDeadLettered(message, "The header cloudEvents:id is not the message-id");
	}

	@Test
	void deadLettersAnIdThatDiffersFromTheMessageIdInCase() {
		final var message = message(body()).setHeader(ID, MESSAGE_ID.toUpperCase()).build();

		assertDeadLettered(message, "The header cloudEvents:id is not the message-id");
	}

	@Test
	void deadLettersAMessageIdInBase64() {
		final var messageId = "bxwsTppRTI6PDmtfP50qEA==";
		final var message = message(body()).setMessageId(messageId).setHeader(ID, messageId).build();

		assertDeadLettered(message, "The message-id is not a UUID");
	}

	@Test
	void deadLettersAnotherSpecversion() {
		final var message = message(body()).setHeader(SPECVERSION, "0.3").build();

		assertDeadLettered(message, "The header cloudEvents:specversion is not 1.0");
	}

	@Test
	void appliesAMessageIdInUpperCase() {
		final var messageId = MESSAGE_ID.toUpperCase();

		listener.onMessage(message(body()).setMessageId(messageId).setHeader(ID, messageId).build());

		verify(messageServiceMock).handle(eq("CASE_DATA"), eq(messageId), any());
	}

	@Test
	void deadLettersABodyThatCannotBeRead() {
		final var message = message("not json".getBytes(UTF_8)).build();

		assertThatThrownBy(() -> listener.onMessage(message))
			.isInstanceOf(AmqpRejectAndDontRequeueException.class)
			.hasMessageStartingWith("The body breaks the message contract");
		verify(messageServiceMock, never()).handle(anyString(), anyString(), any());
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"errand.delete", "ERRAND.UPDATE", "asset.update"
	})
	void deadLettersATypeThatDoesNotMatchTheBody(final String type) {
		final var message = message(body()).setHeader(TYPE, type).build();

		assertDeadLettered(message, "The header cloudEvents:type is not the body's objectType and operation");
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"objectType", "operation"
	})
	void deadLettersABodyWithoutObjectTypeOrOperation(final String field) {
		final var body = fixture();
		body.remove(field);
		final var message = message(bytes(body)).build();

		assertDeadLettered(message, "The body lacks objectType or operation");
	}

	@Test
	void logsAnUnknownSourceOnlyTheFirstTime(final CapturedOutput output) {
		listener.onMessage(message(body()).setHeader(SOURCE, "OTHER").build());
		listener.onMessage(message(body()).setHeader(SOURCE, "OTHER").build());

		assertThat(output.getOut().lines().filter(line -> line.contains("'OTHER'")))
			.singleElement().asString().contains("WARN");
	}

	@Test
	void logsAnUnknownSourceOnOneLine(final CapturedOutput output) {
		listener.onMessage(message(body()).setHeader(SOURCE, "FIRST\r\nFORGED LINE").build());

		assertThat(output.getOut().lines().filter(line -> line.contains("FORGED LINE")))
			.singleElement().asString().contains("FIRST");
	}

	@Test
	void logsTheFirst64CharactersOfAnUnknownSource(final CapturedOutput output) {
		final var source = "A".repeat(64) + "TAIL!!";

		listener.onMessage(message(body()).setHeader(SOURCE, source).build());

		assertThat(output).contains("'" + "A".repeat(64) + "'");
	}

	/**
	 * A source with a stray character is skipped, but would log as a configured name without the note.
	 */
	@Test
	void saysWhenTheLoggedNameDiffersFromTheHeader(final CapturedOutput output) {
		listener.onMessage(message(body()).setHeader(SOURCE, "BYGGR\u200b").build());

		assertThat(output.getOut().lines().filter(line -> line.contains("'BYGGR'")))
			.singleElement().asString().contains("the header has other characters");
	}

	@Test
	void saysNothingMoreWhenTheLoggedNameIsTheHeader(final CapturedOutput output) {
		listener.onMessage(message(body()).setHeader(SOURCE, "OTHER").build());

		assertThat(output).contains("'OTHER'").doesNotContain("the header has other characters");
	}

	@Test
	void warnsOnceWhen100UnknownSourcesAreLogged(final CapturedOutput output) {
		skip100UnknownSources();

		assertThat(output).contains("UNKNOWN_100_X");
		assertThat(output.getOut().lines().filter(line -> line.contains("have been logged")))
			.singleElement().asString().contains("WARN", "100 sources that are not in integration.sources have been logged");
		// After the 100th name, not before
		assertThat(output.getOut().lines().toList().getLast()).contains("have been logged");
	}

	@Test
	void doesNotLogThe101stUnknownSource(final CapturedOutput output) {
		skip100UnknownSources();

		listener.onMessage(message(body()).setHeader(SOURCE, "UNKNOWN_101_X").build());

		assertThat(output).doesNotContain("UNKNOWN_101_X");
		assertThat(output.getOut().lines().filter(line -> line.contains("have been logged"))).hasSize(1);
	}

	@Test
	void hasNoConditionAndNoEnableRabbit() {
		final var scanner = new ClassPathScanningCandidateComponentProvider(false);
		scanner.addIncludeFilter(new AnnotationTypeFilter(EnableRabbit.class));

		// Also @ConditionalOnBooleanProperty and every other condition, which are all meta-annotated with @Conditional
		assertThat(MergedAnnotations.from(MessageListener.class, SearchStrategy.TYPE_HIERARCHY).isPresent(Conditional.class)).isFalse();
		assertThat(scanner.findCandidateComponents("se.sundsvall.partyoverview")).isEmpty();
	}

	private void skip100UnknownSources() {
		IntStream.rangeClosed(1, 100).forEach(i -> listener.onMessage(message(body()).setHeader(SOURCE, "UNKNOWN_" + i + "_X").build()));
	}

	private void assertDeadLettered(final Message message, final String reason) {
		assertThatThrownBy(() -> listener.onMessage(message))
			.isInstanceOf(AmqpRejectAndDontRequeueException.class)
			.hasMessage(reason);
		verify(messageServiceMock, never()).handle(anyString(), anyString(), any());
	}

	private void assertSkipped(final Message message) {
		assertThatNoException().isThrownBy(() -> listener.onMessage(message));
		verify(messageServiceMock, never()).handle(anyString(), anyString(), any());
	}

	private static MessageBuilderSupport<Message> message(final byte[] body) {
		return MessageBuilder.withBody(body)
			.setMessageId(MESSAGE_ID)
			.setContentType("application/json")
			.setHeader(SPECVERSION, "1.0")
			.setHeader(ID, MESSAGE_ID)
			.setHeader(SOURCE, "CASE_DATA")
			.setHeader(TYPE, "errand.update");
	}

	private static byte[] body() {
		return bytes(fixture());
	}

	private static ObjectNode fixture() {
		return (ObjectNode) JSON_MAPPER.readTree(ResourceUtils.asString(new ClassPathResource("message/full-message.json")));
	}

	private static byte[] bytes(final ObjectNode message) {
		return JSON_MAPPER.writeValueAsBytes(message);
	}
}
