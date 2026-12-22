package se.sundsvall.partyoverview.service.model;

import java.util.Comparator;
import se.sundsvall.partyoverview.integration.db.CustomerRepository.CustomerKey;

import static java.util.Comparator.comparing;

/**
 * A customer to lock, by municipality and partyId. Every write that locks several customers locks them in this order,
 * by partyId and then municipality, so that two writes that lock the same customers cannot deadlock.
 *
 * @param municipalityId the municipality
 * @param partyId        the customer's partyId
 */
public record LockKey(String municipalityId, String partyId)
	implements
	Comparable<LockKey> {

	private static final Comparator<LockKey> LOCK_ORDER = comparing(LockKey::partyId).thenComparing(LockKey::municipalityId);

	/**
	 * @param  customer a customer's municipality and partyId, as they are read from the database
	 * @return          the customer to lock
	 */
	public static LockKey of(final CustomerKey customer) {
		return new LockKey(customer.getMunicipalityId(), customer.getPartyId());
	}

	@Override
	public int compareTo(final LockKey other) {
		return LOCK_ORDER.compare(this, other);
	}
}
