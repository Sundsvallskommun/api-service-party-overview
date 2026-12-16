package se.sundsvall.partyoverview.service.mapper;

import java.util.Optional;
import se.sundsvall.partyoverview.api.model.TechnicalLogEntry;
import se.sundsvall.partyoverview.integration.db.model.TechnicalLogEntity;

public final class TechnicalLogMapper {

	private TechnicalLogMapper() {}

	/**
	 * @param  entity a row in the technical log
	 * @return        the row
	 */
	public static TechnicalLogEntry toTechnicalLogEntry(final TechnicalLogEntity entity) {
		return TechnicalLogEntry.create()
			.withOutcome(nameOf(entity.getOutcome()))
			.withChannel(nameOf(entity.getChannel()))
			.withSource(entity.getSource())
			.withObjectType(nameOf(entity.getObjectType()))
			.withObjectId(entity.getObjectId())
			.withOperation(nameOf(entity.getOperation()))
			.withSourceVersion(entity.getSourceVersion())
			.withMessageId(entity.getMessageId())
			.withRequestId(entity.getRequestId())
			.withPerformedBy(entity.getPerformedBy())
			.withProtectionLevel(nameOf(entity.getProtectionLevel()))
			.withCreated(entity.getCreated());
	}

	private static String nameOf(final Enum<?> value) {
		return Optional.ofNullable(value).map(Enum::name).orElse(null);
	}
}
