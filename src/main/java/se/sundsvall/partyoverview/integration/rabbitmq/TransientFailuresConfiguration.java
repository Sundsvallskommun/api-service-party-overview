package se.sundsvall.partyoverview.integration.rabbitmq;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import se.sundsvall.dept44.rabbitmq.TransientFailures;
import se.sundsvall.partyoverview.integration.IntegrationOutageException;

/**
 * The split between the failures that the listeners retry and those that are dead-lettered at once.
 */
@Configuration
class TransientFailuresConfiguration {

	/**
	 * dept44's split, with an {@link IntegrationOutageException} without a cause, a 408 or 429 from Citizen or
	 * LegalEntity, as an outage. Without it, such a 4xx would be dead-lettered at once. One with an I/O error as its
	 * cause is left to dept44's split, which makes a timeout an outage and an end of stream a server error.
	 *
	 * @return the split that the starter's retry and recoverer follow
	 */
	@Bean
	TransientFailures transientFailures() {
		return TransientFailures.defaults()
			.withOutage(failure -> failure instanceof IntegrationOutageException && failure.getCause() == null);
	}
}
