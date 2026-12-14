package se.sundsvall.partyoverview.integration.db;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import se.sundsvall.partyoverview.integration.db.model.ContactEntity;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;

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
	 * Reads a person's contact rows at the other customers in a municipality, from every source, without loading the rows
	 * or the customers, which the caller has not locked. The person's own customer is the one with the same partyId.
	 *
	 * @param  partyId        the person's partyId
	 * @param  municipalityId the municipality
	 * @return                each row's id, with the customer and the row's source
	 */
	@Query("""
		select c.id as id, cu.id as customerId, cu.partyId as customerPartyId, c.source as source
		from ContactEntity c join c.customer cu
		where c.partyId = :partyId and cu.municipalityId = :municipalityId and cu.partyId <> :partyId
		""")
	List<ContactRow> findRowsOfPersonAtOtherCustomers(String partyId, String municipalityId);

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
