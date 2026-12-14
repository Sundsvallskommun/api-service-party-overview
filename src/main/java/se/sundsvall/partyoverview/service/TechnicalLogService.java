package se.sundsvall.partyoverview.service;

import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.partyoverview.integration.db.TechnicalLogRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.Outcome;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.integration.db.model.TechnicalLogEntity;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.search.SearchIndexMarker;

import static org.apache.commons.lang3.StringUtils.truncate;
import static org.springframework.transaction.annotation.Propagation.MANDATORY;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CONTACT_REMOVED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CUSTOMER_DELETED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.PROTECTION_CHANGED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.STALE_MESSAGE_IGNORED;

/**
 * Writes the technical log, one row per customer and outcome. Every customer that gets a row, except for
 * {@code STALE_MESSAGE_IGNORED}, is marked for indexing in the same transaction. The mark is prioritized when the
 * customer or one of its contact rows is deleted, so that the data of a deleted person leaves the index first.
 */
@Service
@Transactional(propagation = MANDATORY)
public class TechnicalLogService {

	private static final int REQUEST_ID_MAX_LENGTH = 255;
	private static final Set<Outcome> PRIORITIZED = Set.of(CONTACT_REMOVED, CUSTOMER_DELETED);

	private final TechnicalLogRepository technicalLogRepository;
	private final SearchIndexMarker searchIndexMarker;

	public TechnicalLogService(final TechnicalLogRepository technicalLogRepository, final SearchIndexMarker searchIndexMarker) {
		this.technicalLogRepository = technicalLogRepository;
		this.searchIndexMarker = searchIndexMarker;
	}

	/**
	 * Logs an outcome for a customer. A {@code PROTECTION_CHANGED} gets the customer's protection level.
	 *
	 * @param context  what the row says about the change
	 * @param customer the customer
	 * @param outcome  the outcome
	 */
	public void log(final LogContext context, final CustomerEntity customer, final Outcome outcome) {
		final var protectionLevel = outcome == PROTECTION_CHANGED ? customer.getProtectionLevel() : null;
		log(context, customer.getId(), customer.getMunicipalityId(), customer.getPartyId(), outcome, protectionLevel);
	}

	/**
	 * Logs an outcome for a customer.
	 *
	 * @param context         what the row says about the change
	 * @param customerId      the customer's id, which is marked for indexing. May be null only for
	 *                        {@code STALE_MESSAGE_IGNORED}, which marks nothing.
	 * @param municipalityId  the customer's municipality
	 * @param partyId         the customer's partyId
	 * @param outcome         the outcome
	 * @param protectionLevel the new protection level for {@code PROTECTION_CHANGED}, otherwise null
	 */
	public void log(final LogContext context, final String customerId, final String municipalityId, final String partyId, final Outcome outcome,
		final ProtectionLevel protectionLevel) {
		technicalLogRepository.save(TechnicalLogEntity.create()
			.withMunicipalityId(municipalityId)
			.withPartyId(partyId)
			.withChannel(context.channel())
			.withMessageId(context.messageId())
			.withRequestId(truncate(context.requestId(), REQUEST_ID_MAX_LENGTH))
			.withSource(context.source())
			.withObjectType(context.objectType())
			.withObjectId(context.objectId())
			.withOperation(context.operation())
			.withSourceVersion(context.sourceVersion())
			.withOutcome(outcome)
			.withPerformedBy(context.performedBy())
			.withProtectionLevel(protectionLevel));
		if (outcome != STALE_MESSAGE_IGNORED) {
			searchIndexMarker.mark(customerId, PRIORITIZED.contains(outcome));
		}
	}
}
