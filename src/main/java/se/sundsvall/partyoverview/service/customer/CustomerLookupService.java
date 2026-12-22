package se.sundsvall.partyoverview.service.customer;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.api.model.Customer;
import se.sundsvall.partyoverview.api.model.CustomerLookup;
import se.sundsvall.partyoverview.integration.citizen.CitizenIntegration;
import se.sundsvall.partyoverview.integration.db.model.PartyType;
import se.sundsvall.partyoverview.integration.legalentity.LegalEntityIntegration;
import se.sundsvall.partyoverview.service.util.CustomerUtil;

import static se.sundsvall.partyoverview.integration.util.IntegrationFailureUtil.toCallerProblem;

/**
 * Looks a customer up on a personal identity number or an organization number. The number is mapped to a partyId with
 * Citizen or LegalEntity, outside any transaction, and is then thrown away. It is never stored, logged or put in a
 * problem.
 */
@Service
public class CustomerLookupService {

	private static final String CONSEQUENCE = "the customer could not be looked up";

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
			.orElseThrow(() -> Problem.notFound(CustomerUtil.CUSTOMER_NOT_FOUND));
		return customerService.getCustomer(municipalityId, partyId, namespaces);
	}

	private Optional<String> partyIdOf(final String municipalityId, final PartyType partyType, final String legalId) {
		return switch (partyType) {
			case PRIVATE -> {
				try {
					yield Optional.ofNullable(citizenIntegration.getPartyIds(municipalityId, List.of(legalId)).get(legalId));
				} catch (final RuntimeException e) {
					throw toCallerProblem(e, CitizenIntegration.NAME, CONSEQUENCE);
				}
			}
			case ENTERPRISE -> {
				try {
					yield legalEntityIntegration.getPartyId(municipalityId, legalId);
				} catch (final RuntimeException e) {
					throw toCallerProblem(e, LegalEntityIntegration.NAME, CONSEQUENCE);
				}
			}
		};
	}
}
