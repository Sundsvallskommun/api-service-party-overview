package se.sundsvall.partyoverview.service.mapper;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import se.sundsvall.partyoverview.api.model.TechnicalLogEntry;
import se.sundsvall.partyoverview.integration.db.model.LogChannel;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.Operation;
import se.sundsvall.partyoverview.integration.db.model.Outcome;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.integration.db.model.TechnicalLogEntity;

import static java.time.ZoneId.systemDefault;
import static org.assertj.core.api.Assertions.assertThat;

class TechnicalLogMapperTest {

	@Test
	void toTechnicalLogEntry() {
		final var created = OffsetDateTime.now(systemDefault());
		final var entity = TechnicalLogEntity.create()
			.withId("id")
			.withMunicipalityId("2281")
			.withPartyId("party-id")
			.withOutcome(Outcome.PROTECTION_CHANGED)
			.withChannel(LogChannel.MESSAGE)
			.withSource("CASE_DATA")
			.withObjectType(ObjectType.CUSTOMER)
			.withObjectId("object-id")
			.withOperation(Operation.UPDATE)
			.withSourceVersion(3L)
			.withMessageId("message-id")
			.withRequestId("request-id")
			.withPerformedBy("joe01doe")
			.withProtectionLevel(ProtectionLevel.SECRECY_MARKING)
			.withCreated(created);

		assertThat(TechnicalLogMapper.toTechnicalLogEntry(entity)).isEqualTo(TechnicalLogEntry.create()
			.withOutcome("PROTECTION_CHANGED")
			.withChannel("MESSAGE")
			.withSource("CASE_DATA")
			.withObjectType("CUSTOMER")
			.withObjectId("object-id")
			.withOperation("UPDATE")
			.withSourceVersion(3L)
			.withMessageId("message-id")
			.withRequestId("request-id")
			.withPerformedBy("joe01doe")
			.withProtectionLevel("SECRECY_MARKING")
			.withCreated(created));
	}

	@Test
	void toTechnicalLogEntryWithoutTheOptionalValues() {
		final var entry = TechnicalLogMapper.toTechnicalLogEntry(TechnicalLogEntity.create().withOutcome(Outcome.CUSTOMER_DELETED).withChannel(LogChannel.REST));

		assertThat(entry.getOutcome()).isEqualTo("CUSTOMER_DELETED");
		assertThat(entry.getChannel()).isEqualTo("REST");
		assertThat(entry).hasAllNullFieldsOrPropertiesExcept("outcome", "channel");
	}
}
