package se.sundsvall.partyoverview.api.message;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import generated.se.sundsvall.partyoverview.AddressType;
import generated.se.sundsvall.partyoverview.ContactChannelType;
import generated.se.sundsvall.partyoverview.ObjectMessage;
import generated.se.sundsvall.partyoverview.ObjectType;
import generated.se.sundsvall.partyoverview.Operation;
import generated.se.sundsvall.partyoverview.PartyType;
import generated.se.sundsvall.partyoverview.Protection;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Method;
import java.util.Arrays;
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
	 * includeToString=false keeps the legalId, the names and the addresses out of log lines. ZenWave ignores an option
	 * that jsonschema2pojo does not know, without a warning, so a renamed option would bring toString() back unnoticed.
	 */
	@ParameterizedTest
	@MethodSource("objectSchemas")
	void modelHasNoToString(final String schema) throws ClassNotFoundException {
		final var model = Class.forName(ObjectMessage.class.getPackageName() + "." + schema);

		assertThat(model.getDeclaredMethods()).extracting(Method::getName).isNotEmpty().doesNotContain("toString");
	}

	/**
	 * includeAdditionalProperties=false. With it on, every class gets a @JsonAnySetter that takes any property, so a
	 * mapper that fails on an unknown property never does, and a misspelled field passes.
	 */
	@ParameterizedTest
	@MethodSource("objectSchemas")
	void modelHasNoAnySetter(final String schema) throws ClassNotFoundException {
		final var model = Class.forName(ObjectMessage.class.getPackageName() + "." + schema);

		assertThat(Stream.<AnnotatedElement>concat(Arrays.stream(model.getDeclaredMethods()), Arrays.stream(model.getDeclaredFields())))
			.noneMatch(member -> member.isAnnotationPresent(JsonAnySetter.class));
	}

	/**
	 * The enum values in §3.1. Removing a value is a major change of the contract, so it fails here, and a new enum in the
	 * contract fails here until the test checks its values.
	 */
	@Test
	void enumsHaveTheValuesOfTheArchitecture() {
		final var schemas = YAML_MAPPER.readTree(ResourceUtils.asString(new ClassPathResource("api/party-overview-messages.yaml"))).at("/components/schemas");

		assertThat(schemas.properties().stream().filter(schema -> schema.getValue().has("enum")).map(Map.Entry::getKey))
			.containsExactlyInAnyOrder("Operation", "ObjectType", "PartyType", "AddressType", "ContactChannelType", "Protection");
		assertThat(Operation.values()).extracting(Operation::value).containsExactlyInAnyOrder("UPDATE", "DELETE");
		assertThat(ObjectType.values()).extracting(ObjectType::value).containsExactlyInAnyOrder("ERRAND", "ASSET", "CONTRACT", "CUSTOMER", "CONTACT_SETTING");
		assertThat(PartyType.values()).extracting(PartyType::value).containsExactlyInAnyOrder("PRIVATE", "ENTERPRISE");
		assertThat(AddressType.values()).extracting(AddressType::value).containsExactlyInAnyOrder("POSTAL_ADDRESS", "VISITING_ADDRESS", "INVOICE_ADDRESS");
		assertThat(ContactChannelType.values()).extracting(ContactChannelType::value).containsExactlyInAnyOrder("EMAIL", "PHONE");
		assertThat(Protection.values()).extracting(Protection::value).containsExactlyInAnyOrder("SECRECY_MARKING", "PROTECTED_REGISTRATION");
	}

	/**
	 * An enum value that the contract lacks, and each malformed string below, cannot be read into the classes, so the
	 * message never reaches the validation. The field must exist in the message, so that a misspelled field does not pass
	 * as an unknown property. The default mapper still reads some strings that the contract does not allow, such as a UUID
	 * in base64, and C11 has the listener read strictly and reject those.
	 */
	@ParameterizedTest(name = "{0}/{1} = {2}")
	@MethodSource("unreadableValues")
	void unknownEnumValueOrMalformedStringCannotBeRead(final String parent, final String field, final String value) {
		final var message = (ObjectNode) readMessage();
		final var node = (ObjectNode) message.at(parent);
		assertThat(node.has(field)).as(parent + "/" + field).isTrue();
		node.put(field, value);

		assertThatThrownBy(() -> JSON_MAPPER.treeToValue(message, ObjectMessage.class)).isInstanceOf(JacksonException.class);
	}

	@Test
	void messageSetsEveryProperty() {
		final var schemas = YAML_MAPPER.readTree(ResourceUtils.asString(new ClassPathResource("api/party-overview-messages.yaml"))).at("/components/schemas");
		final var message = readMessage();

		// A new object schema fails here until the message sets its properties and the test checks them
		assertThat(objectSchemas()).containsExactlyInAnyOrder("ObjectMessage", "ObjectDetails", "Activity", "PerformedBy", "Party", "Address", "ContactChannel");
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

	private static List<String> objectSchemas() {
		final var schemas = YAML_MAPPER.readTree(ResourceUtils.asString(new ClassPathResource("api/party-overview-messages.yaml"))).at("/components/schemas");
		return schemas.properties().stream().filter(schema -> "object".equals(schema.getValue().path("type").asString())).map(Map.Entry::getKey).toList();
	}

	private static JsonNode readMessage() {
		return JSON_MAPPER.readTree(ResourceUtils.asString(new ClassPathResource("message/full-message.json")));
	}

	private static List<String> keys(final JsonNode node) {
		return node.properties().stream().map(Map.Entry::getKey).toList();
	}
}
