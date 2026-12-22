package se.sundsvall.partyoverview.service.technicallog;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.partyoverview.integration.db.TechnicalLogRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.Outcome;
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
 * Writes the technical log (§8).
 * <p>
 * A row is written in the transaction of the change it records, one row per customer and outcome. Every customer that
 * gets a row, except for {@code STALE_MESSAGE_IGNORED}, is marked for indexing in the same transaction. The mark is
 * prioritized when the customer or one of its contact rows is deleted, so that the data of a deleted person leaves the
 * index first.
 */
@Component
@Transactional(propagation = MANDATORY)
public class TechnicalLogWriter {

	private static final int REQUEST_ID_MAX_LENGTH = 255;

	private final TechnicalLogRepository technicalLogRepository;
	private final SearchIndexMarker searchIndexMarker;

	public TechnicalLogWriter(final TechnicalLogRepository technicalLogRepository, final SearchIndexMarker searchIndexMarker) {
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
		technicalLogRepository.save(row(context, customer.getMunicipalityId(), customer.getPartyId(), outcome)
			.withProtectionLevel(outcome == PROTECTION_CHANGED ? customer.getProtectionLevel() : null));
		searchIndexMarker.mark(customer.getId(), outcome == CUSTOMER_DELETED);
	}

	/**
	 * Logs {@code CONTACT_REMOVED} for a customer that loses a deleted person's contact rows.
	 *
	 * @param context        what the row says about the change
	 * @param customerId     the customer's id
	 * @param municipalityId the customer's municipality
	 * @param partyId        the customer's partyId
	 */
	public void logContactRemoved(final LogContext context, final String customerId, final String municipalityId, final String partyId) {
		technicalLogRepository.save(row(context, municipalityId, partyId, CONTACT_REMOVED));
		searchIndexMarker.mark(customerId, true);
	}

	/**
	 * Logs {@code STALE_MESSAGE_IGNORED} for a party, which need not be a customer. Nothing is marked for indexing, since
	 * nothing has changed.
	 *
	 * @param context        what the row says about the message
	 * @param municipalityId the party's municipality
	 * @param partyId        the party's partyId
	 */
	public void logStale(final LogContext context, final String municipalityId, final String partyId) {
		technicalLogRepository.save(row(context, municipalityId, partyId, STALE_MESSAGE_IGNORED));
	}

	private static TechnicalLogEntity row(final LogContext context, final String municipalityId, final String partyId, final Outcome outcome) {
		return TechnicalLogEntity.create()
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
			.withPerformedBy(context.performedBy());
	}
}
