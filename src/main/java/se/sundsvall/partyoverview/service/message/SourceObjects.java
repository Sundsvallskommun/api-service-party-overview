package se.sundsvall.partyoverview.service.message;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.db.SourceObjectRepository;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.SourceObjectEntity;
import se.sundsvall.partyoverview.service.model.ObjectChange;

import static se.sundsvall.partyoverview.integration.db.model.Operation.DELETE;

/**
 * Locks and creates the rows in {@code source_object}, which hold the versions that the messages are compared with. Is
 * called in the transaction of {@link MessageWriter}, before any customer is locked.
 */
@Component
class SourceObjects {

	private final SourceObjectRepository sourceObjectRepository;

	SourceObjects(final SourceObjectRepository sourceObjectRepository) {
		this.sourceObjectRepository = sourceObjectRepository;
	}

	/**
	 * @param  change   the message's change
	 * @param  objectId the object's id, which is the customer's partyId for {@code CUSTOMER}
	 * @return          the source's row for the object, locked, or empty when it is missing
	 */
	Optional<SourceObjectEntity> lock(final ObjectChange change, final String objectId) {
		return sourceObjectRepository.findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdAndSource(change.municipalityId(), change.objectType(), objectId,
			change.source());
	}

	/**
	 * @param  municipalityId the municipality
	 * @param  partyId        the customer's partyId
	 * @return                every source's row for the customer, locked, in a list that can be changed
	 */
	List<SourceObjectEntity> lockAllOfCustomer(final String municipalityId, final String partyId) {
		return new ArrayList<>(sourceObjectRepository.findForUpdateByMunicipalityIdAndObjectTypeAndObjectIdOrderBySource(municipalityId, ObjectType.CUSTOMER, partyId));
	}

	/**
	 * Creates the source's row for the object with the message's version, as a tombstone for a {@code DELETE}.
	 *
	 * @param  change   the message's change
	 * @param  objectId the object's id, which is the customer's partyId for {@code CUSTOMER}
	 * @return          the row
	 */
	SourceObjectEntity create(final ObjectChange change, final String objectId) {
		return sourceObjectRepository.saveAndFlush(SourceObjectEntity.create()
			.withMunicipalityId(change.municipalityId())
			.withObjectType(change.objectType())
			.withObjectId(objectId)
			.withSource(change.source())
			.withVersion(change.version())
			.withDeleted(change.operation() == DELETE));
	}
}
