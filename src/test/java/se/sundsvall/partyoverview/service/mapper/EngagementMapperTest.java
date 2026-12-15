package se.sundsvall.partyoverview.service.mapper;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import se.sundsvall.partyoverview.api.model.ContactChannel;
import se.sundsvall.partyoverview.api.model.ContactPerson;
import se.sundsvall.partyoverview.api.model.Engagement;
import se.sundsvall.partyoverview.api.model.HistoryEntry;
import se.sundsvall.partyoverview.api.model.PerformedBy;
import se.sundsvall.partyoverview.integration.db.model.EngagementEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementHistoryEntity;
import se.sundsvall.partyoverview.service.model.Contacts;

import static java.time.ZoneId.systemDefault;
import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.partyoverview.integration.db.model.ObjectType.CONTRACT;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.PROTECTED_REGISTRATION;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;

class EngagementMapperTest {

	@Test
	void toEngagement() {
		final var sourceCreated = OffsetDateTime.now(systemDefault()).minusDays(2);
		final var sourceModified = OffsetDateTime.now(systemDefault());
		final var engagement = EngagementEntity.create()
			.withId("0d64beb2-3aa9-4a7c-8d5f-a5e1d1b3a6f1")
			.withNamespace("CONTACTCENTER")
			.withObjectType(CONTRACT)
			.withSource("CONTRACT")
			.withObjectId("2026-00012")
			.withReference("AR-2026-00012")
			.withCategory("Arrende")
			.withTitle("Lägenhetsarrende")
			.withStatus("ACTIVE")
			.withPartyProtection(SECRECY_MARKING)
			.withValidFrom(LocalDate.of(2026, 1, 1))
			.withValidTo(LocalDate.of(2026, 12, 31))
			.withSourceCreated(sourceCreated)
			.withSourceModified(sourceModified);
		final var channels = List.of(ContactChannel.create().withType("EMAIL").withValue("anna@example.com"));
		final var contactPersons = List.of(ContactPerson.create().withName("Bo Berg"));

		assertThat(EngagementMapper.toEngagement(engagement, List.of("LESSEE"), new Contacts(channels, contactPersons), PROTECTED_REGISTRATION)).isEqualTo(Engagement.create()
			.withId("0d64beb2-3aa9-4a7c-8d5f-a5e1d1b3a6f1")
			.withNamespace("CONTACTCENTER")
			.withObjectType("CONTRACT")
			.withSource("CONTRACT")
			.withObjectId("2026-00012")
			.withReference("AR-2026-00012")
			.withCategory("Arrende")
			.withTitle("Lägenhetsarrende")
			.withStatus("ACTIVE")
			.withRoles(List.of("LESSEE"))
			.withValidFrom(LocalDate.of(2026, 1, 1))
			.withValidTo(LocalDate.of(2026, 12, 31))
			.withSourceCreated(sourceCreated)
			.withSourceModified(sourceModified)
			.withProtectionLevel("PROTECTED_REGISTRATION")
			.withContactChannels(channels)
			.withContactPersons(contactPersons));
	}

	@Test
	void toHistoryEntry() {
		final var occurred = OffsetDateTime.now(systemDefault());
		final var entry = EngagementHistoryEntity.create()
			.withType("STATUS_CHANGED")
			.withDescription("Ärendet har avslutats")
			.withPerformedByType("adAccount")
			.withPerformedBy("joe01doe")
			.withOccurred(occurred);

		assertThat(EngagementMapper.toHistoryEntry(entry)).isEqualTo(HistoryEntry.create()
			.withType("STATUS_CHANGED")
			.withDescription("Ärendet har avslutats")
			.withPerformedBy(PerformedBy.create().withType("adAccount").withValue("joe01doe"))
			.withOccurred(occurred));
	}

	@Test
	void toHistoryEntryWithoutPerformer() {
		assertThat(EngagementMapper.toHistoryEntry(EngagementHistoryEntity.create().withType("CREATED")).getPerformedBy()).isNull();
		assertThat(EngagementMapper.toHistoryEntry(EngagementHistoryEntity.create().withPerformedBy("joe01doe")).getPerformedBy())
			.isEqualTo(PerformedBy.create().withValue("joe01doe"));
		assertThat(EngagementMapper.toHistoryEntry(EngagementHistoryEntity.create().withPerformedByType("adAccount")).getPerformedBy())
			.isEqualTo(PerformedBy.create().withType("adAccount"));
	}
}
