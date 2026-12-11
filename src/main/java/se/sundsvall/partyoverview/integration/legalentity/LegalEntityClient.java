package se.sundsvall.partyoverview.integration.legalentity;

import generated.se.sundsvall.legalentity.LegalEntity2;
import generated.se.sundsvall.legalentity.OrganizationEngagements;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.util.Optional;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import se.sundsvall.partyoverview.integration.legalentity.configuration.LegalEntityConfiguration;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.TEXT_PLAIN_VALUE;
import static se.sundsvall.partyoverview.integration.legalentity.configuration.LegalEntityConfiguration.CLIENT_ID;

/**
 * LegalEntity v2. Every call is left out of the payload log by {@code logbook.excluded.paths}, since the URLs hold
 * organization numbers and partyIds, and the answers personal data.
 */
@FeignClient(name = CLIENT_ID, url = "${integration.legalentity.url}", configuration = LegalEntityConfiguration.class)
@CircuitBreaker(name = CLIENT_ID)
public interface LegalEntityClient {

	/**
	 * @param  municipalityId     the municipality
	 * @param  organizationNumber the organization number with 10 digits
	 * @return                    the company's partyId, possibly in quotes
	 */
	@GetMapping(path = "/{municipalityId}/{organizationNumber}/guid", produces = TEXT_PLAIN_VALUE)
	String getPartyId(@PathVariable String municipalityId, @PathVariable String organizationNumber);

	/**
	 * @param  municipalityId the municipality
	 * @param  legalEntityId  the company's partyId
	 * @return                the company, or empty when LegalEntity answers 204
	 */
	@GetMapping(path = "/{municipalityId}/{legalEntityId}", produces = APPLICATION_JSON_VALUE)
	Optional<LegalEntity2> getLegalEntity(@PathVariable String municipalityId, @PathVariable String legalEntityId);

	/**
	 * @param  municipalityId     the municipality
	 * @param  organizationNumber the organization number with 10 digits
	 * @return                    the company's officers, or empty when LegalEntity answers 204
	 */
	@GetMapping(path = "/{municipalityId}/engagements/organization/{organizationNumber}", produces = APPLICATION_JSON_VALUE)
	Optional<OrganizationEngagements> getEngagements(@PathVariable String municipalityId, @PathVariable String organizationNumber);
}
