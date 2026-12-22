package se.sundsvall.partyoverview.integration.rabbitmq.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import se.sundsvall.dept44.rabbitmq.TransientFailures;
import se.sundsvall.partyoverview.integration.exception.IntegrationOutageException;

/**
 * The split between the failures that the listeners retry and those that are dead-lettered at once.
 */
@Configuration
class TransientFailuresConfiguration {

	/**
	 * dept44's split, with an {@link IntegrationOutageException} from Citizen or LegalEntity as:
	 * <ul>
	 * <li>an outage without a cause, a 408 or 429. Without it, such a 4xx would be dead-lettered at once.</li>
	 * <li>a server error with an I/O error that dept44 does not count as an outage, such as a body that is cut off
	 * ({@code ProtocolException}) or a TLS error. Without it, it would be dead-lettered at once.</li>
	 * </ul>
	 * An outage wins over a server error, so a timeout or a connection that fails stays an outage.
	 *
	 * @return the split that the starter's retry and recoverer follow
	 */
	@Bean
	TransientFailures transientFailures() {
		return TransientFailures.defaults()
			.withOutage(failure -> failure instanceof IntegrationOutageException && failure.getCause() == null)
			.withServerError(IntegrationOutageException.class::isInstance);
	}
}
