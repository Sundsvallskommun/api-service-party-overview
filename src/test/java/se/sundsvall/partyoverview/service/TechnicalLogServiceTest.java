package se.sundsvall.partyoverview.service;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.integration.db.DeadlockRetry;
import se.sundsvall.partyoverview.integration.db.TechnicalLogRepository;
import se.sundsvall.partyoverview.integration.db.TechnicalLogRepository.TechnicalLogId;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.LogChannel;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.integration.db.model.Operation;
import se.sundsvall.partyoverview.integration.db.model.Outcome;
import se.sundsvall.partyoverview.integration.db.model.TechnicalLogEntity;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.search.SearchIndexMarker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.PROTECTION_CHANGED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.STALE_MESSAGE_IGNORED;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;

@ExtendWith({
	MockitoExtension.class, OutputCaptureExtension.class
})
class TechnicalLogServiceTest {

	private static final LogContext CONTEXT = new LogContext(LogChannel.MESSAGE, "message-id", "r".repeat(300), "CASE_DATA", ObjectType.ERRAND, "errand-1",
		Operation.UPDATE, 3L, null);
	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "81471222-5798-11e9-ae24-57fa13b361e1";
	private static final Instant NOW = Instant.parse("2026-03-31T10:15:30Z");
	private static final ZoneId ZONE = ZoneId.of("Europe/Stockholm");
	private static final int BATCH_SIZE = 2;
	private static final Limit LIMIT = Limit.of(BATCH_SIZE);
	private static final Identifier CALLER = Identifier.create().withType(Identifier.Type.AD_ACCOUNT).withValue("joe01doe").withTypeString("adAccount");

	@Mock
	private TechnicalLogRepository technicalLogRepository;

	@Mock
	private SearchIndexMarker searchIndexMarker;

	@Mock
	private DeadlockRetry deadlockRetry;

	private TechnicalLogService service;

	@BeforeEach
	void setUp() {
		service = new TechnicalLogService(technicalLogRepository, searchIndexMarker, deadlockRetry, new TechnicalLogProperties(Period.ofMonths(1), BATCH_SIZE),
			Clock.fixed(NOW, ZONE));
	}

	@Test
	void writesTheRowAndMarksTheCustomer() {
		service.log(CONTEXT, customer(), Outcome.ENGAGEMENT_CREATED);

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
		service.log(CONTEXT.withoutObject(), customer(), PROTECTION_CHANGED);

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

	@ParameterizedTest
	@EnumSource(value = Outcome.class, names = {
		"CONTACT_REMOVED", "CUSTOMER_DELETED"
	})
	void aDeletionIsPrioritized(final Outcome outcome) {
		service.log(CONTEXT.forContactRemoved("OTHER"), "customer-id", "2281", "party-id", outcome, null);

		verify(searchIndexMarker).mark("customer-id", true);
	}

	@Test
	void aStaleMessageMarksNothing() {
		service.log(CONTEXT, null, "2281", "party-id", STALE_MESSAGE_IGNORED, null);

		verify(technicalLogRepository).save(any());
		verifyNoInteractions(searchIndexMarker);
	}

	@Test
	void theLogIsReadWithTheLowerCasePartyIdAndMapped() {
		final var pageable = PageRequest.of(1, 5);
		final var created = OffsetDateTime.parse("2026-01-02T03:04:05.678Z");
		when(technicalLogRepository.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID, pageable)).thenReturn(new PageImpl<>(List.of(TechnicalLogEntity.create()
			.withId("id")
			.withOutcome(Outcome.CUSTOMER_DELETED)
			.withChannel(LogChannel.REST)
			.withPerformedBy("joe01doe")
			.withCreated(created)), pageable, 6));

		final var page = service.getPartyLog(MUNICIPALITY_ID, PARTY_ID.toUpperCase(), pageable);

		assertThat(page.getTotalElements()).isEqualTo(6);
		assertThat(page.getPageable()).isEqualTo(pageable);
		assertThat(page.getContent()).singleElement().satisfies(entry -> {
			assertThat(entry.getOutcome()).isEqualTo("CUSTOMER_DELETED");
			assertThat(entry.getChannel()).isEqualTo("REST");
			assertThat(entry.getPerformedBy()).isEqualTo("joe01doe");
			assertThat(entry.getCreated()).isEqualTo(created);
		});
	}

	@Test
	void aPartysRowsAreDeletedInBatchesUntilABatchIsNotFull(final CapturedOutput output) {
		runTheWork();
		when(technicalLogRepository.findIdsByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID, LIMIT)).thenReturn(ids("a", "b"), ids("c", "d"), ids("e"));
		when(technicalLogRepository.deleteAllByIdIn(any())).thenReturn(2, 2, 1);

		service.deletePartyLog(MUNICIPALITY_ID, PARTY_ID.toUpperCase(), null, CALLER);

		final var order = inOrder(deadlockRetry, technicalLogRepository);
		order.verify(deadlockRetry).execute(any());
		order.verify(technicalLogRepository).deleteAllByIdIn(List.of("a", "b"));
		order.verify(deadlockRetry).execute(any());
		order.verify(technicalLogRepository).deleteAllByIdIn(List.of("c", "d"));
		order.verify(deadlockRetry).execute(any());
		order.verify(technicalLogRepository).deleteAllByIdIn(List.of("e"));
		assertThat(output).contains(
			"The technical log was deleted over REST by joe01doe; type=adAccount: municipality 2281, createdBefore null, one party: true, rows deleted: 5")
			.doesNotContain(PARTY_ID);
	}

	/**
	 * The last batch is full, so one more batch is read, and that batch is empty and deletes nothing.
	 */
	@Test
	void aPartysRowsBeforeAPointInTimeAreDeletedAndAnEmptyBatchDeletesNothing(final CapturedOutput output) {
		final var createdBefore = OffsetDateTime.parse("2026-03-01T00:00:00+01:00");
		runTheWork();
		when(technicalLogRepository.findIdsByMunicipalityIdAndPartyIdAndCreatedBefore(MUNICIPALITY_ID, PARTY_ID, createdBefore, LIMIT)).thenReturn(ids("a", "b"), ids());
		when(technicalLogRepository.deleteAllByIdIn(List.of("a", "b"))).thenReturn(2);

		service.deletePartyLog(MUNICIPALITY_ID, PARTY_ID, createdBefore, CALLER);

		verify(deadlockRetry, times(2)).execute(any());
		verify(technicalLogRepository).deleteAllByIdIn(any());
		assertThat(output).contains("createdBefore 2026-03-01T00:00+01:00, one party: true, rows deleted: 2");
	}

	@Test
	void aMunicipalitysRowsBeforeAPointInTimeAreDeleted(final CapturedOutput output) {
		final var createdBefore = OffsetDateTime.parse("2025-01-01T00:00:00Z");
		runTheWork();
		when(technicalLogRepository.findIdsByMunicipalityIdAndCreatedBefore(MUNICIPALITY_ID, createdBefore, LIMIT)).thenReturn(ids("a"));
		when(technicalLogRepository.deleteAllByIdIn(List.of("a"))).thenReturn(1);

		service.deleteMunicipalityLog(MUNICIPALITY_ID, createdBefore, CALLER);

		verify(deadlockRetry).execute(any());
		assertThat(output).contains(
			"The technical log was deleted over REST by joe01doe; type=adAccount: municipality 2281, createdBefore 2025-01-01T00:00Z, one party: false, rows deleted: 1");
	}

	/**
	 * A forged line would follow a line break in a value from the request. Each line break is logged as a space.
	 */
	@Test
	void theCallerAndTheMunicipalityAreLoggedWithoutLineBreaks(final CapturedOutput output) {
		final var createdBefore = OffsetDateTime.parse("2025-01-01T00:00:00Z");
		final var municipalityId = "2281\r\nforged";
		final var caller = Identifier.create().withType(Identifier.Type.AD_ACCOUNT).withValue("joe01doe\nforged").withTypeString("adAccount");
		runTheWork();
		when(technicalLogRepository.findIdsByMunicipalityIdAndCreatedBefore(municipalityId, createdBefore, LIMIT)).thenReturn(ids());

		service.deleteMunicipalityLog(municipalityId, createdBefore, caller);

		assertThat(output).contains(
			"The technical log was deleted over REST by joe01doe forged; type=adAccount: municipality 2281  forged, createdBefore 2025-01-01T00:00Z, one party: false, rows deleted: 0");
	}

	@Test
	void aPointInTimeThatIsNowIsAccepted() {
		final var now = OffsetDateTime.ofInstant(NOW, ZoneOffset.ofHours(-5));
		runTheWork();
		when(technicalLogRepository.findIdsByMunicipalityIdAndCreatedBefore(MUNICIPALITY_ID, now, LIMIT)).thenReturn(ids());

		service.deleteMunicipalityLog(MUNICIPALITY_ID, now, CALLER);

		verify(technicalLogRepository).findIdsByMunicipalityIdAndCreatedBefore(MUNICIPALITY_ID, now, LIMIT);
		verifyNoMoreInteractions(technicalLogRepository);
	}

	@Test
	void aPointInTimeInTheFutureGives400AndDeletesNothing() {
		final var future = OffsetDateTime.ofInstant(NOW.plusMillis(1), ZoneOffset.UTC);

		assertThatThrownBy(() -> service.deletePartyLog(MUNICIPALITY_ID, PARTY_ID, future, CALLER))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST);
				assertThat(problem.getDetail()).isEqualTo("createdBefore must not be in the future");
			});
		assertThatThrownBy(() -> service.deleteMunicipalityLog(MUNICIPALITY_ID, future, CALLER))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST));
		verifyNoInteractions(technicalLogRepository, deadlockRetry);
	}

	/**
	 * The first batch is deleted and the second fails in every attempt. The deletion is logged on WARN with the rows that
	 * stay deleted, and not on INFO.
	 */
	@Test
	void aBatchThatFailsStopsTheDeletionAndTheRowsDeletedBeforeItAreLogged(final CapturedOutput output) {
		final var failure = new CannotAcquireLockException("Lock wait timeout exceeded");
		when(deadlockRetry.execute(any())).thenAnswer(invocation -> invocation.<Supplier<?>>getArgument(0).get()).thenThrow(failure);
		when(technicalLogRepository.findIdsByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID, LIMIT)).thenReturn(ids("a", "b"));
		when(technicalLogRepository.deleteAllByIdIn(List.of("a", "b"))).thenReturn(2);

		assertThatThrownBy(() -> service.deletePartyLog(MUNICIPALITY_ID, PARTY_ID, null, CALLER)).isSameAs(failure);

		verify(deadlockRetry, times(2)).execute(any());
		assertThat(lineWith(output, "A deletion of the technical log over REST")).contains("WARN",
			"A deletion of the technical log over REST by joe01doe; type=adAccount failed: municipality 2281, createdBefore null, one party: true, "
				+ "rows deleted before the failure: 2");
		assertThat(output).doesNotContain("The technical log was deleted over REST", PARTY_ID);
	}

	@Test
	void aMunicipalityDeletionThatFailsInTheFirstBatchIsLoggedWithNoRowsDeleted(final CapturedOutput output) {
		final var createdBefore = OffsetDateTime.parse("2025-01-01T00:00:00Z");
		final var failure = new CannotAcquireLockException("Lock wait timeout exceeded");
		when(deadlockRetry.execute(any())).thenThrow(failure);

		assertThatThrownBy(() -> service.deleteMunicipalityLog(MUNICIPALITY_ID, createdBefore, CALLER)).isSameAs(failure);

		assertThat(output).contains("A deletion of the technical log over REST by joe01doe; type=adAccount failed: municipality 2281, createdBefore 2025-01-01T00:00Z, "
			+ "one party: false, rows deleted before the failure: 0");
	}

	/**
	 * A month before 31 March is 28 February in the clock's zone, and the batches go on as long as they are full.
	 */
	@Test
	void thePurgeDeletesTheRowsOlderThanTheRetentionInEveryMunicipality(final CapturedOutput output) {
		final var cutoff = OffsetDateTime.parse("2026-02-28T12:15:30+01:00");
		runTheWork();
		when(technicalLogRepository.findIdsByCreatedBefore(cutoff, LIMIT)).thenReturn(ids("a", "b"), ids("c", "d"), ids());
		when(technicalLogRepository.deleteAllByIdIn(any())).thenReturn(2, 1);

		service.purge();

		verify(deadlockRetry, times(3)).execute(any());
		assertThat(output).contains("The retention purge deleted 3 rows created before 2026-02-28T12:15:30+01:00 from the technical log");
	}

	@Test
	void aPurgeThatFailsLogsTheRowsDeletedBeforeTheFailure(final CapturedOutput output) {
		final var cutoff = OffsetDateTime.parse("2026-02-28T12:15:30+01:00");
		final var failure = new CannotAcquireLockException("Lock wait timeout exceeded");
		when(deadlockRetry.execute(any())).thenAnswer(invocation -> invocation.<Supplier<?>>getArgument(0).get()).thenThrow(failure);
		when(technicalLogRepository.findIdsByCreatedBefore(cutoff, LIMIT)).thenReturn(ids("a", "b"));
		when(technicalLogRepository.deleteAllByIdIn(List.of("a", "b"))).thenReturn(2);

		assertThatThrownBy(service::purge).isSameAs(failure);

		assertThat(lineWith(output, "The retention purge")).contains("WARN",
			"The retention purge failed after deleting 2 rows created before 2026-02-28T12:15:30+01:00 from the technical log");
	}

	private void runTheWork() {
		when(deadlockRetry.execute(any())).thenAnswer(invocation -> invocation.<Supplier<?>>getArgument(0).get());
	}

	/**
	 * @return the only line in the output that contains the text
	 */
	private static String lineWith(final CapturedOutput output, final String text) {
		final var lines = output.getAll().lines().filter(line -> line.contains(text)).toList();
		assertThat(lines).as("lines with %s", text).hasSize(1);
		return lines.getFirst();
	}

	private static List<TechnicalLogId> ids(final String... ids) {
		return IntStream.range(0, ids.length).<TechnicalLogId>mapToObj(i -> () -> ids[i]).toList();
	}

	private static CustomerEntity customer() {
		return CustomerEntity.create().withId("customer-id").withMunicipalityId("2281").withPartyId("party-id").withProtectionLevel(SECRECY_MARKING);
	}
}
