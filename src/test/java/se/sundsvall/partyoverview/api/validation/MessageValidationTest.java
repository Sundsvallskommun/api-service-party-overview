package se.sundsvall.partyoverview.api.validation;

import generated.se.sundsvall.partyoverview.ObjectMessage;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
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
			arguments("", "objectId", "x".repeat(256), "objectId", "size must be between 1 and 255"),
			arguments("", "version", null, "version", NOT_NULL),
			arguments("/activities/0", "type", " ", "activities[0].type", "must not be blank"),
			arguments("/activities/0", "description", "x".repeat(1025), "activities[0].description", "size must be between 0 and 1024"),
			arguments("/activities/0", "occurredAt", null, "activities[0].occurredAt", NOT_NULL),
			arguments("/activities/0/performedBy", "type", "x".repeat(33), "activities[0].performedBy.type", "size must be between 0 and 32"),
			arguments("/object", "title", "x".repeat(513), "object.title", "size must be between 0 and 512"),
			arguments("/parties/0", "name", "x".repeat(256), "parties[0].name", "size must be between 0 and 255"),
			arguments("/parties/0/addresses/0", "type", null, "parties[0].addresses[0].type", NOT_NULL),
			arguments("/parties/0/addresses/0", "postalCode", "x".repeat(17), "parties[0].addresses[0].postalCode", "size must be between 0 and 16"),
			arguments("/parties/0/contactChannels/0", "type", null, "parties[0].contactChannels[0].type", NOT_NULL),
			arguments("/parties/0/contactChannels/0", "value", null, "parties[0].contactChannels[0].value", NOT_NULL));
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
