package se.sundsvall.partyoverview.service;

import java.util.Collection;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.api.model.Customer;
import se.sundsvall.partyoverview.api.model.Workplace;
import se.sundsvall.partyoverview.integration.db.CustomerAddressRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.service.enterprise.EnterpriseProfileReader;

import static se.sundsvall.partyoverview.service.mapper.AddressMapper.toAddresses;
import static se.sundsvall.partyoverview.service.mapper.CustomerMapper.toCustomer;

/**
 * Reads customers with their own details: addresses, contact details, contact persons and, for a company, its profile
 * and workplaces. Nothing from the customers' engagements is read.
 */
@Service
@Transactional(readOnly = true)
public class CustomerService {

	static final String CUSTOMER_NOT_FOUND = "The customer is not found in the municipality";

	private final CustomerRepository customerRepository;
	private final CustomerAddressRepository customerAddressRepository;
	private final RegistryPersonRepository registryPersonRepository;
	private final ContactReader contactReader;
	private final EnterpriseProfileReader enterpriseProfileReader;

	public CustomerService(final CustomerRepository customerRepository, final CustomerAddressRepository customerAddressRepository, final RegistryPersonRepository registryPersonRepository,
		final ContactReader contactReader, final EnterpriseProfileReader enterpriseProfileReader) {
		this.customerRepository = customerRepository;
		this.customerAddressRepository = customerAddressRepository;
		this.registryPersonRepository = registryPersonRepository;
		this.contactReader = contactReader;
		this.enterpriseProfileReader = enterpriseProfileReader;
	}

	/**
	 * Reads the customer with all its addresses, its own contact details and contact persons by the namespace filter,
	 * Citizen's values for the person it points at and, for a company, its profile.
	 *
	 * @param  municipalityId   the municipality
	 * @param  partyId          the customer's partyId, in any case
	 * @param  namespaces       the namespaces whose contact details are read besides the global ones, or empty for all
	 * @return                  the customer
	 * @throws ThrowableProblem 404 when the municipality has no customer with the partyId
	 */
	public Customer getCustomer(final String municipalityId, final String partyId, final Collection<String> namespaces) {
		final var customer = findCustomer(municipalityId, partyId);
		final var person = customer.getRegistryPartyId() == null ? null : registryPersonRepository.findByPartyId(customer.getRegistryPartyId()).orElse(null);
		final var addresses = toAddresses(customerAddressRepository.findByCustomerIdOrderByAddressStreetAscIdAsc(customer.getId()).stream()
			.map(CustomerAddressEntity::getAddress)
			.toList());
		return toCustomer(customer, person, addresses, contactReader.readOwn(customer, namespaces), enterpriseProfileReader.readProfile(customer.getId()).orElse(null));
	}

	/**
	 * Reads a page of the company's workplaces, the main workplace first and then by name, each with the customer's
	 * protection level.
	 *
	 * @param  municipalityId   the municipality
	 * @param  partyId          the customer's partyId, in any case
	 * @param  pageable         the page
	 * @return                  the page, empty for a private customer and for a company without a profile
	 * @throws ThrowableProblem 404 when the municipality has no customer with the partyId
	 */
	public Page<Workplace> getWorkplaces(final String municipalityId, final String partyId, final Pageable pageable) {
		final var customer = findCustomer(municipalityId, partyId);
		final var protectionLevel = customer.getProtectionLevel().name();
		return enterpriseProfileReader.readWorkplaces(customer.getId(), pageable)
			.map(workplace -> workplace.withProtectionLevel(protectionLevel));
	}

	private CustomerEntity findCustomer(final String municipalityId, final String partyId) {
		return customerRepository.findByMunicipalityIdAndPartyId(municipalityId, partyId.toLowerCase(Locale.ROOT))
			.orElseThrow(() -> Problem.notFound(CUSTOMER_NOT_FOUND));
	}
}
