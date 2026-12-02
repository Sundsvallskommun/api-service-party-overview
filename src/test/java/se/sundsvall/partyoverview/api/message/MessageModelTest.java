package se.sundsvall.partyoverview.api.message;

import generated.se.sundsvall.partyoverview.ObjectMessage;
import generated.se.sundsvall.partyoverview.ObjectType;
import generated.se.sundsvall.partyoverview.Operation;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.io.ClassPathResource;
import se.sundsvall.dept44.util.ResourceUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.xml.XmlMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES;

/**
 * The message classes are generated from party-overview-messages.yaml with the options the README gives the sources, so
 * party-overview and the sources read and write messages with the same classes. This test catches a change of the
 * generator options in pom.xml that changes the JSON, and a fixture that no longer sets every property.
 * <p>
 * The message sets every property, and the mapper here fails on an unknown property, so a property that the classes
 * lack or name differently fails the test. The service's own mapper ignores unknown properties and would hide it.
 */
class MessageModelTest {

	private static final JsonMapper JSON_MAPPER = JsonMapper.builder().enable(FAIL_ON_UNKNOWN_PROPERTIES).build();
	private static final YAMLMapper YAML_MAPPER = new YAMLMapper();
	private static final XmlMapper XML_MAPPER = new XmlMapper();

	@Test
	void fixtureRoundTripsThroughTheModels() {
		final var message = readMessage();

		final var written = JSON_MAPPER.writeValueAsString(JSON_MAPPER.treeToValue(message, ObjectMessage.class));

		assertThatJson(written).isEqualTo(message);
	}

	@Test
	void modelLeavesOutPartiesThatAreNotSet() {
		final var message = new ObjectMessage()
			.withOperation(Operation.UPDATE)
			.withObjectType(ObjectType.ERRAND)
			.withMunicipalityId("2281")
			.withVersion(12L);

		// An empty list would remove every engagement of the object, while a missing one is dead-lettered
		assertThat(JSON_MAPPER.valueToTree(message).has("parties")).isFalse();
	}

	/**
	 * The test above uses the classes generated with the options in pom.xml, while the sources generate theirs with the
	 * options in the README. The two must be the same, or the test says nothing about the sources' classes.
	 */
	@Test
	void serviceGeneratesWithTheOptionsOfTheSources() throws IOException {
		final var readme = Files.readString(Path.of("README.md"));
		final var start = readme.indexOf("```xml", readme.indexOf("### Publishing in the contract")) + "```xml".length();
		final var sourcePlugin = XML_MAPPER.readTree(readme.substring(start, readme.indexOf("```", start)));
		final var pom = XML_MAPPER.readTree(Files.readString(Path.of("pom.xml")));
		final var servicePlugin = pom.at("/build/plugins/plugin").values().stream()
			.filter(plugin -> "zenwave-sdk-maven-plugin".equals(plugin.at("/artifactId").asString()))
			.findFirst()
			.orElseThrow();

		assertThat(servicePlugin.at("/version").asString()).isEqualTo("${zenwave-sdk.version}");
		assertThat(pom.at("/properties/zenwave-sdk.version").asString()).isEqualTo(sourcePlugin.at("/version").asString());
		assertThat(servicePlugin.at("/executions/execution/configuration/generatorName"))
			.isEqualTo(sourcePlugin.at("/executions/execution/configuration/generatorName"));
		assertThat(servicePlugin.at("/executions/execution/configuration/configOptions"))
			.isEqualTo(sourcePlugin.at("/executions/execution/configuration/configOptions"));
	}

	/**
	 * A value that is not one of the enum values in the contract, or that its type does not allow, cannot be read into
	 * the classes, so the message never reaches the validation.
	 */
	@ParameterizedTest(name = "{0}/{1} = {2}")
	@MethodSource("unreadableValues")
	void valueTheTypeDoesNotAllowCannotBeRead(final String parent, final String field, final String value) {
		final var message = (ObjectNode) readMessage();
		((ObjectNode) message.at(parent)).put(field, value);

		assertThatThrownBy(() -> JSON_MAPPER.treeToValue(message, ObjectMessage.class)).isInstanceOf(JacksonException.class);
	}

	@Test
	void messageSetsEveryProperty() {
		final var schemas = YAML_MAPPER.readTree(ResourceUtils.asString(new ClassPathResource("api/party-overview-messages.yaml"))).at("/components/schemas");
		final var message = readMessage();

		// A new object schema fails here until the message sets its properties and the test checks them
		assertThat(schemas.properties().stream().filter(schema -> "object".equals(schema.getValue().path("type").asString())).map(Map.Entry::getKey))
			.containsExactlyInAnyOrder("ObjectMessage", "ObjectDetails", "Activity", "PerformedBy", "Party", "Address", "ContactChannel");
		assertThat(keys(message)).containsExactlyInAnyOrderElementsOf(keys(schemas.at("/ObjectMessage/properties")));
		assertThat(keys(message.at("/object"))).containsExactlyInAnyOrderElementsOf(keys(schemas.at("/ObjectDetails/properties")));
		assertThat(keys(message.at("/activities/0"))).containsExactlyInAnyOrderElementsOf(keys(schemas.at("/Activity/properties")));
		assertThat(keys(message.at("/activities/0/performedBy"))).containsExactlyInAnyOrderElementsOf(keys(schemas.at("/PerformedBy/properties")));
		assertThat(keys(message.at("/parties/0"))).containsExactlyInAnyOrderElementsOf(keys(schemas.at("/Party/properties")));
		assertThat(keys(message.at("/parties/0/addresses/0"))).containsExactlyInAnyOrderElementsOf(keys(schemas.at("/Address/properties")));
		assertThat(keys(message.at("/parties/0/contactChannels/0"))).containsExactlyInAnyOrderElementsOf(keys(schemas.at("/ContactChannel/properties")));
	}

	private static Stream<Arguments> unreadableValues() {
		return Stream.of(
			arguments("", "operation", "CREATE"),
			arguments("", "objectType", "PERSON"),
			arguments("", "version", "twelve"),
			arguments("", "sourceModified", "2026-11-20T10:15:30.123"),
			arguments("/activities/0", "occurredAt", "2026-11-20"),
			arguments("/object", "validFrom", "2026-13-01"),
			arguments("/object", "validTo", "31/12/2027"),
			arguments("/object", "sourceCreated", "yesterday"),
			arguments("/parties/0", "partyId", "8e2c9f0b"),
			arguments("/parties/0", "partyType", "PERSON"),
			arguments("/parties/0", "protection", "HIDDEN"),
			arguments("/parties/0/addresses/0", "type", "HOME_ADDRESS"),
			arguments("/parties/0/contactChannels/0", "type", "SMS"));
	}

	private static JsonNode readMessage() {
		return JSON_MAPPER.readTree(ResourceUtils.asString(new ClassPathResource("message/full-message.json")));
	}

	private static List<String> keys(final JsonNode node) {
		return node.properties().stream().map(Map.Entry::getKey).toList();
	}
}
