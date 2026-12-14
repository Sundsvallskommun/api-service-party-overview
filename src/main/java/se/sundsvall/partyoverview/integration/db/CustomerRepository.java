package se.sundsvall.partyoverview.integration.db;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;

import static jakarta.persistence.LockModeType.PESSIMISTIC_WRITE;

public interface CustomerRepository extends JpaRepository<CustomerEntity, String> {

	/**
	 * Reads the customer and locks it until the transaction ends ({@code SELECT … FOR UPDATE}).
	 * <p>
	 * A customer that is missing is created with {@code saveAndFlush}, not {@code save}, so that the insert locks the new
	 * row at once, in the order the caller locks its customers. A read of a customer that another transaction has just
	 * created waits until that transaction ends, and then finds the customer. If both transactions read before either
	 * created the customer, the second insert fails on the unique key, and {@link DeadlockRetry} runs the transaction
	 * again, which then finds the customer.
	 *
	 * @param  municipalityId the municipality
	 * @param  partyId        the customer's partyId
	 * @return                the locked customer, or empty if the municipality has no customer with the partyId
	 */
	@Lock(PESSIMISTIC_WRITE)
	Optional<CustomerEntity> findForUpdateByMunicipalityIdAndPartyId(String municipalityId, String partyId);

	/**
	 * Reads a customer without locking it.
	 *
	 * @param  municipalityId the municipality
	 * @param  partyId        the customer's partyId
	 * @return                the customer, or empty if the municipality has no customer with the partyId
	 */
	Optional<CustomerEntity> findByMunicipalityIdAndPartyId(String municipalityId, String partyId);

	/**
	 * Reads customers without locking them.
	 *
	 * @param  municipalityId the municipality
	 * @param  partyIds       the customers' partyIds
	 * @return                the municipality's customers with the partyIds
	 */
	List<CustomerEntity> findByMunicipalityIdAndPartyIdIn(String municipalityId, Collection<String> partyIds);

	/**
	 * Reads the protection levels of customers without loading or locking them.
	 *
	 * @param  municipalityId the municipality
	 * @param  partyIds       the customers' partyIds
	 * @return                the partyId and level of each of the municipality's customers with the partyIds
	 */
	List<CustomerLevel> findLevelsByMunicipalityIdAndPartyIdIn(String municipalityId, Collection<String> partyIds);

	/**
	 * Reads the keys of the customers that point at persons in {@code registry_person}, in every municipality, without
	 * loading or locking them: a private customer itself and the sole traders that the person owns.
	 *
	 * @param  registryPartyIds the persons' partyIds
	 * @return                  the municipality and partyId of each customer
	 */
	List<CustomerKey> findKeysByRegistryPartyIdIn(Collection<String> registryPartyIds);

	/**
	 * Deletes customers with one statement, and the database's cascade deletes everything they own. The statement runs
	 * after the pending changes are written, and every loaded entity is detached afterwards, so a change made to an entity
	 * after the call is never written. Must therefore be called last in the transaction.
	 *
	 * @param ids the customers' ids
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("delete from CustomerEntity c where c.id in :ids")
	void deleteAllByIdIn(Collection<String> ids);

	/**
	 * The key of a customer: one per municipality and partyId.
	 */
	interface CustomerKey {

		String getMunicipalityId();

		String getPartyId();
	}

	/**
	 * The protection level of a customer.
	 */
	interface CustomerLevel {

		String getPartyId();

		ProtectionLevel getProtectionLevel();
	}
}
