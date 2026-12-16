package se.sundsvall.partyoverview.api.validation.impl;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import se.sundsvall.partyoverview.api.model.Participant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class ValidParticipantConstraintValidatorTest {

	private static final String MESSAGE = "must have 1-255 characters when it is trimmed, and be a UUID for the type partyId";
	private static final String SMILE = "😀";

	private static ValidatorFactory validatorFactory;
	private static Validator validator;

	@BeforeAll
	static void setUp() {
		validatorFactory = Validation.buildDefaultValidatorFactory();
		validator = validatorFactory.getValidator();
	}

	@AfterAll
	static void tearDown() {
		validatorFactory.close();
	}

	@ParameterizedTest
	@MethodSource("validParticipants")
	void validParticipant(final String type, final String value) {
		assertThat(validator.validate(Participant.create().withType(type).withValue(value))).isEmpty();
	}

	private static Stream<Arguments> validParticipants() {
		return Stream.of(
			arguments("adAccount", "joe01doe"),
			arguments("custom", "Anna Berg"),
			arguments("custom", "v"),
			arguments("custom", " " + "v".repeat(255) + " "),
			arguments("custom", SMILE.repeat(255)),
			arguments("partyId", "81471222-5798-11e9-ae24-57fa13b361e1"),
			arguments("partyId", " 81471222-5798-11E9-AE24-57FA13B361E1 "));
	}

	@ParameterizedTest
	@MethodSource("invalidParticipants")
	void invalidParticipant(final String type, final String value) {
		assertThat(validator.validate(Participant.create().withType(type).withValue(value))).singleElement().satisfies(violation -> {
			assertThat(violation.getPropertyPath()).hasToString("value");
			assertThat(violation.getMessage()).isEqualTo(MESSAGE);
		});
	}

	private static Stream<Arguments> invalidParticipants() {
		return Stream.of(
			arguments("custom", ""),
			arguments("custom", " \t "),
			arguments("custom", "v".repeat(256)),
			arguments("custom", SMILE.repeat(256)),
			arguments("partyId", "joe01doe"),
			arguments("partyId", "1-1-1-1-1"));
	}

	@ParameterizedTest
	@MethodSource("missingFields")
	void missingFieldIsLeftToNotNull(final String type, final String value, final String field) {
		assertThat(validator.validate(Participant.create().withType(type).withValue(value))).singleElement().satisfies(violation -> {
			assertThat(violation.getPropertyPath()).hasToString(field);
			assertThat(violation.getMessage()).isEqualTo("must not be null");
		});
	}

	private static Stream<Arguments> missingFields() {
		return Stream.of(
			arguments("custom", null, "value"),
			arguments(null, "joe01doe", "type"),
			arguments(null, "81471222-5798-11e9-ae24-57fa13b361e1", "type"));
	}
}
