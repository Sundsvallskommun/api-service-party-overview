package se.sundsvall.partyoverview.api.message;

import generated.se.sundsvall.partyoverview.ObjectType;
import generated.se.sundsvall.partyoverview.Operation;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.StringUtils;
import org.yaml.snakeyaml.Yaml;
import se.sundsvall.dept44.util.ResourceUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import static java.util.Locale.ROOT;
import static java.util.stream.Collectors.joining;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.springframework.util.StringUtils.uncapitalize;

/**
 * Guards the parts of the message contract that hand edits of party-overview-messages.yaml can get out of step, such as
 * the channels for a new object type.
 */
class MessageContractTest {

	private static final YAMLMapper YAML_MAPPER = new YAMLMapper();
	private static final Set<String> EXAMPLE_SCHEMA_KEYWORDS = Set.of("type", "format", "description", "examples", "pattern", "minLength", "maxLength");

	private final JsonNode document = YAML_MAPPER.readTree(ResourceUtils.asString(new ClassPathResource("api/party-overview-messages.yaml")));

	/**
	 * The object types and operations are the enums generated from the same document, so a new enum value fails here
	 * until it has its channels.
	 */
	@Test
	void everyRoutingKeyHasAChannel() {
		final var routingKeys = Arrays.stream(ObjectType.values())
			.flatMap(objectType -> Arrays.stream(Operation.values()).map(operation -> (objectType.name() + "." + operation.name()).toLowerCase(ROOT)))
			.toList();

		assertThat(document.at("/channels").values().stream().map(channel -> channel.at("/address").asString()))
			.containsExactlyElementsOf(routingKeys);
	}

	@Test
	void channelIdIsTheRoutingKeyInCamelCase() {
		assertThat(document.at("/channels").properties()).allSatisfy(channel -> assertThat(channel.getKey())
			.isEqualTo(camelCase(channel.getValue().at("/address").asString())));
	}

	/**
	 * A $ref to a schema that does not exist makes jsonschema2pojo generate the property as Object, without its type and
	 * rules, so every $ref must point to something in the document.
	 */
	@Test
	void everyRefResolves() {
		assertThat(refs(document)).isNotEmpty().allSatisfy(ref -> {
			assertThat(ref).startsWith("#/");
			assertThat(document.at(ref.substring(1)).isMissingNode()).as(ref).isFalse();
		});
	}

	@Test
	void everyChannelHasAReceiveOperation() {
		assertThat(document.at("/operations").properties()).hasSize(document.at("/channels").size()).allSatisfy(operation -> {
			final var channel = uncapitalize(operation.getKey().substring("receive".length()));
			assertThat(operation.getValue().at("/action").asString()).isEqualTo("receive");
			assertThat(operation.getValue().at("/channel/$ref").asString()).isEqualTo("#/channels/" + channel);
			assertThat(document.at("/channels").has(channel)).isTrue();
		});
	}

	@Test
	void messageHasCloudEventsHeadersAndPayload() {
		final var message = document.at("/components/messages/ObjectMessage");

		assertThat(message.at("/headers/required").values().stream().map(JsonNode::asString))
			.containsExactly("cloudEvents:specversion", "cloudEvents:id", "cloudEvents:source", "cloudEvents:type");
		assertThat(message.at("/headers/properties").properties().stream().map(Map.Entry::getKey))
			.containsExactly("cloudEvents:specversion", "cloudEvents:id", "cloudEvents:source", "cloudEvents:type", "cloudEvents:time",
				"cloudEvents:subject", "x-request-id");
		assertThat(message.at("/payload/$ref").asString()).isEqualTo("#/components/schemas/ObjectMessage");
		assertThat(document.at("/components/schemas").has("ObjectMessage")).isTrue();
	}

	@Test
	void versionIsAQuotedString() {
		// Unquoted, a version such as 1.10 reads back as the number 1.1 for every consumer
		assertThat(document.at("/info/version").isString()).isTrue();
	}

	/**
	 * Read with YAML 1.1, as SnakeYAML and js-yaml read the document by default. An unquoted date is then a timestamp and
	 * an unquoted number a number, so an example that is not quoted fails as a value that is not a string. A schema with
	 * a keyword that the check does not know fails too, so that the check grows with the document. The check is written
	 * here, since networknt, the only JSON Schema validator on the classpath, comes through WireMock and uses Jackson 2.
	 */
	@Test
	void everyExampleIsValidAgainstItsSchema() {
		final Map<String, Object> yaml = new Yaml().load(ResourceUtils.asString(new ClassPathResource("api/party-overview-messages.yaml")));
		final var schemas = new LinkedHashMap<String, Map<?, ?>>();
		collectSchemasWithExamples("", yaml, schemas);

		assertThat(schemas).isNotEmpty().allSatisfy((path, schema) -> {
			assertThat(schema.keySet().stream().map(String::valueOf)).as(path).isSubsetOf(EXAMPLE_SCHEMA_KEYWORDS);
			assertThat((List<?>) schema.get("examples")).as(path).isNotEmpty().allSatisfy(example -> assertValid(path, schema, example));
		});
	}

	/**
	 * The routing key in camel case, e.g. contactSettingUpdate for contact_setting.update.
	 */
	private static String camelCase(final String routingKey) {
		final var words = routingKey.split("[._]");
		return Arrays.stream(words).skip(1).map(StringUtils::capitalize).collect(joining("", words[0], ""));
	}

	private static void collectSchemasWithExamples(final String path, final Object node, final Map<String, Map<?, ?>> schemas) {
		if (node instanceof final Map<?, ?> map) {
			if (map.containsKey("examples")) {
				schemas.put(path, map);
			}
			map.forEach((key, value) -> collectSchemasWithExamples(path + "/" + key, value, schemas));
		} else if (node instanceof final List<?> list) {
			IntStream.range(0, list.size()).forEach(index -> collectSchemasWithExamples(path + "/" + index, list.get(index), schemas));
		}
	}

	private static void assertValid(final String path, final Map<?, ?> schema, final Object example) {
		final var type = schema.get("type");
		if ("integer".equals(type)) {
			assertThat(example).as(path).isInstanceOfAny(Integer.class, Long.class);
			assertThat(schema.get("format")).as(path).isIn(null, "int64");
			return;
		}

		assertThat(type).as(path).isEqualTo("string");
		assertThat(example).as(path).isInstanceOf(String.class);
		final var value = (String) example;
		final var length = value.codePointCount(0, value.length());
		if (schema.get("format") instanceof final String format) {
			assertThatNoException().as(path).isThrownBy(() -> parse(format, value));
		}
		if (schema.get("pattern") instanceof final String pattern) {
			assertThat(Pattern.compile(pattern).matcher(value).find()).as(path).isTrue();
		}
		if (schema.get("minLength") instanceof final Integer minLength) {
			assertThat(length).as(path).isGreaterThanOrEqualTo(minLength);
		}
		if (schema.get("maxLength") instanceof final Integer maxLength) {
			assertThat(length).as(path).isLessThanOrEqualTo(maxLength);
		}
	}

	private static void parse(final String format, final String value) {
		switch (format) {
			case "date" -> LocalDate.parse(value);
			case "date-time" -> OffsetDateTime.parse(value);
			case "uuid" -> {
				// UUID.fromString also accepts short groups, such as 1-1-1-1-1
				if (!UUID.fromString(value).toString().equals(value)) {
					throw new IllegalArgumentException("Not a UUID: " + value);
				}
			}
			default -> throw new IllegalArgumentException("No check for the format " + format);
		}
	}

	private static List<String> refs(final JsonNode node) {
		final var refs = new ArrayList<String>();
		if (node.has("$ref")) {
			refs.add(node.get("$ref").asString());
		}
		node.values().forEach(child -> refs.addAll(refs(child)));
		return refs;
	}
}
