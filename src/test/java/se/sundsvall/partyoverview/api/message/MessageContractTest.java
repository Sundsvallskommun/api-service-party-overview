package se.sundsvall.partyoverview.api.message;

import generated.se.sundsvall.partyoverview.ObjectType;
import generated.se.sundsvall.partyoverview.Operation;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.StringUtils;
import se.sundsvall.dept44.util.ResourceUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import static java.util.Locale.ROOT;
import static java.util.stream.Collectors.joining;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.util.StringUtils.uncapitalize;

/**
 * Guards the parts of the message contract that hand edits of party-overview-messages.yaml can get out of step, such as
 * the channels for a new object type.
 */
class MessageContractTest {

	private static final YAMLMapper YAML_MAPPER = new YAMLMapper();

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
	 * The routing key in camel case, e.g. contactSettingUpdate for contact_setting.update.
	 */
	private static String camelCase(final String routingKey) {
		final var words = routingKey.split("[._]");
		return Arrays.stream(words).skip(1).map(StringUtils::capitalize).collect(joining("", words[0], ""));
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
