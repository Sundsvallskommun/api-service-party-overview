package se.sundsvall.partyoverview.api.validation;

import generated.se.sundsvall.partyoverview.ObjectMessage;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import se.sundsvall.dept44.util.ResourceUtils;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static net.javacrumbs.jsonunit.core.Option.IGNORING_VALUES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static tools.jackson.databind.DeserializationFeature.ACCEPT_FLOAT_AS_INT;
import static tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES;

class MessageValidationTest {

	private static final JsonMapper JSON_MAPPER = new JsonMapper();
	private static final JsonMapper STRICT_JSON_MAPPER = JsonMapper.builder().enable(FAIL_ON_UNKNOWN_PROPERTIES).disable(ACCEPT_FLOAT_AS_INT).build();
	private static final YAMLMapper YAML_MAPPER = new YAMLMapper();
	private static final String NOT_NULL = "must not be null";
	private static final Validator VALIDATOR = MessageTestValidator.create();
	// Where each schema is in message/full-message.json
	private static final Map<String, String> FIXTURE_PATHS = Map.of(
		"ObjectMessage", "",
		"Activity", "/activities/0",
		"PerformedBy", "/activities/0/performedBy",
		"ObjectDetails", "/object",
		"Party", "/parties/0",
		"Address", "/parties/0/addresses/0",
		"ContactChannel", "/parties/0/contactChannels/0");

	@Test
	void fullMessageIsValid() {
		assertThat(VALIDATOR.validate(toMessage(readMessage()))).isEmpty();
	}

	/**
	 * The example in §3.1 of the architecture documentation, read from the documentation so that the test follows it. The
	 * mapper fails on an unknown property, so a field in the example that the contract lacks fails the test too. Jackson
	 * converts most values of the wrong type, such as a number in a string field or in a date, so the test writes the
	 * message back and compares the types. A decimal in an integer field fails when it is read.
	 */
	@Test
	void exampleInTheArchitectureIsValid() throws IOException {
		final var document = Files.readString(Path.of("docs/arkitektur/03-meddelanden.md"));
		final var section = document.substring(document.indexOf("## 3.1 "), document.indexOf("## 3.2 "));
		final var start = section.indexOf("```json") + "```json".length();
		final var json = section.substring(start, section.indexOf("```", start));
		final var example = STRICT_JSON_MAPPER.readValue(json, ObjectMessage.class);

		assertThat(VALIDATOR.validate(example)).isEmpty();
		// Only the types, since a time is written back in UTC
		assertThatJson(JSON_MAPPER.writeValueAsString(example)).when(IGNORING_VALUES).isEqualTo(json);
	}

	@Test
	void errandDeleteWithOnlyTheRequiredFieldsIsValid() {
		final var message = JSON_MAPPER.createObjectNode()
			.put("operation", "DELETE")
			.put("objectType", "ERRAND")
			.put("municipalityId", "2281")
			.put("objectId", "f0882f1d-06bc-47fd-b017-1d8307f5ce95")
			.put("version", 12);

		assertThat(VALIDATOR.validate(toMessage(message))).isEmpty();
	}

	@ParameterizedTest(name = "{1} = {2}")
	@MethodSource("invalidValues")
	void invalidValue(final String parent, final String field, final String value, final String path, final String violation) {
		final var message = readMessage();
		final var node = (ObjectNode) message.at(parent);
		if (value == null) {
			node.putNull(field);
		} else {
			node.put(field, value);
		}

		assertThat(VALIDATOR.validate(toMessage(message))).extracting(MessageValidationTest::pathAndMessage).containsExactly(tuple(path, violation));
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = {
		"/activities", "/parties", "/parties/0/roles", "/parties/0/addresses", "/parties/0/contactChannels"
	})
	void nullInList(final String list) {
		final var message = readMessage();
		((ArrayNode) message.at(list)).set(0, JSON_MAPPER.nullNode());

		final var path = list.substring(1).replace("/0/", "[0].") + "[0].<list element>";
		assertThat(VALIDATOR.validate(toMessage(message))).extracting(MessageValidationTest::pathAndMessage).containsExactly(tuple(path, "must not be null"));
	}

	@ParameterizedTest(name = "{0}.{1}")
	@MethodSource("maxLengths")
	void valueIsValidUpToItsMaxLength(final String schema, final String field, final String path, final int minLength, final int maxLength) {
		final var atLimit = readMessage();
		((ObjectNode) atLimit.at(FIXTURE_PATHS.get(schema))).put(field, "x".repeat(maxLength));
		final var overLimit = readMessage();
		((ObjectNode) overLimit.at(FIXTURE_PATHS.get(schema))).put(field, "x".repeat(maxLength + 1));

		assertThat(VALIDATOR.validate(toMessage(atLimit))).isEmpty();
		assertThat(VALIDATOR.validate(toMessage(overLimit))).extracting(MessageValidationTest::pathAndMessage)
			.containsExactly(tuple(path, "size must be between " + minLength + " and " + maxLength));
	}

	/**
	 * A property that gets a maxLength in the contract fails here until maxLengths() has it. The limit of roles[] is on the
	 * items of the list, and has tests of its own.
	 */
	@Test
	void everyMaxLengthInTheContractHasATestCase() {
		final var schemas = YAML_MAPPER.readTree(ResourceUtils.asString(new ClassPathResource("api/party-overview-messages.yaml"))).at("/components/schemas");
		final var inContract = schemas.properties().stream()
			.flatMap(schema -> schema.getValue().path("properties").properties().stream()
				.filter(property -> property.getValue().has("maxLength"))
				.map(property -> schema.getKey() + "." + property.getKey() + " = " + property.getValue().get("maxLength").intValue()))
			.toList();

		assertThat(maxLengths().map(Arguments::get).map(arguments -> arguments[0] + "." + arguments[1] + " = " + arguments[4]))
			.containsExactlyInAnyOrderElementsOf(inContract);
	}

	@ParameterizedTest(name = "{0} characters")
	@ValueSource(ints = {
		2, 32
	})
	void namespaceAtItsLimitIsValid(final int length) {
		final var message = readMessage().put("namespace", "x".repeat(length));

		assertThat(VALIDATOR.validate(toMessage(message))).isEmpty();
	}

	@Test
	void missingActivityTypeBreaksTheRequiredAndTheBlankRule() {
		final var message = readMessage();
		((ObjectNode) message.at("/activities/0")).remove("type");

		assertThat(VALIDATOR.validate(toMessage(message))).extracting(MessageValidationTest::pathAndMessage)
			.containsExactlyInAnyOrder(tuple("activities[0].type", NOT_NULL), tuple("activities[0].type", "must not be blank"));
	}

	@Test
	void emptyObjectIdBreaksTheLengthAndTheBlankRule() {
		final var message = readMessage().put("objectId", "");

		assertThat(VALIDATOR.validate(toMessage(message))).extracting(MessageValidationTest::pathAndMessage)
			.containsExactlyInAnyOrder(tuple("objectId", "size must be between 1 and 255"), tuple("objectId", "must not be blank"));
	}

	/**
	 * party-overview skips a channel whose value is empty after trimming, so it must not dead-letter the message.
	 */
	@ParameterizedTest(name = "\"{0}\"")
	@ValueSource(strings = {
		"", "   "
	})
	void emptyChannelValueIsValid(final String value) {
		final var message = readMessage();
		((ObjectNode) message.at("/parties/0/contactChannels/0")).put("value", value);

		assertThat(VALIDATOR.validate(toMessage(message))).isEmpty();
	}

	@Test
	void tenAddressesAreValid() {
		final var message = readMessage();
		final var addresses = (ArrayNode) message.at("/parties/0/addresses");
		IntStream.range(0, 9).forEach(_ -> addresses.add(addresses.get(0).deepCopy()));

		assertThat(VALIDATOR.validate(toMessage(message))).isEmpty();
	}

	@Test
	void moreThanTenAddresses() {
		final var message = readMessage();
		final var addresses = (ArrayNode) message.at("/parties/0/addresses");
		IntStream.range(0, 10).forEach(_ -> addresses.add(addresses.get(0).deepCopy()));

		assertThat(VALIDATOR.validate(toMessage(message))).extracting(MessageValidationTest::pathAndMessage)
			.containsExactly(tuple("parties[0].addresses", "size must be between 0 and 10"));
	}

	@Test
	void roleAsLongAsTheContractAllowsIsValid() {
		final var message = readMessage();
		((ArrayNode) message.at("/parties/0/roles")).set(0, "x".repeat(roleMaxLength()));

		assertThat(VALIDATOR.validate(toMessage(message))).isEmpty();
	}

	@Test
	void roleLongerThanTheContractAllows() {
		final var maxLength = roleMaxLength();
		final var message = readMessage();
		((ArrayNode) message.at("/parties/0/roles")).set(0, "x".repeat(maxLength + 1));

		assertThat(VALIDATOR.validate(toMessage(message))).extracting(MessageValidationTest::pathAndMessage)
			.containsExactly(tuple("parties[0].roles[0].<list element>", "size must be between 0 and " + maxLength));
	}

	private static Stream<Arguments> invalidValues() {
		return Stream.of(
			arguments("", "operation", null, "operation", NOT_NULL),
			arguments("", "objectType", null, "objectType", NOT_NULL),
			arguments("", "municipalityId", null, "municipalityId", NOT_NULL),
			arguments("", "municipalityId", "9999", "municipalityId", "not a valid municipality ID"),
			arguments("", "namespace", "x", "namespace", "must match \"^[\\w-]{2,32}$\""),
			arguments("", "namespace", "x".repeat(33), "namespace", "must match \"^[\\w-]{2,32}$\""),
			arguments("", "namespace", "CONTACT CENTER", "namespace", "must match \"^[\\w-]{2,32}$\""),
			arguments("", "version", null, "version", NOT_NULL),
			arguments("/activities/0", "type", " ", "activities[0].type", "must not be blank"),
			arguments("/activities/0", "occurredAt", null, "activities[0].occurredAt", NOT_NULL),
			arguments("/parties/0/addresses/0", "type", null, "parties[0].addresses[0].type", NOT_NULL),
			arguments("/parties/0/contactChannels/0", "type", null, "parties[0].contactChannels[0].type", NOT_NULL),
			arguments("/parties/0/contactChannels/0", "value", null, "parties[0].contactChannels[0].value", NOT_NULL));
	}

	/**
	 * The maximum lengths in §3.1, each with the minimum length that its @Size message names.
	 */
	private static Stream<Arguments> maxLengths() {
		return Stream.of(
			arguments("ObjectMessage", "objectId", "objectId", 1, 255),
			arguments("Activity", "type", "activities[0].type", 1, 64),
			arguments("Activity", "description", "activities[0].description", 0, 1024),
			arguments("PerformedBy", "type", "activities[0].performedBy.type", 0, 32),
			arguments("PerformedBy", "value", "activities[0].performedBy.value", 0, 255),
			arguments("ObjectDetails", "reference", "object.reference", 0, 255),
			arguments("ObjectDetails", "title", "object.title", 0, 512),
			arguments("ObjectDetails", "category", "object.category", 0, 255),
			arguments("ObjectDetails", "status", "object.status", 0, 255),
			arguments("Party", "name", "parties[0].name", 0, 255),
			arguments("Address", "careOf", "parties[0].addresses[0].careOf", 0, 255),
			arguments("Address", "street", "parties[0].addresses[0].street", 0, 255),
			arguments("Address", "postalCode", "parties[0].addresses[0].postalCode", 0, 16),
			arguments("Address", "city", "parties[0].addresses[0].city", 0, 255),
			arguments("Address", "country", "parties[0].addresses[0].country", 0, 255),
			arguments("ContactChannel", "value", "parties[0].contactChannels[0].value", 0, 255));
	}

	private static Tuple pathAndMessage(final ConstraintViolation<ObjectMessage> violation) {
		return tuple(violation.getPropertyPath().toString(), violation.getMessage());
	}

	private static ObjectNode readMessage() {
		return (ObjectNode) JSON_MAPPER.readTree(ResourceUtils.asString(new ClassPathResource("message/full-message.json")));
	}

	/**
	 * The generated classes leave out the rules on the items of an array, so MessageValidationConfiguration repeats this
	 * limit. Read from the contract, so that the tests follow the document.
	 */
	private static int roleMaxLength() {
		return YAML_MAPPER.readTree(ResourceUtils.asString(new ClassPathResource("api/party-overview-messages.yaml")))
			.at("/components/schemas/Party/properties/roles/items/maxLength")
			.intValue();
	}

	private static ObjectMessage toMessage(final ObjectNode message) {
		return JSON_MAPPER.treeToValue(message, ObjectMessage.class);
	}
}
