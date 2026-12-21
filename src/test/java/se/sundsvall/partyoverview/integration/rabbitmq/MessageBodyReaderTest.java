package se.sundsvall.partyoverview.integration.rabbitmq;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.core.io.ClassPathResource;
import se.sundsvall.dept44.util.ResourceUtils;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import static java.nio.charset.StandardCharsets.UTF_8;
import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MessageBodyReaderTest {

	/**
	 * A mapper with Jackson's defaults. MessageIT reads with the service's own, which dept44 configures.
	 */
	private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

	private final MessageBodyReader reader = new MessageBodyReader(JSON_MAPPER);

	@Test
	void readsTheWholeMessage() {
		final var message = fixture();

		final var read = reader.read(bytes(message));

		assertThatJson(JSON_MAPPER.writeValueAsString(read)).isEqualTo(message);
	}

	/**
	 * Also when the service's mapper fails on an unknown field, which Jackson does not by default.
	 */
	@Test
	void ignoresAnUnknownField() {
		final var strictReader = new MessageBodyReader(JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build());
		final var message = fixture();
		message.put("unknown", "value");
		((ObjectNode) message.at("/parties/0")).put("unknown", 5);

		final var read = strictReader.read(bytes(message));

		assertThat(read.getObjectId()).isEqualTo("f0882f1d-06bc-47fd-b017-1d8307f5ce95");
		assertThat(read.getParties().getFirst().getPartyId()).isEqualTo(UUID.fromString("8e2c9f0b-5a3d-4c11-9d0e-2f1b7a6c4d21"));
	}

	@Test
	void readsAPartyIdInUpperCase() {
		final var message = fixture();
		((ObjectNode) message.at("/parties/0")).put("partyId", "8E2C9F0B-5A3D-4C11-9D0E-2F1B7A6C4D21");

		final var read = reader.read(bytes(message));

		assertThat(read.getParties().getFirst().getPartyId()).isEqualTo(UUID.fromString("8e2c9f0b-5a3d-4c11-9d0e-2f1b7a6c4d21"));
	}

	@Test
	void readsATimestampWithAnOffset() {
		final var message = fixture();
		message.put("sourceModified", "2026-11-20T10:15:30+01:00");

		final var read = reader.read(bytes(message));

		assertThat(read.getSourceModified()).isAtSameInstantAs(OffsetDateTime.parse("2026-11-20T09:15:30Z"));
	}

	/**
	 * One field of the fixture is replaced by a value of the wrong type, given as JSON, and the reason names the field and
	 * what it must be, but not the value.
	 */
	@ParameterizedTest(name = "{0}/{1} = {2}")
	@CsvSource(delimiter = '|', textBlock = """
		'' | 'version' | '"5"' | '/version' | 'an integer'
		'' | 'version' | '5.5' | '/version' | 'an integer'
		'' | 'version' | '12.0' | '/version' | 'an integer'
		'' | 'version' | 'true' | '/version' | 'an integer'
		'' | 'version' | '""' | '/version' | 'an integer'
		'' | 'version' | '" "' | '/version' | 'an integer'
		'' | 'sourceModified' | '1700000000' | '/sourceModified' | 'a timestamp in ISO 8601 with an offset'
		'' | 'sourceModified' | '"1700000000"' | '/sourceModified' | 'a timestamp in ISO 8601 with an offset'
		'' | 'sourceModified' | '"2026-12-16T10:00:00"' | '/sourceModified' | 'a timestamp in ISO 8601 with an offset'
		'/activities/0' | 'occurredAt' | '1700000000' | '/activities/0/occurredAt' | 'a timestamp in ISO 8601 with an offset'
		'/object' | 'sourceCreated' | '"1700000000"' | '/object/sourceCreated' | 'a timestamp in ISO 8601 with an offset'
		'/object' | 'validFrom' | '20261216' | '/object/validFrom' | 'a date in ISO 8601 without a time'
		'/object' | 'validFrom' | '[2026,12,16]' | '/object/validFrom' | 'a date in ISO 8601 without a time'
		'/object' | 'validFrom' | '[]' | '/object/validFrom' | 'a date in ISO 8601 without a time'
		'/object' | 'validTo' | '"2026-12-31T23:00:00Z"' | '/object/validTo' | 'a date in ISO 8601 without a time'
		'/object' | 'validTo' | '" 2027-12-31"' | '/object/validTo' | 'a date in ISO 8601 without a time'
		'' | 'objectId' | '123' | '/objectId' | 'a string'
		'' | 'municipalityId' | '2281' | '/municipalityId' | 'a string'
		'' | 'namespace' | 'true' | '/namespace' | 'a string'
		'/parties/0' | 'roles' | '[5]' | '/parties/0/roles/0' | 'a string'
		'/parties/0' | 'partyId' | '"1-2-3-4-5"' | '/parties/0/partyId' | 'a UUID with 36 characters and hyphens'
		'/parties/0' | 'partyId' | '""' | '/parties/0/partyId' | 'a UUID with 36 characters and hyphens'
		'/parties/0' | 'partyId' | '"9HrBC1jMQ3KlZw4CssPUeQ=="' | '/parties/0/partyId' | 'a UUID with 36 characters and hyphens'
		'/parties/0' | 'partyId' | '"9HrBC1jMQ3KlZw4CssPUeQ"' | '/parties/0/partyId' | 'a UUID with 36 characters and hyphens'
		'/parties/0' | 'partyId' | '5' | '/parties/0/partyId' | 'a UUID with 36 characters and hyphens'
		'/parties/0' | 'partyId' | '"zzzzzzzz-zzzz-zzzz-zzzz-zzzzzzzzzzzz"' | '/parties/0/partyId' | 'a UUID with 36 characters and hyphens'
		'/parties/0' | 'partyId' | '"+e2c9f0b-5a3d-4c11-9d0e-2f1b7a6c4d21"' | '/parties/0/partyId' | 'a UUID with 36 characters and hyphens'
		'' | 'objectType' | '"INVOICE_X"' | '/objectType' | 'one of the contract''s values'
		""")
	void failsForAValueOfTheWrongType(final String parent, final String field, final String json, final String path, final String expected) {
		final var message = fixture();
		((ObjectNode) message.at(parent)).set(field, JSON_MAPPER.readTree(json));

		final var body = bytes(message);

		assertThatThrownBy(() -> reader.read(body))
			.isInstanceOf(AmqpRejectAndDontRequeueException.class)
			.hasMessage("The body breaks the message contract at " + path + ", which must be " + expected)
			.hasNoCause();
	}

	/**
	 * Jackson quotes the value it could not read, and a stack trace is not masked, so the exception names the field only.
	 */
	@Test
	void leavesTheValueOutOfTheException() {
		final var message = fixture();
		((ObjectNode) message.at("/parties/0")).put("legalId", 199001011234L);

		final var body = bytes(message);

		assertThatThrownBy(() -> reader.read(body))
			.isInstanceOf(AmqpRejectAndDontRequeueException.class)
			.hasMessage("The body breaks the message contract at /parties/0/legalId, which must be a string")
			.hasNoCause()
			.satisfies(exception -> assertThat(exception.toString()).doesNotContain("199001011234"));
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"", "[]", "not json", "{\"operation\": "
	})
	void failsForABodyThatIsNotAnObject(final String body) {
		final var bytes = body.getBytes(UTF_8);

		assertThatThrownBy(() -> reader.read(bytes))
			.isInstanceOf(AmqpRejectAndDontRequeueException.class)
			.hasMessageStartingWith("The body breaks the message contract")
			.hasNoCause();
	}

	@Test
	void failsForANullBody() {
		final var bytes = "null".getBytes(UTF_8);

		assertThatThrownBy(() -> reader.read(bytes))
			.isInstanceOf(AmqpRejectAndDontRequeueException.class)
			.hasMessage("The body is null");
	}

	private static ObjectNode fixture() {
		return (ObjectNode) JSON_MAPPER.readTree(ResourceUtils.asString(new ClassPathResource("message/full-message.json")));
	}

	private static byte[] bytes(final JsonNode message) {
		return JSON_MAPPER.writeValueAsBytes(message);
	}
}
