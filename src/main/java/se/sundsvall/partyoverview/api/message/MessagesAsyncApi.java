package se.sundsvall.partyoverview.api.message;

import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.core.util.Json31;
import java.util.Arrays;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import se.sundsvall.partyoverview.api.message.model.ObjectMessage;
import se.sundsvall.partyoverview.api.message.model.ObjectType;
import se.sundsvall.partyoverview.api.message.model.Operation;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import static java.util.Locale.ROOT;
import static java.util.stream.Collectors.joining;
import static org.springframework.util.StringUtils.capitalize;
import static tools.jackson.dataformat.yaml.YAMLWriteFeature.ALWAYS_QUOTE_NUMBERS_AS_STRINGS;
import static tools.jackson.dataformat.yaml.YAMLWriteFeature.MINIMIZE_QUOTES;
import static tools.jackson.dataformat.yaml.YAMLWriteFeature.WRITE_DOC_START_MARKER;

/**
 * The AsyncAPI document of the messages party-overview receives, the contract every source publishes in. Each
 * combination of object type and operation is a routing key, and gets a channel and a receive operation. The payload
 * schemas are read from {@link ObjectMessage} with swagger-core's converters, and the CloudEvents headers are written
 * here, since they are not part of the payload. Its version is {@link ObjectMessage#CONTRACT_VERSION}, not the
 * service's version.
 * <p>
 * The channels name no exchange, since each source publishes on an exchange of its own.
 * <p>
 * The converters are a private ModelConverters, not the shared instance that springdoc adds its own converters to at
 * startup. With the shared one, the schemas would depend on whether this bean is created before or after springdoc's.
 * The schemas are still written with swagger-core's shared Json31 mapper, which springdoc also configures. That
 * changes nothing for these records, which have no sealed types.
 * <p>
 * The schemas are written in OpenAPI 3.1 form, without a schemaFormat. AsyncAPI 3.0 does not list OpenAPI 3.1 as a
 * schema format, and its default format is a superset of JSON Schema draft-07. Draft-07 ignores the keywords next to a
 * $ref, so a tool that follows it, such as jsonschema2pojo, drops the description of a property whose type is another
 * schema. A rule a source has to follow is therefore in the description of the record or the enum, not only on such a
 * property.
 * <p>
 * Like the OpenAPI document, it is left out when openapi.enabled is false.
 */
@Component
@ConditionalOnProperty(name = "openapi.enabled", havingValue = "true", matchIfMissing = true)
public class MessagesAsyncApi {

	private static final String ASYNCAPI_VERSION = "3.0.0";
	private static final String AMQP_BINDING_VERSION = "0.3.0";
	private static final String CONTENT_TYPE = "application/json";
	private static final String MESSAGE = "ObjectMessage";
	private static final String DESCRIPTION = """
		The messages party-overview receives from its sources. party-overview owns this contract, and each source maps \
		its own model to it. A source publishes on a topic exchange of its own, api-fabriken.<source>, with the routing \
		key <objectType>.<operation> in lower case, e.g. errand.update. The AMQP property message-id is required and is \
		a UUID, and content-type is application/json. The envelope follows CloudEvents 1.0 in the binary mode of the \
		AMQP binding. A message that breaks the contract is dead-lettered.""";
	private static final String DESCRIPTION_KEY = "description";
	private static final String MESSAGE_KEY = "messages";
	private static final String STRING_TYPE = "string";

	private static final JsonMapper JSON_MAPPER = new JsonMapper();
	// Quotes strings that would read back as numbers, such as a version 1.10
	private static final YAMLMapper YAML_MAPPER = YAMLMapper.builder()
		.enable(MINIMIZE_QUOTES, ALWAYS_QUOTE_NUMBERS_AS_STRINGS)
		.disable(WRITE_DOC_START_MARKER)
		.build();

	private final String yaml;

	public MessagesAsyncApi(@Value("${openapi.title}") final String title) {

		final var document = YAML_MAPPER.createObjectNode().put("asyncapi", ASYNCAPI_VERSION);

		document.putObject("info")
			.put("title", title)
			.put("version", ObjectMessage.CONTRACT_VERSION)
			.put(DESCRIPTION_KEY, DESCRIPTION);

		document.put("defaultContentType", CONTENT_TYPE);

		final var channels = document.putObject("channels");
		final var operations = document.putObject("operations");
		for (final var objectType : ObjectType.values()) {
			for (final var operation : Operation.values()) {
				final var channelId = channelId(objectType, operation);
				addChannel(channels.putObject(channelId), routingKey(objectType, operation));
				addOperation(operations.putObject("receive" + capitalize(channelId)), channelId);
			}
		}

		final var components = document.putObject("components");
		final var message = components.putObject(MESSAGE_KEY)
			.putObject(MESSAGE)
			.put("name", MESSAGE)
			.put("contentType", CONTENT_TYPE);
		addHeaders(message.putObject("headers"));
		message.putObject("payload")
			.put("$ref", "#/components/schemas/" + MESSAGE);
		components.set("schemas", schemas());

		yaml = YAML_MAPPER.writeValueAsString(document);
	}

	public String yaml() {
		return yaml;
	}

	static String routingKey(final ObjectType objectType, final Operation operation) {
		return (objectType.name() + "." + operation.name()).toLowerCase(ROOT);
	}

	/**
	 * The routing key in camel case, e.g. contactSettingUpdate for contact_setting.update.
	 */
	static String channelId(final ObjectType objectType, final Operation operation) {
		final var words = (objectType.name() + "_" + operation.name()).toLowerCase(ROOT).split("_");
		return Arrays.stream(words).skip(1).map(StringUtils::capitalize).collect(joining("", words[0], ""));
	}

	/**
	 * swagger-core is built on Jackson 2, so it writes the schemas as JSON text and Jackson 3 reads them back. That keeps
	 * Jackson 2 out of this class. Json31.pretty returns null instead of throwing when it cannot write them.
	 */
	private static JsonNode schemas() {
		final var schemas = new TreeMap<>(new ModelConverters(true).readAll(new AnnotatedType(ObjectMessage.class)));
		final var json = Optional.ofNullable(Json31.pretty(schemas))
			.orElseThrow(() -> new IllegalStateException("The schemas of the messages could not be written"));
		return JSON_MAPPER.readTree(json);
	}

	private static void addChannel(final ObjectNode channel, final String routingKey) {
		channel.put("address", routingKey);
		channel.putObject(MESSAGE_KEY)
			.putObject(MESSAGE)
			.put("$ref", "#/components/messages/" + MESSAGE);
		final var amqp = channel.putObject("bindings")
			.putObject("amqp")
			.put("is", "routingKey");
		amqp.putObject("exchange")
			.put("type", "topic");
		amqp.put("bindingVersion", AMQP_BINDING_VERSION);
	}

	private static void addOperation(final ObjectNode operation, final String channelId) {
		operation.put("action", "receive");
		operation.putObject("channel").put("$ref", "#/channels/" + channelId);
		operation.putArray(MESSAGE_KEY).addObject().put("$ref", "#/channels/" + channelId + "/messages/" + MESSAGE);
	}

	/**
	 * The CloudEvents attributes, which the binary mode of the AMQP binding carries as application properties.
	 * party-overview reads none of them, but CloudEvents requires id, source, specversion and type.
	 */
	private static void addHeaders(final ObjectNode headers) {
		headers.put("type", "object");
		final var properties = headers.putObject("properties");
		properties.putObject("cloudEvents:specversion")
			.put("type", STRING_TYPE)
			.put("const", "1.0")
			.put(DESCRIPTION_KEY, "The CloudEvents version");
		properties.putObject("cloudEvents:id")
			.put("type", STRING_TYPE)
			.put("format", "uuid")
			.put(DESCRIPTION_KEY, "The id of the message, the same as the AMQP property message-id");
		properties.putObject("cloudEvents:source")
			.put("type", STRING_TYPE)
			.put(DESCRIPTION_KEY, "The source, e.g. SUPPORT_MANAGEMENT, PARTY_ASSETS, CONTRACT, CASE_DATA or CONTACT_SETTINGS");
		properties.putObject("cloudEvents:type")
			.put("type", STRING_TYPE)
			.put(DESCRIPTION_KEY, "The routing key, e.g. errand.update");
		properties.putObject("cloudEvents:time")
			.put("type", STRING_TYPE)
			.put("format", "date-time")
			.put(DESCRIPTION_KEY, "sourceModified, when the message has it");
		properties.putObject("cloudEvents:subject")
			.put("type", STRING_TYPE)
			.put(DESCRIPTION_KEY, "objectId, when the message has it");
		properties.putObject("x-request-id")
			.put("type", STRING_TYPE)
			.put(DESCRIPTION_KEY, "Set by dept44-starter-rabbitmq. party-overview keeps it in its technical log");
		headers.putArray("required")
			.add("cloudEvents:specversion")
			.add("cloudEvents:id")
			.add("cloudEvents:source")
			.add("cloudEvents:type");
	}
}
