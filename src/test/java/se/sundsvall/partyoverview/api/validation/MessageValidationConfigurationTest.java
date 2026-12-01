package se.sundsvall.partyoverview.api.validation;

import generated.se.sundsvall.partyoverview.ObjectMessage;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.core.io.ClassPathResource;
import se.sundsvall.dept44.util.ResourceUtils;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The validator that Spring Boot configures, and that @Valid uses, has the message constraints.
 */
class MessageValidationConfigurationTest {

	private static final JsonMapper JSON_MAPPER = new JsonMapper();

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
		.withUserConfiguration(MessageValidationConfiguration.class);

	@Test
	void autoConfiguredValidatorHasTheFieldConstraints() {
		final var message = readMessage().put("municipalityId", "9999");

		contextRunner.run(context -> assertThat(context.getBean(Validator.class).validate(toMessage(message)))
			.extracting(violation -> violation.getPropertyPath().toString(), ConstraintViolation::getMessage)
			.containsExactly(tuple("municipalityId", "not a valid municipality ID")));
	}

	@Test
	void autoConfiguredValidatorHasTheRulesThatDependOnAnotherField() {
		final var message = readMessage().without("sourceModified");

		contextRunner.run(context -> assertThat(context.getBean(Validator.class).validate(toMessage(message)))
			.extracting(violation -> violation.getPropertyPath().toString(), ConstraintViolation::getMessage)
			.containsExactly(tuple("sourceModified", "must not be null when operation is UPDATE")));
	}

	private static ObjectNode readMessage() {
		return (ObjectNode) JSON_MAPPER.readTree(ResourceUtils.asString(new ClassPathResource("message/full-message.json")));
	}

	private static ObjectMessage toMessage(final ObjectNode message) {
		return JSON_MAPPER.treeToValue(message, ObjectMessage.class);
	}
}
