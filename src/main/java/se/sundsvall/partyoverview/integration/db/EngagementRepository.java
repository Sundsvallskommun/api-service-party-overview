package se.sundsvall.partyoverview.integration.db;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import se.sundsvall.partyoverview.integration.db.CustomerRepository.CustomerKey;
import se.sundsvall.partyoverview.integration.db.model.EngagementEntity;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;

public interface EngagementRepository extends JpaRepository<EngagementEntity, String> {

	/**
	 * Reads the engagements of an object in a source, one per customer, through the prefix of the unique key.
	 *
	 * @param  municipalityId the municipality
	 * @param  objectType     the object type
	 * @param  objectId       the object's id in the source
	 * @param  source         the source
	 * @return                the object's engagements
	 */
	List<EngagementEntity> findByMunicipalityIdAndObjectTypeAndObjectIdAndSource(String municipalityId, ObjectType objectType, String objectId, String source);

	/**
	 * Reads the keys of the customers that have an engagement in an object, without loading the engagements.
	 *
	 * @param  municipalityId the municipality
	 * @param  objectType     the object type
	 * @param  objectId       the object's id in the source
	 * @param  source         the source
	 * @return                the municipality and partyId of each customer
	 */
	@Query("""
		select e.customer.municipalityId as municipalityId, e.customer.partyId as partyId
		from EngagementEntity e
		where e.municipalityId = :municipalityId and e.objectType = :objectType and e.objectId = :objectId and e.source = :source
		""")
	List<CustomerKey> findCustomerKeysByObject(String municipalityId, ObjectType objectType, String objectId, String source);

	/**
	 * @param  customerId the customer's id
	 * @return            true if the customer has an engagement
	 */
	boolean existsByCustomerId(String customerId);

	/**
	 * Reads a page of the customer's engagements through {@code idx_engagement_customer_id_source_modified} or
	 * {@code idx_engagement_customer_id_source_created}, after the page's order.
	 *
	 * @param  customerId the customer's id
	 * @param  pageable   the page and its order
	 * @return            the page
	 */
	Page<EngagementEntity> findByCustomerId(String customerId, Pageable pageable);

	/**
	 * Reads a page of the customer's engagements of a type through
	 * {@code idx_engagement_customer_id_object_type_source_modified} or
	 * {@code idx_engagement_customer_id_object_type_source_created}, after the page's order.
	 *
	 * @param  customerId the customer's id
	 * @param  objectType the object type
	 * @param  pageable   the page and its order
	 * @return            the page
	 */
	Page<EngagementEntity> findByCustomerIdAndObjectType(String customerId, ObjectType objectType, Pageable pageable);

	/**
	 * Reads a page of the customer's engagements in some namespaces and without a namespace. A derived query has no
	 * parentheses, so the customer is stated in both parts of the condition.
	 *
	 * @param  customerId     the customer's id
	 * @param  namespaces     the namespaces, never empty
	 * @param  sameCustomerId the customer's id again
	 * @param  pageable       the page and its order
	 * @return                the page
	 */
	Page<EngagementEntity> findByCustomerIdAndNamespaceInOrCustomerIdAndNamespaceIsNull(String customerId, Collection<String> namespaces, String sameCustomerId, Pageable pageable);

	/**
	 * Reads a page of the customer's engagements of a type, in some namespaces and without a namespace. A derived query has
	 * no parentheses, so the customer and the type are stated in both parts of the condition.
	 *
	 * @param  customerId     the customer's id
	 * @param  objectType     the object type
	 * @param  namespaces     the namespaces, never empty
	 * @param  sameCustomerId the customer's id again
	 * @param  sameObjectType the object type again
	 * @param  pageable       the page and its order
	 * @return                the page
	 */
	Page<EngagementEntity> findByCustomerIdAndObjectTypeAndNamespaceInOrCustomerIdAndObjectTypeAndNamespaceIsNull(String customerId, ObjectType objectType, Collection<String> namespaces,
		String sameCustomerId, ObjectType sameObjectType, Pageable pageable);

	/**
	 * @param  id         the engagement's id
	 * @param  customerId the customer's id
	 * @return            the engagement, or empty when the customer has no engagement with the id
	 */
	Optional<EngagementEntity> findByIdAndCustomerId(String id, String customerId);

	/**
	 * @param  customerId the customer's id
	 * @return            the protection levels that the sources state for the customer in its engagements, each once
	 */
	List<PartyProtection> findDistinctPartyProtectionsByCustomerIdAndPartyProtectionNotNull(String customerId);

	/**
	 * The protection level that a source states for the party of an engagement.
	 */
	interface PartyProtection {

		ProtectionLevel getPartyProtection();
	}
}
