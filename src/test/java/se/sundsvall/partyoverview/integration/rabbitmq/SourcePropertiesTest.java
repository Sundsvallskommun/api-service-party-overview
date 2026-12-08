package se.sundsvall.partyoverview.integration.rabbitmq;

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
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.iterable;
import static org.assertj.core.api.InstanceOfAssertFactories.type;
import static org.springframework.core.env.StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME;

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

	@Test
	void bindsANameOf64Characters() {
		final var source = "A".repeat(64);
		runner.withPropertyValues("integration.sources." + source + "=q1")
			.run(context -> assertThat(context.getBean(SourceProperties.class).sources()).containsOnlyKeys(source));
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"LEGAL_ENTITY", "REST"
	})
	void failsForAReservedName(final String source) {
		runner.withPropertyValues("integration.sources.CONTRACT=q1", "integration.sources." + source + "=q2")
			.run(context -> assertThatTheValidationError(context)
				.extracting(FieldError::getField, FieldError::getDefaultMessage)
				.containsExactly("withoutReservedNames", "LEGAL_ENTITY and REST are reserved for the contact rows and cannot name a source"));
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"byggr", "rest", "Legal_Entity", "1A", "_A"
	})
	void failsForANameThatIsNotUpperCase(final String source) {
		runner.withPropertyValues("integration.sources." + source + "=q1")
			.run(context -> assertThatTheValidationError(context)
				.extracting(FieldError::getField, FieldError::getCode)
				.containsExactly("sources[" + source + "]", "Pattern"));
	}

	@Test
	void failsForANameOver64Characters() {
		final var source = "A".repeat(65);
		runner.withPropertyValues("integration.sources." + source + "=q1")
			.run(context -> assertThatTheValidationError(context)
				.extracting(FieldError::getField, FieldError::getCode)
				.containsExactly("sources[" + source + "]", "Pattern"));
	}

	@Test
	void failsForASourceFromAnEnvironmentVariable() {
		// Spring Boot lower-cases map keys bound from environment variables
		runner.withInitializer(context -> context.getEnvironment().getPropertySources()
			.replace(SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, new SystemEnvironmentPropertySource(SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
				Map.of("INTEGRATION_SOURCES_BYGGR", "q1"))))
			.run(context -> assertThatTheValidationError(context)
				.extracting(FieldError::getField, FieldError::getCode)
				.containsExactly("sources[byggr]", "Pattern"));
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"q1", "Q1"
	})
	void failsForTwoSourcesWithTheSameQueue(final String queue) {
		runner.withPropertyValues("integration.sources.CONTRACT=q1", "integration.sources.CASE_DATA=" + queue)
			.run(context -> assertThatTheValidationError(context)
				.extracting(FieldError::getField, FieldError::getDefaultMessage)
				.containsExactly("withoutSharedQueues", "Two sources cannot have the same queue, in any letter case"));
	}

	private static ObjectAssert<FieldError> assertThatTheValidationError(final AssertableApplicationContext context) {
		return assertThat(context).getFailure().rootCause()
			.asInstanceOf(type(BindValidationException.class))
			.extracting(BindValidationException::getValidationErrors, iterable(ObjectError.class))
			.singleElement(type(FieldError.class));
	}
}
