package se.sundsvall.partyoverview.integration.db;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerAssertedProtectionEntity;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;

public interface CustomerAssertedProtectionRepository extends JpaRepository<CustomerAssertedProtectionEntity, String> {

	/**
	 * @param  customerId the customer's id
	 * @return            the protection that each source has stated for the customer in a {@code CUSTOMER} message
	 */
	List<AssertedProtection> findProtectionsByCustomerId(String customerId);

	/**
	 * @param  customerId the customer's id
	 * @param  source     the source
	 * @return            the protection that the source has stated for the customer, or empty when it states none
	 */
	Optional<CustomerAssertedProtectionEntity> findByCustomerIdAndSource(String customerId, String source);

	/**
	 * The protection that a source has stated for a customer.
	 */
	interface AssertedProtection {

		ProtectionLevel getProtection();
	}
}
