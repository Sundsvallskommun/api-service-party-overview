package se.sundsvall.partyoverview.integration.db;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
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
	List<EngagementCustomerKey> findCustomerKeysByMunicipalityIdAndObjectTypeAndObjectIdAndSource(String municipalityId, ObjectType objectType, String objectId,
		String source);

	/**
	 * @param  customerId the customer's id
	 * @return            true if the customer has an engagement
	 */
	boolean existsByCustomerId(String customerId);

	/**
	 * @param  customerId the customer's id
	 * @return            the protection levels that the sources state for the customer in its engagements, each once
	 */
	List<PartyProtection> findDistinctPartyProtectionsByCustomerIdAndPartyProtectionNotNull(String customerId);

	/**
	 * The key of the customer that an engagement belongs to.
	 */
	interface EngagementCustomerKey {

		String getCustomerMunicipalityId();

		String getCustomerPartyId();
	}

	/**
	 * The protection level that a source states for the party of an engagement.
	 */
	interface PartyProtection {

		ProtectionLevel getPartyProtection();
	}
}
