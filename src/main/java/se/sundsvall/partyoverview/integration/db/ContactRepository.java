package se.sundsvall.partyoverview.integration.db;

import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.MissingPerson;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.PersonReference;
import se.sundsvall.partyoverview.integration.db.model.ContactEntity;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;

import static jakarta.persistence.LockModeType.PESSIMISTIC_WRITE;

public interface ContactRepository extends JpaRepository<ContactEntity, String> {

	/**
	 * Deletes the engagement's contact rows with one statement, which runs after the pending changes are written, and the
	 * database's cascade deletes their channels. Must be called in a transaction.
	 *
	 * @param engagementId the engagement's id
	 */
	@Modifying(flushAutomatically = true)
	@Query("delete from ContactEntity c where c.engagement.id = :engagementId")
	void deleteAllByEngagementId(String engagementId);

	/**
	 * Deletes the customer's own contact rows from a source, those without an engagement, with one statement, which runs
	 * after the pending changes are written. Must be called in a transaction.
	 *
	 * @param customerId the customer's id
	 * @param source     the source, e.g. {@code LEGAL_ENTITY} for a company's officers
	 */
	@Modifying(flushAutomatically = true)
	@Query("delete from ContactEntity c where c.customer.id = :customerId and c.source = :source and c.engagement is null")
	void deleteAllByCustomerIdAndSourceWithoutEngagement(String customerId, String source);

	/**
	 * Deletes contact rows with one statement, which runs after the pending changes are written. Must be called in a
	 * transaction.
	 *
	 * @param ids the rows' ids
	 */
	@Modifying(flushAutomatically = true)
	@Query("delete from ContactEntity c where c.id in :ids")
	void deleteAllByIdIn(Collection<String> ids);

	/**
	 * @param  customerId the customer's id
	 * @param  source     the source, e.g. {@code REST} for the contact persons added over REST
	 * @return            true if the customer has a contact row from the source
	 */
	boolean existsByCustomerIdAndSource(String customerId, String source);

	/**
	 * Reads the persons that contact rows point at with {@code registry_party_id} but that have no row in
	 * {@code registry_person}, in partyId order, without locking anything.
	 *
	 * @param  afterPartyId the partyId that the persons come after, or the empty string from the start
	 * @param  limit        the most persons to read
	 * @return              each person with one of the municipalities of the customers whose rows point at it
	 */
	// An anti-join, since MariaDB may run NOT EXISTS by reading the whole table in every batch
	@Query("""
		select c.registryPartyId as partyId, min(c.customer.municipalityId) as municipalityId
		from ContactEntity c
		left join RegistryPersonEntity p on p.partyId = c.registryPartyId
		where c.registryPartyId > :afterPartyId and p.id is null
		group by c.registryPartyId
		order by c.registryPartyId""")
	List<MissingPerson> findMissingPersonsAfter(String afterPartyId, Limit limit);

	/**
	 * Locks the contact rows that point at persons in {@code registry_person}, at every customer, until the transaction
	 * ends ({@code SELECT … FOR UPDATE}). A row that another transaction has written but not committed is waited for.
	 *
	 * @param  registryPartyIds the persons' partyIds
	 * @return                  the person that each locked row points at
	 */
	@Lock(PESSIMISTIC_WRITE)
	List<PersonReference> findForUpdateByRegistryPartyIdIn(Collection<String> registryPartyIds);

	/**
	 * Reads the contact rows that persons have at other customers in a municipality, from the sources' objects, without
	 * the rows on an object's own engagements.
	 *
	 * @param  partyIds            the persons' partyIds
	 * @param  municipalityId      the municipality
	 * @param  keptSources         the sources whose rows are not read, such as {@code LEGAL_ENTITY} and {@code REST}
	 * @param  excludedCustomerIds the ids of customers whose rows are not read, never empty
	 * @param  objectType          the object type of the object whose engagements' rows are not read
	 * @param  objectId            the object's id in the source
	 * @param  source              the object's source
	 * @return                     each row's id, with the customer and the row's source
	 */
	@Query("""
		select c.id as id, cu.id as customerId, cu.partyId as customerPartyId, c.source as source
		from ContactEntity c join c.customer cu left join c.engagement e
		where c.partyId in :partyIds and cu.municipalityId = :municipalityId and c.source not in :keptSources and cu.id not in :excludedCustomerIds
		and (e is null or e.objectType <> :objectType or e.objectId <> :objectId or e.source <> :source)
		""")
	List<ContactRow> findRowsOfPersons(Collection<String> partyIds, String municipalityId, Collection<String> keptSources, Collection<String> excludedCustomerIds,
		ObjectType objectType, String objectId, String source);

	/**
	 * Reads a person's contact rows at the customers in a municipality, from every source, without one customer's rows
	 * and without loading the rows or the customers, which the caller has not locked.
	 *
	 * @param  partyId         the person's partyId
	 * @param  municipalityId  the municipality
	 * @param  customerPartyId the partyId of the customer whose rows are not read, the person's own customer
	 * @return                 each row's id, with the customer and the row's source
	 */
	List<ContactRow> findRowsByPartyIdAndCustomerMunicipalityIdAndCustomerPartyIdNot(String partyId, String municipalityId, String customerPartyId);

	/**
	 * Reads a person's contact rows at the customers in a municipality, without one customer's rows and without the rows
	 * from some sources, and without loading the rows or the customers, which the caller has not locked.
	 *
	 * @param  partyId         the person's partyId
	 * @param  municipalityId  the municipality
	 * @param  customerPartyId the partyId of the customer whose rows are not read, the person's own customer
	 * @param  keptSources     the sources whose rows are not read, such as {@code LEGAL_ENTITY} and {@code REST}
	 * @return                 each row's id, with the customer and the row's source
	 */
	List<ContactRow> findRowsByPartyIdAndCustomerMunicipalityIdAndCustomerPartyIdNotAndSourceNotIn(String partyId, String municipalityId, String customerPartyId,
		Collection<String> keptSources);

	/**
	 * Reads the customer's own contact rows, those without an engagement, with their channels in the same query. The
	 * condition on {@code engagement_id} lets the query read {@code idx_contact_customer_id_engagement_id_namespace}
	 * without the rows of the customer's engagements.
	 *
	 * @param  customerId the customer's id
	 * @param  sort       the order of the rows
	 * @return            the rows, with their channels
	 */
	@EntityGraph(attributePaths = "channels")
	List<ContactEntity> findByCustomerIdAndEngagementIsNull(String customerId, Sort sort);

	/**
	 * Reads the customer's own contact rows, those without an engagement, in some namespaces and without a namespace, with
	 * their channels in the same query. A derived query has no parentheses, so the customer and the missing engagement are
	 * stated in both parts of the condition, which is
	 * {@code (customer and no engagement and namespace in …) or (customer and no engagement and namespace is null)}.
	 *
	 * @param  customerId     the customer's id
	 * @param  namespaces     the namespaces, never empty
	 * @param  sameCustomerId the customer's id again
	 * @param  sort           the order of the rows
	 * @return                the rows, with their channels
	 */
	@EntityGraph(attributePaths = "channels")
	List<ContactEntity> findByCustomerIdAndEngagementIsNullAndNamespaceInOrCustomerIdAndEngagementIsNullAndNamespaceIsNull(String customerId, Collection<String> namespaces,
		String sameCustomerId, Sort sort);

	/**
	 * Reads the contact rows of engagements, with their channels, in one query through {@code idx_contact_engagement_id}.
	 *
	 * @param  engagementIds the engagements' ids, never empty
	 * @param  sort          the order of the rows
	 * @return               the rows, with their channels
	 */
	@EntityGraph(attributePaths = "channels")
	List<ContactEntity> findByEngagementIdIn(Collection<String> engagementIds, Sort sort);

	/**
	 * Reads, with one query and without loading any entity, the values that the protection levels of customers' contact
	 * persons are worked out from: the contact persons of the customers themselves and of their engagements. Only the rows
	 * where one of the values is among the levels, or whose person has no row in {@code registry_person}, are read. A
	 * parenthesised OR across left joins cannot be derived.
	 *
	 * @param  municipalityId the customers' municipality, in which a contact person can be a customer too
	 * @param  customerIds    the customers' ids, never empty
	 * @param  levels         the levels, never empty
	 * @return                the values of each row read
	 */
	@Query("""
		select c.customer.id as customerId, c.partyProtection as partyProtection, cu.protectionLevel as customerLevel, c.registryPartyId as registryPartyId,
		p.partyId as personPartyId, p.protection as personLevel, c.fallbackProtection as fallbackProtection
		from ContactEntity c
		left join CustomerEntity cu on cu.municipalityId = :municipalityId and cu.partyId = c.partyId
		left join RegistryPersonEntity p on p.partyId = c.registryPartyId
		where c.customer.id in :customerIds and c.contactType = se.sundsvall.partyoverview.integration.db.model.ContactType.CONTACT_PERSON
		and (c.partyProtection in :levels or cu.protectionLevel in :levels or c.fallbackProtection in :levels
		or (c.registryPartyId is not null and (p.id is null or p.protection in :levels)))""")
	List<ContactPersonProtection> findContactPersonProtection(String municipalityId, Collection<String> customerIds, Collection<ProtectionLevel> levels);

	/**
	 * Reads the values as {@link #findContactPersonProtection(String, Collection, Collection)} does, but only of the rows
	 * in some namespaces and without a namespace. A contact row of an engagement has the engagement's namespace.
	 *
	 * @param  municipalityId the customers' municipality, in which a contact person can be a customer too
	 * @param  customerIds    the customers' ids, never empty
	 * @param  namespaces     the namespaces, never empty
	 * @param  levels         the levels, never empty
	 * @return                the values of each row read
	 */
	@Query("""
		select c.customer.id as customerId, c.partyProtection as partyProtection, cu.protectionLevel as customerLevel, c.registryPartyId as registryPartyId,
		p.partyId as personPartyId, p.protection as personLevel, c.fallbackProtection as fallbackProtection
		from ContactEntity c
		left join CustomerEntity cu on cu.municipalityId = :municipalityId and cu.partyId = c.partyId
		left join RegistryPersonEntity p on p.partyId = c.registryPartyId
		where c.customer.id in :customerIds and c.contactType = se.sundsvall.partyoverview.integration.db.model.ContactType.CONTACT_PERSON
		and (c.namespace in :namespaces or c.namespace is null)
		and (c.partyProtection in :levels or cu.protectionLevel in :levels or c.fallbackProtection in :levels
		or (c.registryPartyId is not null and (p.id is null or p.protection in :levels)))""")
	List<ContactPersonProtection> findContactPersonProtectionInNamespaces(String municipalityId, Collection<String> customerIds, Collection<String> namespaces,
		Collection<ProtectionLevel> levels);

	/**
	 * The values that a contact person's protection level is worked out from.
	 */
	interface ContactPersonProtection {

		String getCustomerId();

		ProtectionLevel getPartyProtection();

		/** The level of the customer with the contact person's partyId in the municipality, or null when there is none. */
		ProtectionLevel getCustomerLevel();

		String getRegistryPartyId();

		/** The partyId of the person's row in {@code registry_person}, or null when the row is missing. */
		String getPersonPartyId();

		ProtectionLevel getPersonLevel();

		ProtectionLevel getFallbackProtection();
	}

	/**
	 * A contact row, with the customer it belongs to.
	 */
	interface ContactRow {

		String getId();

		String getCustomerId();

		String getCustomerPartyId();

		String getSource();
	}
}
