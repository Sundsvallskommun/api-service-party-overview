package se.sundsvall.partyoverview.api.validation;

import generated.se.sundsvall.partyoverview.ObjectMessage;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class MessageValidationTest {

	private static final JsonMapper JSON_MAPPER = new JsonMapper();
	private static final YAMLMapper YAML_MAPPER = new YAMLMapper();
	private static final String NOT_NULL = "must not be null";
	private static final Validator VALIDATOR = MessageTestValidator.create();

	@Test
	void fullMessageIsValid() {
		assertThat(VALIDATOR.validate(toMessage(readMessage()))).isEmpty();
	}

	/**
	 * The example in §3.1 of the architecture documentation, read from the documentation so that the test follows it.
	 */
	@Test
	void exampleInTheArchitectureIsValid() throws IOException {
		final var document = Files.readString(Path.of("docs/arkitektur/03-meddelanden.md"));
		final var section = document.substring(document.indexOf("## 3.1 "), document.indexOf("## 3.2 "));
		final var start = section.indexOf("```json") + "```json".length();
		final var example = JSON_MAPPER.readTree(section.substring(start, section.indexOf("```", start)));

		assertThat(VALIDATOR.validate(toMessage((ObjectNode) example))).isEmpty();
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

	@ParameterizedTest(name = "{0}/{1}")
	@MethodSource("maxLengths")
	void valueAtMaxLengthIsValid(final String parent, final String field, final int minLength, final int maxLength) {
		final var message = readMessage();
		((ObjectNode) message.at(parent)).put(field, "x".repeat(maxLength));

		assertThat(VALIDATOR.validate(toMessage(message))).isEmpty();
	}

	@ParameterizedTest(name = "{0}/{1}")
	@MethodSource("maxLengths")
	void valueOverMaxLength(final String parent, final String field, final int minLength, final int maxLength) {
		final var message = readMessage();
		((ObjectNode) message.at(parent)).put(field, "x".repeat(maxLength + 1));

		final var path = (parent + "/" + field).substring(1).replaceAll("/(\\d+)", "[$1]").replace('/', '.');
		assertThat(VALIDATOR.validate(toMessage(message))).extracting(MessageValidationTest::pathAndMessage)
			.containsExactly(tuple(path, "size must be between " + minLength + " and " + maxLength));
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
	 * The maximum lengths in §3.1, each with the minimum length that its @Size message names. roles[] has tests of its
	 * own, which read the limit from the document.
	 */
	private static Stream<Arguments> maxLengths() {
		return Stream.of(
			arguments("", "objectId", 1, 255),
			arguments("/activities/0", "type", 1, 64),
			arguments("/activities/0", "description", 0, 1024),
			arguments("/activities/0/performedBy", "type", 0, 32),
			arguments("/activities/0/performedBy", "value", 0, 255),
			arguments("/object", "reference", 0, 255),
			arguments("/object", "title", 0, 512),
			arguments("/object", "category", 0, 255),
			arguments("/object", "status", 0, 255),
			arguments("/parties/0", "name", 0, 255),
			arguments("/parties/0/addresses/0", "careOf", 0, 255),
			arguments("/parties/0/addresses/0", "street", 0, 255),
			arguments("/parties/0/addresses/0", "postalCode", 0, 16),
			arguments("/parties/0/addresses/0", "city", 0, 255),
			arguments("/parties/0/addresses/0", "country", 0, 255),
			arguments("/parties/0/contactChannels/0", "value", 0, 255));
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
