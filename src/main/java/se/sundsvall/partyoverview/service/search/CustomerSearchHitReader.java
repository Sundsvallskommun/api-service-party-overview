package se.sundsvall.partyoverview.service.search;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.partyoverview.api.model.CustomerSearchHit;
import se.sundsvall.partyoverview.integration.db.CustomerAddressRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.CustomerAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.service.customer.ContactReader;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;
import static se.sundsvall.partyoverview.service.mapper.AddressMapper.toAddresses;
import static se.sundsvall.partyoverview.service.mapper.CustomerMapper.toCustomerSearchHit;
import static se.sundsvall.partyoverview.service.util.RegistryPersonUtil.readByPartyId;

/**
 * Reads the hits of a customer search from the database (§6.2), so that they have the values in the database also when
 * a document in the search index is stale.
 */
@Component
public class CustomerSearchHitReader {

	private final CustomerRepository customerRepository;
	private final CustomerAddressRepository customerAddressRepository;
	private final RegistryPersonRepository registryPersonRepository;
	private final ContactReader contactReader;

	public CustomerSearchHitReader(final CustomerRepository customerRepository, final CustomerAddressRepository customerAddressRepository,
		final RegistryPersonRepository registryPersonRepository, final ContactReader contactReader) {
		this.customerRepository = customerRepository;
		this.customerAddressRepository = customerAddressRepository;
		this.registryPersonRepository = registryPersonRepository;
		this.contactReader = contactReader;
	}

	/**
	 * Reads the customers as search hits, with one query per table. A customer that is not in the database is left out.
	 *
	 * @param  municipalityId the customers' municipality
	 * @param  customerIds    the customers' ids, never empty
	 * @param  namespaces     the namespaces whose contact persons count in {@code hasProtectedContacts} besides the global
	 *                        ones, or empty for all
	 * @return                the hits, in the order of the ids
	 */
	@Transactional(readOnly = true)
	public List<CustomerSearchHit> readHits(final String municipalityId, final List<String> customerIds, final Collection<String> namespaces) {
		final var customers = findCustomers(customerIds);
		if (customers.isEmpty()) {
			return List.of();
		}
		final var foundIds = customers.stream().map(CustomerEntity::getId).toList();
		final var persons = readByPartyId(registryPersonRepository, customers.stream().map(CustomerEntity::getRegistryPartyId));
		final var addresses = addressesOf(foundIds);
		final var withProtectedContacts = contactReader.findCustomersWithProtectedContacts(municipalityId, foundIds, namespaces);
		return customers.stream()
			.map(customer -> toCustomerSearchHit(customer,
				customer.getRegistryPartyId() == null ? null : persons.get(customer.getRegistryPartyId()),
				toAddresses(addresses.getOrDefault(customer.getId(), List.of())),
				withProtectedContacts.contains(customer.getId())))
			.toList();
	}

	/**
	 * @return the customers that are in the database, in the order of the ids
	 */
	private List<CustomerEntity> findCustomers(final List<String> customerIds) {
		final var customers = customerRepository.findAllById(customerIds).stream()
			.collect(toMap(CustomerEntity::getId, Function.identity()));
		return customerIds.stream()
			.map(customers::get)
			.filter(Objects::nonNull)
			.toList();
	}

	private Map<String, List<AddressEmbeddable>> addressesOf(final List<String> customerIds) {
		return customerAddressRepository.findByCustomerIdInOrderByAddressStreetAscIdAsc(customerIds).stream()
			.collect(groupingBy(address -> address.getCustomer().getId(), mapping(CustomerAddressEntity::getAddress, toList())));
	}
}
