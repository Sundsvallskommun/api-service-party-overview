package se.sundsvall.partyoverview.service.configuration;

import java.time.Duration;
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
 * Binds {@code protection} from application.yml, as the application does.
 */
class ProtectionPropertiesTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		// The junit profile replaces the default profile, so a local application-default.yml is not read
		.withPropertyValues("spring.profiles.active=junit")
		.withInitializer(new ConfigDataApplicationContextInitializer())
		.withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
		.withUserConfiguration(Config.class);

	@Test
	void theDefaultsAreFromApplicationYml() {
		runner.run(context -> {
			final var properties = context.getBean(ProtectionProperties.class);
			assertThat(properties).isEqualTo(new ProtectionProperties(100, Period.ofDays(7), Period.ofDays(30), Duration.ofHours(30)));
			assertThat(properties.profileRefreshDays()).isEqualTo(30);
		});
	}

	@ParameterizedTest
	@CsvSource({
		"P1D, 1", "P365D, 365", "7d, 7"
	})
	void aWholeNumberOfDaysIsAnInterval(final String value, final int days) {
		runner.withPropertyValues("protection.profile-refresh-interval=" + value)
			.run(context -> assertThat(context.getBean(ProtectionProperties.class).profileRefreshDays()).isEqualTo(days));
	}

	@Test
	void aBackoffOfZeroCallsLegalEntityEveryNight() {
		runner.withPropertyValues("protection.legal-entity-not-found-backoff=P0D")
			.run(context -> assertThat(context.getBean(ProtectionProperties.class).legalEntityNotFoundBackoff()).isEqualTo(Period.ZERO));
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"protection.profile-refresh-interval=P1M", "protection.profile-refresh-interval=P1Y", "protection.profile-refresh-interval=P0D",
		"protection.profile-refresh-interval=P-1D", "protection.profile-refresh-interval=P1M2D", "protection.profile-refresh-interval=PT24H",
		"protection.profile-refresh-interval=", "protection.batch-size=0", "protection.legal-entity-not-found-backoff=P-1D",
		"protection.legal-entity-not-found-backoff=", "protection.unhealthy-after=PT0S", "protection.unhealthy-after=-PT1H", "protection.unhealthy-after="
	})
	void anInvalidValueStopsTheStart(final String property) {
		runner.withPropertyValues(property)
			.run(context -> assertThat(context).hasFailed());
	}

	@EnableConfigurationProperties(ProtectionProperties.class)
	static class Config {
	}
}
