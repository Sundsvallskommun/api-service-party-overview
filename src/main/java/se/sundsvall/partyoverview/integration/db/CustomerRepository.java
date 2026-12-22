package se.sundsvall.partyoverview.integration.db;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.MissingPerson;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.PersonReference;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.PartyType;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.integration.db.transaction.DeadlockRetry;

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
	 * Locks the customers that point at persons in {@code registry_person}, in every municipality, until the transaction
	 * ends ({@code SELECT … FOR UPDATE}). A customer that another transaction has created but not committed is waited
	 * for.
	 *
	 * @param  registryPartyIds the persons' partyIds
	 * @return                  the person that each locked customer points at
	 */
	@Lock(PESSIMISTIC_WRITE)
	List<PersonReference> findForUpdateByRegistryPartyIdIn(Collection<String> registryPartyIds);

	/**
	 * Reads, without locking them, the next customers in id order that have nothing that keeps them: no engagement, no
	 * note, no contact person from REST and no row for {@code CUSTOMER} in {@code source_object} that is not a tombstone
	 * (§3.6). Each customer is looked up in the indexes that start with the customer and in the key of
	 * {@code source_object}.
	 *
	 * @param  afterId      the id that the customers come after, or the empty string from the start
	 * @param  restSource   the source of the contact persons from REST
	 * @param  customerType the object type {@code CUSTOMER}
	 * @param  limit        the most customers to read
	 * @return              the customers
	 */
	// Anti-joins, since MariaDB may run NOT EXISTS by reading each of the tables whole in every batch
	@Query("""
		select c.id as id, c.municipalityId as municipalityId, c.partyId as partyId
		from CustomerEntity c
		left join EngagementEntity e on e.customer = c
		left join NoteEntity n on n.customer = c
		left join ContactEntity k on k.customer = c and k.source = :restSource
		left join SourceObjectEntity s
		on s.municipalityId = c.municipalityId and s.objectType = :customerType and s.objectId = c.partyId and s.deleted = false
		where c.id > :afterId and e.id is null and n.id is null and k.id is null and s.id is null
		order by c.id""")
	List<IdentifiedCustomer> findUnusedAfter(String afterId, String restSource, ObjectType customerType, Limit limit);

	/**
	 * Reads the next customers of a party type in id order, without locking them. The read is a range on the primary key,
	 * so a pass over all the customers reads the table once.
	 *
	 * @param  partyType the party type
	 * @param  afterId   the id that the customers come after, or the empty string from the start
	 * @param  limit     the most customers to read
	 * @return           the customers
	 */
	List<CustomerState> findStatesByPartyTypeAndIdGreaterThanOrderByIdAsc(PartyType partyType, String afterId, Limit limit);

	/**
	 * Reads the persons that customers point at with {@code registry_party_id} but that have no row in
	 * {@code registry_person}, in partyId order, without locking anything.
	 *
	 * @param  afterPartyId the partyId that the persons come after, or the empty string from the start
	 * @param  limit        the most persons to read
	 * @return              each person with one of the municipalities of the customers that point at it
	 */
	// An anti-join, since MariaDB may run NOT EXISTS by reading the whole table in every batch
	@Query("""
		select c.registryPartyId as partyId, min(c.municipalityId) as municipalityId
		from CustomerEntity c
		left join RegistryPersonEntity p on p.partyId = c.registryPartyId
		where c.registryPartyId > :afterPartyId and p.id is null
		group by c.registryPartyId
		order by c.registryPartyId""")
	List<MissingPerson> findMissingPersonsAfter(String afterPartyId, Limit limit);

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
	 * The key of a customer with its id.
	 */
	interface IdentifiedCustomer extends CustomerKey {

		String getId();
	}

	/**
	 * What the nightly check selects companies by (§5.4).
	 */
	interface CustomerState extends IdentifiedCustomer {

		boolean isRegistryPartyUnknown();

		OffsetDateTime getNameAddressSourceModified();

		OffsetDateTime getLegalEntityNotFoundChecked();
	}

	/**
	 * The protection level of a customer.
	 */
	interface CustomerLevel {

		String getPartyId();

		ProtectionLevel getProtectionLevel();
	}
}
