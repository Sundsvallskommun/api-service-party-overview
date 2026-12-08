package se.sundsvall.partyoverview.integration.rabbitmq;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import java.util.Map;
import org.assertj.core.api.ObjectAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.MapPropertySource;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.iterable;
import static org.assertj.core.api.InstanceOfAssertFactories.type;

class SourcePropertiesTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		.withUserConfiguration(Config.class);

	@EnableConfigurationProperties(SourceProperties.class)
	static class Config {
	}

	@Test
	void bindsTheSourcesAsWritten() {
		runner.withPropertyValues("integration.sources.SUPPORT_MANAGEMENT=q1", "integration.sources.CASE_DATA=q2")
			.run(context -> assertThat(context.getBean(SourceProperties.class).sources())
				.containsExactlyInAnyOrderEntriesOf(Map.of("SUPPORT_MANAGEMENT", "q1", "CASE_DATA", "q2")));
	}

	@Test
	void bindsTheSourcesInApplicationYml() {
		// The junit profile replaces the default profile, so a local application-default.yml is not read
		runner.withPropertyValues("spring.profiles.active=junit")
			.withInitializer(new ConfigDataApplicationContextInitializer())
			.run(context -> assertThat(context.getBean(SourceProperties.class).sources()).containsExactlyInAnyOrderEntriesOf(Map.of(
				"SUPPORT_MANAGEMENT", "api-fabriken.party-overview.support-management",
				"PARTY_ASSETS", "api-fabriken.party-overview.party-assets",
				"CONTRACT", "api-fabriken.party-overview.contract",
				"CASE_DATA", "api-fabriken.party-overview.case-data",
				"BYGGR", "api-fabriken.party-overview.byggr")));
	}

	@Test
	void failsWithoutSources() {
		runner.run(context -> assertThatTheValidationError(context)
			.extracting(FieldError::getField, FieldError::getCode)
			.containsExactly("sources", "NotEmpty"));
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"", "  "
	})
	void failsForASourceWithoutQueue(final String queue) {
		// TestPropertyValues trims values, so the queue comes from a property source of its own
		runner.withInitializer(context -> context.getEnvironment().getPropertySources()
			.addFirst(new MapPropertySource("queue", Map.of("integration.sources.CONTRACT", queue))))
			.run(context -> assertThatTheValidationError(context)
				.extracting(FieldError::getField, FieldError::getCode, FieldError::getRejectedValue)
				.containsExactly("sources[CONTRACT]", "NotBlank", queue));
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"LEGAL_ENTITY", "REST", "rest", "Legal_Entity"
	})
	void failsForAReservedName(final String source) {
		runner.withPropertyValues("integration.sources.CONTRACT=q1", "integration.sources." + source + "=q2")
			.run(context -> assertThatTheValidationError(context)
				.extracting(FieldError::getField, FieldError::getDefaultMessage)
				.containsExactly("withoutReservedNames", "LEGAL_ENTITY and REST are reserved for the contact rows and cannot name a source"));
	}

	@Test
	void failsForSourceNamesDifferingOnlyInCase() {
		// Through dotted keys the binder gives CONTRACT and contract the same queue, so the queue check would fire too. The
		// record is validated directly to pin the name check alone
		try (var factory = Validation.buildDefaultValidatorFactory()) {
			assertThat(factory.getValidator().validate(new SourceProperties(Map.of("CONTRACT", "q1", "contract", "q2"))))
				.singleElement()
				.extracting(violation -> violation.getPropertyPath().toString(), ConstraintViolation::getMessage)
				.containsExactly("withoutNamesDifferingOnlyInCase", "Source names must differ in more than case");
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"q1", "Q1"
	})
	void failsForTwoSourcesWithTheSameQueue(final String queue) {
		runner.withPropertyValues("integration.sources.CONTRACT=q1", "integration.sources.CASE_DATA=" + queue)
			.run(context -> assertThatTheValidationError(context)
				.extracting(FieldError::getField, FieldError::getDefaultMessage)
				.containsExactly("withoutQueuesDifferingOnlyInCase", "Queue names must differ in more than case"));
	}

	private static ObjectAssert<FieldError> assertThatTheValidationError(final AssertableApplicationContext context) {
		return assertThat(context).getFailure().rootCause()
			.asInstanceOf(type(BindValidationException.class))
			.extracting(BindValidationException::getValidationErrors, iterable(ObjectError.class))
			.singleElement(type(FieldError.class));
	}
}
