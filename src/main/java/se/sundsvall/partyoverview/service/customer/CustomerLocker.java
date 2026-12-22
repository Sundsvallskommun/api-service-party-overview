package se.sundsvall.partyoverview.service.customer;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.service.model.LockKey;

import static java.util.stream.Collectors.toSet;
import static org.springframework.transaction.annotation.Propagation.MANDATORY;

/**
 * Locks several customers with {@code FOR UPDATE} in the order of {@link LockKey}, so that two writes that lock the
 * same customers cannot deadlock (§3.3). Must be called in a transaction, before any person's row in
 * {@code registry_person} is locked.
 */
@Component
@Transactional(propagation = MANDATORY)
public class CustomerLocker {

	private final CustomerRepository customerRepository;

	public CustomerLocker(final CustomerRepository customerRepository) {
		this.customerRepository = customerRepository;
	}

	/**
	 * Locks the customers that exist.
	 *
	 * @param  keys the customers to lock, in any order
	 * @return      the customers that exist, by key, in the order they were locked
	 */
	public Map<LockKey, CustomerEntity> lock(final Collection<LockKey> keys) {
		return lock(keys, _ -> Optional.empty());
	}

	/**
	 * Locks the customers that exist, and lets the caller create those that are missing when their turn in the order
	 * comes.
	 *
	 * @param  keys      the customers to lock, in any order
	 * @param  onMissing gives the customer to use for a key without one, or empty to leave it out
	 * @return           the customers that exist or were created, by key, in the order they were locked
	 */
	public Map<LockKey, CustomerEntity> lock(final Collection<LockKey> keys, final Function<LockKey, Optional<CustomerEntity>> onMissing) {
		final var locked = new LinkedHashMap<LockKey, CustomerEntity>();
		new TreeSet<>(keys).forEach(key -> customerRepository.findForUpdateByMunicipalityIdAndPartyId(key.municipalityId(), key.partyId())
			.or(() -> onMissing.apply(key))
			.ifPresent(customer -> locked.put(key, customer)));
		return locked;
	}

	/**
	 * Reads which customers point at the persons in the population register, without locking them.
	 *
	 * @param  registryPartyIds the persons' partyIds
	 * @return                  the customers in every municipality that point at any of the persons
	 */
	public Set<LockKey> keysPointingAt(final Collection<String> registryPartyIds) {
		if (registryPartyIds.isEmpty()) {
			return Set.of();
		}
		return customerRepository.findKeysByRegistryPartyIdIn(registryPartyIds).stream().map(LockKey::of).collect(toSet());
	}
}
