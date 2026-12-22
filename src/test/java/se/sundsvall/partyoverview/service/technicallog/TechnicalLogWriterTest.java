package se.sundsvall.partyoverview.service.technicallog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.partyoverview.integration.db.TechnicalLogRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.LogChannel;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.Operation;
import se.sundsvall.partyoverview.integration.db.model.Outcome;
import se.sundsvall.partyoverview.integration.db.model.TechnicalLogEntity;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.search.SearchIndexMarker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CONTACT_REMOVED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CUSTOMER_DELETED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.PROTECTION_CHANGED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.STALE_MESSAGE_IGNORED;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;

@ExtendWith(MockitoExtension.class)
class TechnicalLogWriterTest {

	private static final LogContext CONTEXT = new LogContext(LogChannel.MESSAGE, "message-id", "r".repeat(300), "CASE_DATA", ObjectType.ERRAND, "errand-1",
		Operation.UPDATE, 3L, null);

	@Mock
	private TechnicalLogRepository technicalLogRepository;

	@Mock
	private SearchIndexMarker searchIndexMarker;

	@InjectMocks
	private TechnicalLogWriter writer;

	@Test
	void writesTheRowAndMarksTheCustomer() {
		writer.log(CONTEXT, customer(), Outcome.ENGAGEMENT_CREATED);

		final var captor = ArgumentCaptor.forClass(TechnicalLogEntity.class);
		verify(technicalLogRepository).save(captor.capture());
		assertThat(captor.getValue()).satisfies(row -> {
			assertThat(row.getMunicipalityId()).isEqualTo("2281");
			assertThat(row.getPartyId()).isEqualTo("party-id");
			assertThat(row.getChannel()).isEqualTo(LogChannel.MESSAGE);
			assertThat(row.getMessageId()).isEqualTo("message-id");
			assertThat(row.getRequestId()).hasSize(255);
			assertThat(row.getSource()).isEqualTo("CASE_DATA");
			assertThat(row.getObjectType()).isEqualTo(ObjectType.ERRAND);
			assertThat(row.getObjectId()).isEqualTo("errand-1");
			assertThat(row.getOperation()).isEqualTo(Operation.UPDATE);
			assertThat(row.getSourceVersion()).isEqualTo(3L);
			assertThat(row.getOutcome()).isEqualTo(Outcome.ENGAGEMENT_CREATED);
			assertThat(row.getPerformedBy()).isNull();
			assertThat(row.getProtectionLevel()).isNull();
		});
		verify(searchIndexMarker).mark("customer-id", false);
	}

	@Test
	void aProtectionChangeHasTheNewLevel() {
		writer.log(CONTEXT.withoutObject(), customer(), PROTECTION_CHANGED);

		final var captor = ArgumentCaptor.forClass(TechnicalLogEntity.class);
		verify(technicalLogRepository).save(captor.capture());
		assertThat(captor.getValue()).satisfies(row -> {
			assertThat(row.getProtectionLevel()).isEqualTo(SECRECY_MARKING);
			assertThat(row.getMessageId()).isEqualTo("message-id");
			assertThat(row.getRequestId()).isNotNull();
			assertThat(row.getSource()).isNull();
			assertThat(row.getObjectType()).isNull();
			assertThat(row.getObjectId()).isNull();
			assertThat(row.getOperation()).isNull();
			assertThat(row.getSourceVersion()).isNull();
		});
	}

	@Test
	void aDeletedCustomerIsPrioritized() {
		writer.log(CONTEXT, customer(), CUSTOMER_DELETED);

		assertThat(writtenRow().getOutcome()).isEqualTo(CUSTOMER_DELETED);
		verify(searchIndexMarker).mark("customer-id", true);
	}

	@Test
	void aCustomerThatLosesContactRowsIsPrioritized() {
		writer.logContactRemoved(CONTEXT.forContactRemoved("OTHER"), "customer-id", "2281", "party-id");

		assertThat(writtenRow()).satisfies(row -> {
			assertThat(row.getOutcome()).isEqualTo(CONTACT_REMOVED);
			assertThat(row.getMunicipalityId()).isEqualTo("2281");
			assertThat(row.getPartyId()).isEqualTo("party-id");
			assertThat(row.getSource()).isEqualTo("OTHER");
			assertThat(row.getObjectId()).isNull();
		});
		verify(searchIndexMarker).mark("customer-id", true);
	}

	@Test
	void aStaleMessageMarksNothing() {
		writer.logStale(CONTEXT, "2281", "party-id");

		assertThat(writtenRow().getOutcome()).isEqualTo(STALE_MESSAGE_IGNORED);
		verifyNoInteractions(searchIndexMarker);
	}

	private TechnicalLogEntity writtenRow() {
		final var captor = ArgumentCaptor.forClass(TechnicalLogEntity.class);
		verify(technicalLogRepository).save(captor.capture());
		return captor.getValue();
	}

	private static CustomerEntity customer() {
		return CustomerEntity.create().withId("customer-id").withMunicipalityId("2281").withPartyId("party-id").withProtectionLevel(SECRECY_MARKING);
	}
}
