package se.sundsvall.partyoverview.integration.db;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;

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
}
