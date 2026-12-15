package se.sundsvall.partyoverview.service;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.api.model.Customer;
import se.sundsvall.partyoverview.api.model.CustomerLookup;
import se.sundsvall.partyoverview.integration.citizen.CitizenIntegration;
import se.sundsvall.partyoverview.integration.db.model.PartyType;
import se.sundsvall.partyoverview.integration.legalentity.LegalEntityIntegration;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static se.sundsvall.partyoverview.integration.util.IntegrationFailureUtil.isNoAnswer;

/**
 * Looks a customer up on a personal identity number or an organization number. The number is mapped to a partyId with
 * Citizen or LegalEntity, outside any transaction, and is then thrown away. It is never stored, logged or put in a
 * problem.
 */
@Service
public class CustomerLookupService {

	private static final Logger LOG = LoggerFactory.getLogger(CustomerLookupService.class);
	private static final String NO_ANSWER = "%s did not answer, so the customer could not be looked up";
	private static final String REFUSED = "%s refused the call, so the customer could not be looked up";

	private final CitizenIntegration citizenIntegration;
	private final LegalEntityIntegration legalEntityIntegration;
	private final CustomerService customerService;

	public CustomerLookupService(final CitizenIntegration citizenIntegration, final LegalEntityIntegration legalEntityIntegration, final CustomerService customerService) {
		this.citizenIntegration = citizenIntegration;
		this.legalEntityIntegration = legalEntityIntegration;
		this.customerService = customerService;
	}

	/**
	 * Maps the number to a partyId, with Citizen for {@code PRIVATE} and LegalEntity for {@code ENTERPRISE}, and reads the
	 * customer as {@link CustomerService#getCustomer} does. A sole trader is looked up with {@code ENTERPRISE} and the
	 * owner's personal identity number, and the answer is the sole trader, not the owner.
	 *
	 * @param  municipalityId   the municipality
	 * @param  lookup           the number and its party type, validated
	 * @param  namespaces       the namespaces whose contact details are read besides the global ones, or empty for all
	 * @return                  the customer
	 * @throws ThrowableProblem 404 when the number has no partyId or the municipality has no customer with it, 503 when
	 *                          Citizen or LegalEntity does not answer, and 502 when it refuses the call, such as for a
	 *                          missing permission. The reason for a refusal is logged, not put in the problem.
	 */
	public Customer lookup(final String municipalityId, final CustomerLookup lookup, final Collection<String> namespaces) {
		final var partyId = partyIdOf(municipalityId, PartyType.valueOf(lookup.getPartyType()), lookup.getLegalId())
			.orElseThrow(() -> Problem.notFound(CustomerService.CUSTOMER_NOT_FOUND));
		return customerService.getCustomer(municipalityId, partyId, namespaces);
	}

	private Optional<String> partyIdOf(final String municipalityId, final PartyType partyType, final String legalId) {
		return switch (partyType) {
			case PRIVATE -> {
				try {
					yield Optional.ofNullable(citizenIntegration.getPartyIds(municipalityId, List.of(legalId)).get(legalId));
				} catch (final RuntimeException e) {
					throw failureOf(e, CitizenIntegration.NAME);
				}
			}
			case ENTERPRISE -> {
				try {
					yield legalEntityIntegration.getPartyId(municipalityId, legalId);
				} catch (final RuntimeException e) {
					throw failureOf(e, LegalEntityIntegration.NAME);
				}
			}
		};
	}

	/**
	 * Gives the problem for a failed call: 503 when the integration did not answer, and 502 when it refused the call. The
	 * integration's own detail of a refusal is meant for the operators, so it is logged and the problem gets one of its
	 * own.
	 */
	private static RuntimeException failureOf(final RuntimeException failure, final String integration) {
		if (isNoAnswer(failure)) {
			return Problem.valueOf(SERVICE_UNAVAILABLE, NO_ANSWER.formatted(integration));
		}
		if (failure instanceof final ClientProblem refusal) {
			LOG.error("{} refused a customer lookup: {}", integration, refusal.getDetail());
			return Problem.valueOf(BAD_GATEWAY, REFUSED.formatted(integration));
		}
		return failure;
	}
}
