package se.sundsvall.partyoverview.service.configuration;

import java.time.Period;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Binds {@code technical-log} from application.yml, as the application does.
 */
class TechnicalLogPropertiesTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		// The junit profile replaces the default profile, so a local application-default.yml is not read
		.withPropertyValues("spring.profiles.active=junit")
		.withInitializer(new ConfigDataApplicationContextInitializer())
		.withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
		.withUserConfiguration(Config.class);

	@Test
	void theDefaultsAreFiveYearsAndBatchesOfAThousand() {
		runner.run(context -> assertThat(context.getBean(TechnicalLogProperties.class))
			.isEqualTo(new TechnicalLogProperties(Period.ofYears(5), 1000)));
	}

	@ParameterizedTest
	@CsvSource({
		"P18M, P18M", "P2Y6M, P2Y6M", "3y, P3Y"
	})
	void anotherRetentionInTheConfigurationApplies(final String value, final String expected) {
		runner.withPropertyValues("technical-log.retention=" + value, "technical-log.delete-batch-size=50")
			.run(context -> assertThat(context.getBean(TechnicalLogProperties.class))
				.isEqualTo(new TechnicalLogProperties(Period.parse(expected), 50)));
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"technical-log.retention=P0D", "technical-log.retention=P-1Y", "technical-log.retention=", "technical-log.delete-batch-size=0",
		"technical-log.retention=PT1H"
	})
	void anInvalidValueStopsTheStart(final String property) {
		runner.withPropertyValues(property)
			.run(context -> assertThat(context).hasFailed());
	}

	@EnableConfigurationProperties(TechnicalLogProperties.class)
	static class Config {
	}
}
