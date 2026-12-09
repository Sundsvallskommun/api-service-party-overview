package se.sundsvall.partyoverview.integration.db;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;

import static jakarta.persistence.LockModeType.PESSIMISTIC_WRITE;

public interface CustomerRepository extends JpaRepository<CustomerEntity, String> {

	/**
	 * Inserts the customer, unless the municipality already has a customer with the same partyId. An existing row is left
	 * unchanged. Either way, the row is locked until the transaction ends.
	 * <p>
	 * The statement runs no {@code @PrePersist}, so the caller sets {@code id} and {@code created}, with
	 * {@code created} truncated to milliseconds. After {@link #findForUpdateByMunicipalityIdAndPartyId}, the customer is
	 * new if it has the id given here. Two transactions that insert the same customer at the same time give one row and
	 * no exception.
	 *
	 * @param customer the customer as it is created: id, municipality, partyId, party type, name,
	 *                 {@code nameAddressSourceModified}, protection level, {@code registryPartyId},
	 *                 {@code registryPartyUnknown} and {@code created}. Other values are not written.
	 */
	@Modifying
	@Query(nativeQuery = true, value = """
		insert into customer (id, municipality_id, party_id, party_type, name, name_address_source_modified, protection_level,
			registry_party_id, registry_party_unknown, created)
		values (:#{#customer.id}, :#{#customer.municipalityId}, :#{#customer.partyId}, :#{#customer.partyType?.name()},
			:#{#customer.name}, :#{#customer.nameAddressSourceModified}, :#{#customer.protectionLevel?.name()},
			:#{#customer.registryPartyId}, :#{#customer.registryPartyUnknown}, :#{#customer.created})
		on duplicate key update id = id""")
	void insertIfAbsent(@Param("customer") CustomerEntity customer);

	/**
	 * Reads the customer and locks it until the transaction ends ({@code SELECT … FOR UPDATE}).
	 *
	 * @param  municipalityId the municipality
	 * @param  partyId        the customer's partyId
	 * @return                the locked customer, or empty if the municipality has no customer with the partyId
	 */
	@Lock(PESSIMISTIC_WRITE)
	Optional<CustomerEntity> findForUpdateByMunicipalityIdAndPartyId(String municipalityId, String partyId);
}
