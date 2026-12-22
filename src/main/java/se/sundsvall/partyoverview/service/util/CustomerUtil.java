package se.sundsvall.partyoverview.service.util;

import java.util.Locale;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;

/**
 * Reads the customer that a request is about.
 */
public final class CustomerUtil {

	public static final String CUSTOMER_NOT_FOUND = "The customer is not found in the municipality";

	private CustomerUtil() {}

	/**
	 * @param  customerRepository the repository to read with
	 * @param  municipalityId     the municipality
	 * @param  partyId            the customer's partyId, in any case
	 * @return                    the customer
	 * @throws ThrowableProblem   404 when the municipality has no customer with the partyId
	 */
	public static CustomerEntity findCustomer(final CustomerRepository customerRepository, final String municipalityId, final String partyId) {
		return customerRepository.findByMunicipalityIdAndPartyId(municipalityId, partyId.toLowerCase(Locale.ROOT))
			.orElseThrow(() -> Problem.notFound(CUSTOMER_NOT_FOUND));
	}
}
