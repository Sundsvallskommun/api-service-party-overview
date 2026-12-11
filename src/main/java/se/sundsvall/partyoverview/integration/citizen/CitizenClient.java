package se.sundsvall.partyoverview.integration.citizen;

import generated.se.sundsvall.citizen.CitizenExtended;
import generated.se.sundsvall.citizen.PersonGuidBatch;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.util.List;
import java.util.Optional;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import se.sundsvall.partyoverview.integration.citizen.configuration.CitizenConfiguration;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static se.sundsvall.partyoverview.integration.citizen.configuration.CitizenConfiguration.CLIENT_ID;

/**
 * Citizen v3. {@link CitizenConfiguration} adds {@code ShowClassified=true} to every call, so that persons with
 * protected personal data are not left out of the answer.
 */
@FeignClient(name = CLIENT_ID, url = "${integration.citizen.url}", configuration = CitizenConfiguration.class)
@CircuitBreaker(name = CLIENT_ID)
public interface CitizenClient {

	/**
	 * @param  municipalityId          the municipality
	 * @param  personalIdentityNumbers personal identity numbers with 12 digits, in the body
	 * @return                         one element per number, with the personId when {@code success} is true
	 */
	@PostMapping(path = "/{municipalityId}/guid/batch", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	List<PersonGuidBatch> getPersonIds(@PathVariable String municipalityId, @RequestBody List<String> personalIdentityNumbers);

	/**
	 * @param  municipalityId the municipality
	 * @param  personId       the person's partyId
	 * @return                the person, or empty when Citizen answers 204
	 */
	@GetMapping(path = "/{municipalityId}/{personId}", produces = APPLICATION_JSON_VALUE)
	Optional<CitizenExtended> getCitizen(@PathVariable String municipalityId, @PathVariable String personId);

	/**
	 * @param  municipalityId the municipality
	 * @param  personIds      the persons' partyIds, in the body
	 * @return                the persons that Citizen has
	 */
	@PostMapping(path = "/{municipalityId}/batch", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	List<CitizenExtended> getCitizens(@PathVariable String municipalityId, @RequestBody List<String> personIds);
}
