package se.sundsvall.partyoverview.api.validation.impl;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import se.sundsvall.partyoverview.api.model.CustomerLookup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class ValidLegalIdConstraintValidatorTest {

	private static final String MESSAGE = "must be a personal identity number with 12 digits for PRIVATE, or for ENTERPRISE an organization number with 10 digits "
		+ "or a sole trader's personal identity number with 10 or 12 digits, written without a hyphen and with a right check digit";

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
	@MethodSource("validLookups")
	void validLegalId(final String partyType, final String legalId) {
		assertThat(validator.validate(CustomerLookup.create().withPartyType(partyType).withLegalId(legalId))).isEmpty();
	}

	private static Stream<Arguments> validLookups() {
		return Stream.of(
			arguments("PRIVATE", "191212121212"),
			arguments("ENTERPRISE", "5563793586"));
	}

	@ParameterizedTest
	@MethodSource("invalidLookups")
	void invalidLegalId(final String partyType, final String legalId) {
		final var violations = validator.validate(CustomerLookup.create().withPartyType(partyType).withLegalId(legalId));

		assertThat(violations).singleElement().satisfies(violation -> {
			assertThat(violation.getPropertyPath()).hasToString("legalId");
			assertThat(violation.getMessage()).isEqualTo(MESSAGE).doesNotContain(legalId);
		});
	}

	private static Stream<Arguments> invalidLookups() {
		return Stream.of(
			// A personal identity number with 10 digits is not enough for PRIVATE
			arguments("PRIVATE", "1212121212"),
			arguments("ENTERPRISE", "5563793587"));
	}

	@ParameterizedTest
	@MethodSource("lookupsLeftToOtherConstraints")
	void leavesMissingAndUnknownValuesToTheirOwnConstraints(final String partyType, final String legalId, final String property) {
		final var violations = validator.validate(CustomerLookup.create().withPartyType(partyType).withLegalId(legalId));

		assertThat(violations).extracting(ConstraintViolation::getPropertyPath).map(Object::toString).containsExactly(property);
	}

	private static Stream<Arguments> lookupsLeftToOtherConstraints() {
		return Stream.of(
			arguments("PRIVATE", null, "legalId"),
			arguments("PRIVATE", " ", "legalId"),
			arguments(null, "5563793586", "partyType"),
			arguments("UNKNOWN", "5563793586", "partyType"));
	}
}
