package se.sundsvall.partyoverview.integration.db;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import se.sundsvall.partyoverview.integration.db.model.AddressType;
import se.sundsvall.partyoverview.integration.db.model.CustomerAddressEntity;

public interface CustomerAddressRepository extends JpaRepository<CustomerAddressEntity, String> {

	/**
	 * Deletes the customer's addresses, except those of some types, with one statement, which runs after the pending
	 * changes are written. Must be called in a transaction.
	 *
	 * @param customerId the customer's id
	 * @param keptTypes  the types whose addresses are kept, never empty
	 */
	@Modifying(flushAutomatically = true)
	@Query("delete from CustomerAddressEntity a where a.customer.id = :customerId and a.address.addressType not in :keptTypes")
	void deleteAllByCustomerIdExceptTypes(String customerId, Collection<AddressType> keptTypes);

	/**
	 * Deletes the customer's addresses of some types with one statement, which runs after the pending changes are written.
	 * Must be called in a transaction.
	 *
	 * @param customerId the customer's id
	 * @param types      the types whose addresses are deleted, never empty
	 */
	@Modifying(flushAutomatically = true)
	@Query("delete from CustomerAddressEntity a where a.customer.id = :customerId and a.address.addressType in :types")
	void deleteAllByCustomerIdAndTypes(String customerId, Collection<AddressType> types);

	/**
	 * @param  customerId the customer's id
	 * @return            the customer's addresses, by street and then by id
	 */
	List<CustomerAddressEntity> findByCustomerIdOrderByAddressStreetAscIdAsc(String customerId);

	/**
	 * @param  customerIds the customers' ids, never empty
	 * @return             the customers' addresses, by street and then by id, with one query
	 */
	List<CustomerAddressEntity> findByCustomerIdInOrderByAddressStreetAscIdAsc(Collection<String> customerIds);
}
