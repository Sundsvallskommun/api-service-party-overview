package se.sundsvall.partyoverview.service.mapper;

import java.util.List;
import se.sundsvall.partyoverview.api.model.Engagement;
import se.sundsvall.partyoverview.api.model.HistoryEntry;
import se.sundsvall.partyoverview.api.model.PerformedBy;
import se.sundsvall.partyoverview.integration.db.model.AbstractHistoryEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementEntity;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.service.model.Contacts;

public final class EngagementMapper {

	private EngagementMapper() {}

	/**
	 * @param  engagement      the engagement
	 * @param  roles           the customer's roles in the engagement, sorted
	 * @param  contacts        the engagement's contact details
	 * @param  protectionLevel the customer's protection level
	 * @return                 the engagement
	 */
	public static Engagement toEngagement(final EngagementEntity engagement, final List<String> roles, final Contacts contacts, final ProtectionLevel protectionLevel) {
		return Engagement.create()
			.withId(engagement.getId())
			.withNamespace(engagement.getNamespace())
			.withObjectType(engagement.getObjectType().name())
			.withSource(engagement.getSource())
			.withObjectId(engagement.getObjectId())
			.withReference(engagement.getReference())
			.withCategory(engagement.getCategory())
			.withTitle(engagement.getTitle())
			.withStatus(engagement.getStatus())
			.withRoles(roles)
			.withValidFrom(engagement.getValidFrom())
			.withValidTo(engagement.getValidTo())
			.withSourceCreated(engagement.getSourceCreated())
			.withSourceModified(engagement.getSourceModified())
			.withProtectionLevel(protectionLevel.name())
			.withContactChannels(contacts.contactChannels())
			.withContactPersons(contacts.contactPersons());
	}

	/**
	 * @param  entry an activity in a history
	 * @return       the activity
	 */
	public static HistoryEntry toHistoryEntry(final AbstractHistoryEntity<?> entry) {
		return HistoryEntry.create()
			.withType(entry.getType())
			.withDescription(entry.getDescription())
			.withPerformedBy(entry.getPerformedByType() == null && entry.getPerformedBy() == null
				? null
				: PerformedBy.create()
					.withType(entry.getPerformedByType())
					.withValue(entry.getPerformedBy()))
			.withOccurred(entry.getOccurred());
	}
}
