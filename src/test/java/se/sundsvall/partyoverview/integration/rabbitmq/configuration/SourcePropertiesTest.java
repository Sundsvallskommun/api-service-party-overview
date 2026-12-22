package se.sundsvall.partyoverview.integration.rabbitmq.configuration;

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

	private static final String QUEUE = "integration.queue=q";
	private static final String SUFFIX = "integration.dead-letter-suffix=.dlq";

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		.withUserConfiguration(Config.class);

	@EnableConfigurationProperties(SourceProperties.class)
	static class Config {
	}

	@Test
	void bindsTheQueueAndTheSourcesInApplicationYml() {
		// The junit profile replaces the default profile, so a local application-default.yml is not read
		runner.withPropertyValues("spring.profiles.active=junit")
			.withInitializer(new ConfigDataApplicationContextInitializer())
			.run(context -> {
				final var properties = context.getBean(SourceProperties.class);
				assertThat(properties.queue()).isEqualTo("api-fabriken.party-overview.crm-object");
				assertThat(properties.sources()).containsExactlyInAnyOrder("SUPPORT_MANAGEMENT", "PARTY_ASSETS", "CONTRACT", "CASE_DATA", "BYGGR");
				assertThat(properties.deadLetterSuffix()).isEqualTo(".dlq");
			});
	}

	@Test
	void failsWithoutQueue() {
		runner.withPropertyValues("integration.sources[0]=CONTRACT", SUFFIX)
			.run(context -> assertThatTheValidationError(context)
				.extracting(FieldError::getField, FieldError::getCode)
				.containsExactly("queue", "NotBlank"));
	}

	@Test
	void failsForABlankQueue() {
		final var queue = "  ";
		// TestPropertyValues trims values, so the queue comes from a property source of its own
		runner.withPropertyValues("integration.sources[0]=CONTRACT", SUFFIX)
			.withInitializer(context -> context.getEnvironment().getPropertySources()
				.addFirst(new MapPropertySource("queue", Map.of("integration.queue", queue))))
			.run(context -> assertThatTheValidationError(context)
				.extracting(FieldError::getField, FieldError::getCode, FieldError::getRejectedValue)
				.containsExactly("queue", "NotBlank", queue));
	}

	@Test
	void failsWithoutSources() {
		runner.withPropertyValues(QUEUE, SUFFIX)
			.run(context -> assertThatTheValidationError(context)
				.extracting(FieldError::getField, FieldError::getCode)
				.containsExactly("sources", "NotEmpty"));
	}

	@Test
	void failsWithoutDeadLetterSuffix() {
		runner.withPropertyValues(QUEUE, "integration.sources[0]=CONTRACT")
			.run(context -> assertThatTheValidationError(context)
				.extracting(FieldError::getField, FieldError::getCode)
				.containsExactly("deadLetterSuffix", "NotBlank"));
	}

	@Test
	void bindsASourceListedTwiceOnce() {
		runner.withPropertyValues(QUEUE, SUFFIX, "integration.sources[0]=CONTRACT", "integration.sources[1]=CASE_DATA", "integration.sources[2]=CONTRACT")
			.run(context -> {
				assertThat(context).hasNotFailed();
				assertThat(context.getBean(SourceProperties.class).sources()).containsExactlyInAnyOrder("CONTRACT", "CASE_DATA");
			});
	}

	@Test
	void bindsANameOf64Characters() {
		final var source = "A".repeat(64);
		runner.withPropertyValues(QUEUE, SUFFIX, "integration.sources[0]=" + source)
			.run(context -> assertThat(context.getBean(SourceProperties.class).sources()).containsExactly(source));
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"LEGAL_ENTITY", "REST"
	})
	void failsForAReservedName(final String source) {
		runner.withPropertyValues(QUEUE, SUFFIX, "integration.sources[0]=CONTRACT", "integration.sources[1]=" + source)
			.run(context -> assertThatTheValidationError(context)
				.extracting(FieldError::getField, FieldError::getDefaultMessage)
				.containsExactly("withoutReservedNames", "LEGAL_ENTITY and REST are reserved for the contact rows and cannot name a source"));
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"rest", "Legal_Entity", "1A", "_A", "A-B", "A B", "ÄRENDE"
	})
	void failsForANameThatBreaksTheRule(final String source) {
		runner.withPropertyValues(QUEUE, SUFFIX, "integration.sources[0]=" + source)
			.run(context -> assertThatTheValidationError(context)
				.extracting(FieldError::getField, FieldError::getCode)
				.containsExactly("sources[]", "Pattern"));
	}

	@Test
	void failsForANameOver64Characters() {
		final var source = "A".repeat(65);
		runner.withPropertyValues(QUEUE, SUFFIX, "integration.sources[0]=" + source)
			.run(context -> assertThatTheValidationError(context)
				.extracting(FieldError::getField, FieldError::getCode)
				.containsExactly("sources[]", "Pattern"));
	}

	@Test
	void acceptsASourceFromAnEnvironmentVariable() {
		runner.withPropertyValues(SUFFIX)
			.withInitializer(context -> context.getEnvironment().getPropertySources()
				.replace(SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, new SystemEnvironmentPropertySource(SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
					Map.of("INTEGRATION_SOURCES_0", "BYGGR", "INTEGRATION_QUEUE", "q"))))
			.run(context -> {
				assertThat(context).hasNotFailed();
				assertThat(context.getBean(SourceProperties.class).sources()).containsExactly("BYGGR");
			});
	}

	private static ObjectAssert<FieldError> assertThatTheValidationError(final AssertableApplicationContext context) {
		return assertThat(context).getFailure().rootCause()
			.asInstanceOf(type(BindValidationException.class))
			.extracting(BindValidationException::getValidationErrors, iterable(ObjectError.class))
			.singleElement(type(FieldError.class));
	}
}
