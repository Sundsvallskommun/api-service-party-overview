package se.sundsvall.partyoverview.api.validation.impl;

import generated.se.sundsvall.partyoverview.ObjectMessage;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import se.sundsvall.partyoverview.api.validation.MessageTestValidator;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * The rules of the message contract that depend on another field. Each case changes a valid ERRAND UPDATE.
 */
class ValidObjectMessageConstraintValidatorTest {

	private static final JsonMapper JSON_MAPPER = new JsonMapper();
	private static final Validator VALIDATOR = MessageTestValidator.create();
	private static final String PARTY_ID = "8e2c9f0b-5a3d-4c11-9d0e-2f1b7a6c4d21";

	private static final String SOURCE_MODIFIED_MISSING = "must not be null when operation is UPDATE";
	private static final String PARTIES_MISSING = "must not be null when operation is UPDATE or objectType is CUSTOMER";
	private static final String OBJECT_ID_MISSING = "must not be null when objectType is not CUSTOMER";
	private static final String NOT_ONE_CUSTOMER = "must contain exactly one party when objectType is CUSTOMER";
	private static final String CUSTOMER_ID_MISSING = "must not be null when objectType is CUSTOMER, operation is DELETE and legalId is missing or blank";
	private static final String NOT_ONE_CONTACT_SETTING = "must contain exactly one party when objectType is CONTACT_SETTING and operation is UPDATE";
	private static final String PARTY_ID_MISSING = "must not be null when objectType is CONTACT_SETTING and operation is UPDATE";
	private static final String PARTY_TYPE_MISSING = "must not be null when partyId or legalId is set";

	@ParameterizedTest(name = "{0}")
	@MethodSource("messages")
	void validate(final String name, final UnaryOperator<ObjectNode> change, final List<Tuple> violations) {
		final var message = JSON_MAPPER.treeToValue(change.apply(errandUpdate()), ObjectMessage.class);

		assertThat(VALIDATOR.validate(message))
			.extracting(ValidObjectMessageConstraintValidatorTest::pathAndMessage)
			.containsExactlyInAnyOrderElementsOf(violations);
	}

	private static Stream<Arguments> messages() {
		return Stream.of(
			arguments("1: UPDATE without sourceModified",
				change(message -> message.without("sourceModified")),
				List.of(tuple("sourceModified", SOURCE_MODIFIED_MISSING))),
			arguments("2: UPDATE without parties",
				change(message -> message.without("parties")),
				List.of(tuple("parties", PARTIES_MISSING))),
			arguments("3: UPDATE with no parties",
				change(message -> message),
				List.of()),
			arguments("4: DELETE without sourceModified and parties",
				change(message -> {
					message.put("operation", "DELETE").without(List.of("sourceModified", "parties"));
					return message;
				}),
				List.of()),
			arguments("5: ERRAND without objectId",
				change(message -> message.without("objectId")),
				List.of(tuple("objectId", OBJECT_ID_MISSING))),
			arguments("6: CONTACT_SETTING DELETE without objectId and parties",
				change(message -> {
					message.put("objectType", "CONTACT_SETTING").put("operation", "DELETE").without(List.of("objectId", "parties"));
					return message;
				}),
				List.of(tuple("objectId", OBJECT_ID_MISSING))),
			arguments("7: CUSTOMER UPDATE without objectId, with one customer",
				change(message -> {
					message.put("objectType", "CUSTOMER").without("objectId");
					message.withArray("parties").addObject().put("partyId", PARTY_ID).put("partyType", "PRIVATE");
					return message;
				}),
				List.of()),
			arguments("8: CUSTOMER DELETE without parties",
				change(message -> {
					message.put("objectType", "CUSTOMER").put("operation", "DELETE").without("parties");
					return message;
				}),
				List.of(tuple("parties", PARTIES_MISSING))),
			arguments("9: CUSTOMER UPDATE with two parties",
				change(message -> {
					message.put("objectType", "CUSTOMER");
					message.withArray("parties").addObject().put("partyId", PARTY_ID).put("partyType", "PRIVATE");
					message.withArray("parties").addObject().put("partyId", PARTY_ID).put("partyType", "PRIVATE");
					return message;
				}),
				List.of(tuple("parties", NOT_ONE_CUSTOMER))),
			arguments("10: CUSTOMER DELETE with no parties",
				change(message -> message.put("objectType", "CUSTOMER").put("operation", "DELETE")),
				List.of(tuple("parties", NOT_ONE_CUSTOMER))),
			arguments("11: CONTACT_SETTING UPDATE with one party with only partyId",
				change(message -> {
					message.put("objectType", "CONTACT_SETTING");
					message.withArray("parties").addObject().put("partyId", PARTY_ID);
					return message;
				}),
				List.of()),
			arguments("12: CONTACT_SETTING UPDATE with two parties",
				change(message -> {
					message.put("objectType", "CONTACT_SETTING");
					message.withArray("parties").addObject().put("partyId", PARTY_ID);
					message.withArray("parties").addObject().put("partyId", PARTY_ID);
					return message;
				}),
				List.of(tuple("parties", NOT_ONE_CONTACT_SETTING))),
			arguments("13: CONTACT_SETTING UPDATE with one party without partyId",
				change(message -> {
					message.put("objectType", "CONTACT_SETTING");
					message.withArray("parties").addObject().put("name", "Anna Andersson");
					return message;
				}),
				List.of(tuple("parties[0].partyId", PARTY_ID_MISSING))),
			arguments("14: CONTACT_SETTING DELETE without parties",
				change(message -> {
					message.put("objectType", "CONTACT_SETTING").put("operation", "DELETE").without("parties");
					return message;
				}),
				List.of()),
			arguments("15: second party with partyId but without partyType",
				change(message -> {
					message.withArray("parties").addObject().put("name", "Anna Andersson");
					message.withArray("parties").addObject().put("partyId", PARTY_ID);
					return message;
				}),
				List.of(tuple("parties[1].partyType", PARTY_TYPE_MISSING))),
			arguments("16: party with legalId but without partyType",
				change(message -> {
					message.withArray("parties").addObject().put("legalId", "5591628136");
					return message;
				}),
				List.of(tuple("parties[0].partyType", PARTY_TYPE_MISSING))),
			arguments("17: party without ids and partyType",
				change(message -> {
					message.withArray("parties").addObject().put("name", "Anna Andersson");
					return message;
				}),
				List.of()),
			arguments("18: without operation and objectType",
				change(message -> message.putNull("operation").putNull("objectType")),
				List.of(tuple("operation", "must not be null"), tuple("objectType", "must not be null"))),
			arguments("19: CONTACT_SETTING UPDATE with a null party",
				change(message -> {
					message.put("objectType", "CONTACT_SETTING");
					message.withArray("parties").addNull();
					return message;
				}),
				List.of(tuple("parties[0].<list element>", "must not be null"))),
			arguments("20: without objectType, with a party with only partyId",
				change(message -> {
					message.putNull("objectType");
					message.withArray("parties").addObject().put("partyId", PARTY_ID);
					return message;
				}),
				List.of(tuple("objectType", "must not be null"))),
			// Skipped by the mapping, not dead-lettered, so they must pass
			arguments("21: CUSTOMER UPDATE whose party has no ids",
				change(message -> {
					message.put("objectType", "CUSTOMER").without("objectId");
					message.withArray("parties").addObject().put("name", "Anna Andersson");
					return message;
				}),
				List.of()),
			arguments("22: CONTACT_SETTING DELETE with two parties without partyId",
				change(message -> {
					message.put("objectType", "CONTACT_SETTING").put("operation", "DELETE");
					message.withArray("parties").addObject().put("name", "Anna Andersson");
					message.withArray("parties").addObject().put("name", "Bertil Bengtsson");
					return message;
				}),
				List.of()),
			arguments("23: party with a malformed legalId and a partyType",
				change(message -> {
					message.withArray("parties").addObject().put("legalId", "123").put("partyType", "PRIVATE");
					return message;
				}),
				List.of()),
			arguments("24: ERRAND with a blank objectId",
				change(message -> message.put("objectId", "   ")),
				List.of(tuple("objectId", "must not be blank"))),
			arguments("25: CUSTOMER with a blank objectId",
				change(message -> {
					message.put("objectType", "CUSTOMER").put("objectId", "   ");
					message.withArray("parties").addObject().put("partyId", PARTY_ID).put("partyType", "PRIVATE");
					return message;
				}),
				List.of(tuple("objectId", "must not be blank"))),
			arguments("26: CUSTOMER UPDATE whose party has partyId but no partyType",
				change(message -> {
					message.put("objectType", "CUSTOMER").without("objectId");
					message.withArray("parties").addObject().put("partyId", PARTY_ID);
					return message;
				}),
				List.of(tuple("parties[0].partyType", PARTY_TYPE_MISSING))),
			arguments("27: ASSET without objectId",
				change(message -> message.put("objectType", "ASSET").without("objectId")),
				List.of(tuple("objectId", OBJECT_ID_MISSING))),
			arguments("28: CONTRACT without objectId",
				change(message -> message.put("objectType", "CONTRACT").without("objectId")),
				List.of(tuple("objectId", OBJECT_ID_MISSING))),
			arguments("29: CUSTOMER UPDATE with no parties",
				change(message -> message.put("objectType", "CUSTOMER").without("objectId")),
				List.of(tuple("parties", NOT_ONE_CUSTOMER))),
			arguments("30: CONTACT_SETTING UPDATE with no parties",
				change(message -> message.put("objectType", "CONTACT_SETTING")),
				List.of(tuple("parties", NOT_ONE_CONTACT_SETTING))),
			// A blank legalId counts as no legalId, so the party needs no partyType
			arguments("31: party with an empty legalId and without partyType",
				change(message -> {
					message.withArray("parties").addObject().put("legalId", "").put("name", "Anna Andersson");
					return message;
				}),
				List.of()),
			arguments("32: party with a blank legalId and without partyType",
				change(message -> {
					message.withArray("parties").addObject().put("legalId", "   ").put("name", "Anna Andersson");
					return message;
				}),
				List.of()),
			// A CUSTOMER DELETE without an id cannot remove the customer, so it is dead-lettered instead of ignored
			arguments("33: CUSTOMER DELETE whose party has no ids",
				change(message -> {
					message.put("objectType", "CUSTOMER").put("operation", "DELETE").without("objectId");
					message.withArray("parties").addObject().put("name", "Anna Andersson");
					return message;
				}),
				List.of(tuple("parties[0].partyId", CUSTOMER_ID_MISSING))),
			arguments("34: CUSTOMER DELETE whose party has a blank legalId",
				change(message -> {
					message.put("objectType", "CUSTOMER").put("operation", "DELETE").without("objectId");
					message.withArray("parties").addObject().put("legalId", "   ").put("partyType", "PRIVATE");
					return message;
				}),
				List.of(tuple("parties[0].partyId", CUSTOMER_ID_MISSING))),
			arguments("35: CUSTOMER DELETE whose party has only legalId",
				change(message -> {
					message.put("objectType", "CUSTOMER").put("operation", "DELETE").without("objectId");
					message.withArray("parties").addObject().put("legalId", "198001011234").put("partyType", "PRIVATE");
					return message;
				}),
				List.of()),
			arguments("36: CUSTOMER DELETE whose party has only partyId",
				change(message -> {
					message.put("objectType", "CUSTOMER").put("operation", "DELETE").without("objectId");
					message.withArray("parties").addObject().put("partyId", PARTY_ID).put("partyType", "PRIVATE");
					return message;
				}),
				List.of()),
			arguments("37: CUSTOMER DELETE with a null party",
				change(message -> {
					message.put("objectType", "CUSTOMER").put("operation", "DELETE").without("objectId");
					message.withArray("parties").addNull();
					return message;
				}),
				List.of(tuple("parties[0].<list element>", "must not be null"))));
	}

	private static UnaryOperator<ObjectNode> change(final UnaryOperator<ObjectNode> change) {
		return change;
	}

	private static ObjectNode errandUpdate() {
		final var message = JSON_MAPPER.createObjectNode()
			.put("operation", "UPDATE")
			.put("objectType", "ERRAND")
			.put("municipalityId", "2281")
			.put("objectId", "1")
			.put("version", 1)
			.put("sourceModified", "2026-11-20T09:15:30.123Z");
		message.putArray("parties");
		return message;
	}

	private static Tuple pathAndMessage(final ConstraintViolation<ObjectMessage> violation) {
		return tuple(violation.getPropertyPath().toString(), violation.getMessage());
	}
}
