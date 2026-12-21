package se.sundsvall.partyoverview.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.dept44.requestid.RequestId;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.api.model.Note;
import se.sundsvall.partyoverview.api.model.Participant;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.DeadlockRetry;
import se.sundsvall.partyoverview.integration.db.NoteHistoryRepository;
import se.sundsvall.partyoverview.integration.db.NoteRepository;
import se.sundsvall.partyoverview.integration.db.NoteRepository.NoteId;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.NoteEntity;
import se.sundsvall.partyoverview.integration.db.model.NoteHistoryEntity;
import se.sundsvall.partyoverview.integration.db.model.ParticipantEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ParticipantType;
import se.sundsvall.partyoverview.service.model.IfMatch;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.model.PreparedCustomer;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.PRECONDITION_FAILED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.NOTE_CREATED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.NOTE_DELETED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.NOTE_UPDATED;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;

@ExtendWith(MockitoExtension.class)
class NoteServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "81471222-5798-11e9-ae24-57fa13b361e1";
	private static final String NOTE_ID = "3c1d6a0e-5b8f-4f0a-9d2e-6f7a8b9c0d1e";
	private static final String REQUEST_ID = "request-id";
	private static final Identifier CALLER = Identifier.create().withType(Identifier.Type.AD_ACCOUNT).withValue("joe01doe");
	private static final LogContext CONTEXT = LogContext.rest(REQUEST_ID, "joe01doe");
	private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

	private static ValidatorFactory validatorFactory;

	@Mock
	private CustomerRepository customerRepository;

	@Mock
	private NoteRepository noteRepository;

	@Mock
	private NoteHistoryRepository noteHistoryRepository;

	@Mock
	private RestCustomerWriter restCustomerWriter;

	@Mock
	private CustomerDeletion customerDeletion;

	@Mock
	private TechnicalLogService technicalLogService;

	@Mock
	private DeadlockRetry deadlockRetry;

	@Mock
	private EntityManager entityManager;

	private NoteService service;

	@BeforeAll
	static void setUpValidator() {
		validatorFactory = Validation.buildDefaultValidatorFactory();
	}

	@AfterAll
	static void closeValidator() {
		validatorFactory.close();
	}

	@BeforeEach
	void setUp() {
		RequestId.init(REQUEST_ID);
		service = new NoteService(customerRepository, noteRepository, noteHistoryRepository, restCustomerWriter, customerDeletion, technicalLogService, deadlockRetry, JSON_MAPPER,
			validatorFactory.getValidator(), entityManager);
	}

	@AfterEach
	void tearDown() {
		RequestId.reset();
	}

	@Test
	void getNotesKeepsTheOrderOfThePageAndReadsTheParticipantsWithOneQuery() {
		final var customer = customer();
		final var pageable = PageRequest.of(0, 20);
		final var first = note(customer).withId("first");
		final var second = note(customer).withId("second");
		when(customerRepository.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(customer));
		when(noteRepository.findIdsByCustomerId(customer.getId(), pageable)).thenReturn(new PageImpl<>(List.of(noteId("second"), noteId("first")), pageable, 2));
		when(noteRepository.findWithParticipantsByIdIn(List.of("second", "first"))).thenReturn(List.of(first, second));

		final var page = service.getNotes(MUNICIPALITY_ID, PARTY_ID.toUpperCase(), List.of(), pageable);

		assertThat(page.getContent()).extracting(Note::getId).containsExactly("second", "first");
		assertThat(page.getTotalElements()).isEqualTo(2);
		assertThat(page.getContent().getFirst().getParticipants()).extracting(Participant::getValue).containsExactly(PARTY_ID);
	}

	@Test
	void getNotesWithNamespacesReadsTheGlobalNotesToo() {
		final var customer = customer();
		final var pageable = PageRequest.of(0, 20);
		when(customerRepository.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(customer));
		when(noteRepository.findIdsByCustomerIdAndNamespaceInOrCustomerIdAndNamespaceIsNull(customer.getId(), List.of("NS"), customer.getId(), pageable))
			.thenReturn(new PageImpl<>(List.of(), pageable, 0));

		assertThat(service.getNotes(MUNICIPALITY_ID, PARTY_ID, List.of("NS"), pageable)).isEmpty();

		verify(noteRepository, never()).findWithParticipantsByIdIn(any());
	}

	@Test
	void getNoteOfAnotherCustomerGives404() {
		final var customer = customer();
		when(customerRepository.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(customer));
		when(noteRepository.findByIdAndCustomerId(NOTE_ID, customer.getId())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getNote(MUNICIPALITY_ID, PARTY_ID, NOTE_ID.toUpperCase()))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(NOT_FOUND));

		verify(customerRepository).findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID);
		verify(noteRepository).findByIdAndCustomerId(NOTE_ID, customer.getId());
	}

	@Test
	void getHistoryOfAnUnknownCustomerGives404() {
		when(customerRepository.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getHistory(MUNICIPALITY_ID, PARTY_ID, NOTE_ID, PageRequest.of(0, 20)))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(NOT_FOUND));

		verify(customerRepository).findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID);
	}

	@Test
	void getHistory() {
		final var customer = customer();
		final var pageable = PageRequest.of(0, 20);
		when(customerRepository.findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID)).thenReturn(Optional.of(customer));
		when(noteRepository.findByIdAndCustomerId(NOTE_ID, customer.getId())).thenReturn(Optional.of(note(customer)));
		when(noteHistoryRepository.findByNoteId(NOTE_ID, pageable)).thenReturn(new PageImpl<>(List.of(NoteHistoryEntity.create()
			.withType("CREATED").withPerformedByType("AD_ACCOUNT").withPerformedBy("joe01doe")), pageable, 1));

		final var page = service.getHistory(MUNICIPALITY_ID, PARTY_ID, NOTE_ID, pageable);

		assertThat(page.getContent()).singleElement().satisfies(entry -> {
			assertThat(entry.getType()).isEqualTo("CREATED");
			assertThat(entry.getPerformedBy().getType()).isEqualTo("AD_ACCOUNT");
			assertThat(entry.getPerformedBy().getValue()).isEqualTo("joe01doe");
		});
		verify(customerRepository).findByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID);
		verify(noteRepository).findByIdAndCustomerId(NOTE_ID, customer.getId());
		verify(noteHistoryRepository).findByNoteId(NOTE_ID, pageable);
	}

	@Test
	void createNote() {
		runWritesDirectly();
		final var customer = customer();
		final var prepared = PreparedCustomer.existing(MUNICIPALITY_ID, PARTY_ID, PRIVATE);
		when(restCustomerWriter.prepare(MUNICIPALITY_ID, PARTY_ID)).thenReturn(prepared);
		when(restCustomerWriter.lockOrCreate(prepared, CONTEXT)).thenReturn(customer);
		when(noteRepository.save(any())).thenAnswer(invocation -> invocation.<NoteEntity>getArgument(0).withId(NOTE_ID));

		final var created = service.createNote(MUNICIPALITY_ID, PARTY_ID.toUpperCase(), Note.create()
			.withId("ignored")
			.withNamespace("NS")
			.withSubject("Samtal")
			.withBody("Kunden ringde.")
			.withParticipants(List.of(
				Participant.create().withType("partyId").withValue(" " + PARTY_ID.toUpperCase() + " "),
				Participant.create().withType("partyId").withValue(PARTY_ID)))
			.withVersion(7L)
			.withCreatedBy("someone"), CALLER);

		assertThat(created.getId()).isEqualTo(NOTE_ID);
		assertThat(created.getVersion()).isZero();
		assertThat(created.getCreatedBy()).isEqualTo("joe01doe");
		assertThat(created.getParticipants()).containsExactly(Participant.create().withType("partyId").withValue(PARTY_ID));
		final var saved = ArgumentCaptor.forClass(NoteEntity.class);
		final var history = ArgumentCaptor.forClass(NoteHistoryEntity.class);
		final var order = inOrder(restCustomerWriter, noteRepository, noteHistoryRepository, technicalLogService, entityManager);
		order.verify(restCustomerWriter).prepare(MUNICIPALITY_ID, PARTY_ID);
		order.verify(restCustomerWriter).lockOrCreate(prepared, CONTEXT);
		order.verify(noteRepository).save(saved.capture());
		order.verify(noteHistoryRepository).save(history.capture());
		order.verify(technicalLogService).log(CONTEXT.withObjectId(NOTE_ID), customer, NOTE_CREATED);
		order.verify(entityManager).flush();
		assertThat(saved.getValue().getCustomer()).isSameAs(customer);
		assertThat(saved.getValue().getNamespace()).isEqualTo("NS");
		assertThat(history.getValue().getType()).isEqualTo("CREATED");
		assertThat(history.getValue().getPerformedByType()).isEqualTo("AD_ACCOUNT");
		assertThat(history.getValue().getPerformedBy()).isEqualTo("joe01doe");
		assertThat(history.getValue().getOccurred()).isNotNull();
	}

	@Test
	void createNoteDoesNotWriteWhenThePartyIsUnknown() {
		when(restCustomerWriter.prepare(MUNICIPALITY_ID, PARTY_ID)).thenThrow(Problem.notFound("Neither Citizen nor LegalEntity knows the party"));
		final var note = Note.create().withBody("b");

		assertThatThrownBy(() -> service.createNote(MUNICIPALITY_ID, PARTY_ID, note, CALLER)).isInstanceOf(ThrowableProblem.class);

		verify(restCustomerWriter).prepare(MUNICIPALITY_ID, PARTY_ID);
		verifyNoInteractions(deadlockRetry);
	}

	@Test
	void updateNoteChangesTheMembersInThePatch() {
		runWritesDirectly();
		final var customer = customer();
		final var note = note(customer);
		lockNote(customer, note);

		final var updated = service.updateNote(MUNICIPALITY_ID, PARTY_ID, NOTE_ID, JSON_MAPPER.readTree("""
			{"subject": null, "participants": [{"type": "custom", "value": " Anna "}], "namespace": "OTHER", "id": "x", "version": 9, "createdBy": "x"}"""),
			new IfMatch(Set.of("3")), CALLER);

		assertThat(note.getSubject()).isNull();
		assertThat(note.getBody()).isEqualTo("Kunden ringde.");
		assertThat(note.getNamespace()).isEqualTo("NS");
		assertThat(note.getCreatedBy()).isEqualTo("ann02doe");
		assertThat(note.getModifiedBy()).isEqualTo("joe01doe");
		assertThat(note.getParticipants()).containsExactly(ParticipantEmbeddable.create().withType(ParticipantType.CUSTOM).withValue("Anna"));
		assertThat(updated.getSubject()).isNull();
		final var history = ArgumentCaptor.forClass(NoteHistoryEntity.class);
		verify(noteHistoryRepository).save(history.capture());
		assertThat(history.getValue().getType()).isEqualTo("UPDATED");
		assertThat(history.getValue().getPerformedBy()).isEqualTo("joe01doe");
		verify(technicalLogService).log(CONTEXT.withObjectId(NOTE_ID), customer, NOTE_UPDATED);
		verify(entityManager).flush();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"{\"participants\": null}", "{\"participants\": []}"
	})
	void updateNoteWithOnlyParticipantsIsAChange(final String patch) {
		runWritesDirectly();
		final var customer = customer();
		final var note = note(customer);
		lockNote(customer, note);

		service.updateNote(MUNICIPALITY_ID, PARTY_ID, NOTE_ID, JSON_MAPPER.readTree(patch), new IfMatch(Set.of("3")), CALLER);

		assertThat(note.getParticipants()).isEmpty();
		assertThat(note.getSubject()).isEqualTo("Samtal");
		assertThat(note.getModifiedBy()).isEqualTo("joe01doe");
		verify(noteHistoryRepository).save(any());
		verify(technicalLogService).log(CONTEXT.withObjectId(NOTE_ID), customer, NOTE_UPDATED);
		verify(entityManager).flush();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"{}", "{\"namespace\": \"OTHER\"}", "{\"subject\": \"Samtal\", \"body\": \"Kunden ringde.\"}",
		"{\"participants\": [{\"type\": \"partyId\", \"value\": \"81471222-5798-11E9-AE24-57FA13B361E1\"}]}"
	})
	void updateNoteThatChangesNothingKeepsTheVersion(final String patch) {
		runWritesDirectly();
		final var customer = customer();
		final var note = note(customer);
		lockNote(customer, note);

		final var updated = service.updateNote(MUNICIPALITY_ID, PARTY_ID, NOTE_ID, JSON_MAPPER.readTree(patch), new IfMatch(Set.of("3")), CALLER);

		assertThat(updated.getVersion()).isEqualTo(3L);
		assertThat(note.getModifiedBy()).isNull();
		verifyNoInteractions(noteHistoryRepository, technicalLogService);
	}

	@Test
	void updateNoteWithAnotherVersionGives412() {
		runWritesDirectly();
		final var customer = customer();
		lockNote(customer, note(customer));
		final var patch = JSON_MAPPER.readTree("{\"subject\": \"Nytt\"}");
		final var ifMatch = new IfMatch(Set.of("2", "4"));

		assertThatThrownBy(() -> service.updateNote(MUNICIPALITY_ID, PARTY_ID, NOTE_ID, patch, ifMatch, CALLER))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(PRECONDITION_FAILED));
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"{\"body\": null}", "{\"body\": \"\"}", "{\"subject\": \"%s\"}", "{\"participants\": [{\"type\": \"adaccount\", \"value\": \"joe01doe\"}]}"
	})
	void updateNoteThatGivesAnInvalidNoteGives400(final String patch) {
		runWritesDirectly();
		final var customer = customer();
		final var note = note(customer);
		lockNote(customer, note);
		final var patchNode = JSON_MAPPER.readTree(patch.formatted("s".repeat(256)));
		final var ifMatch = new IfMatch(Set.of("3"));

		assertThatThrownBy(() -> service.updateNote(MUNICIPALITY_ID, PARTY_ID, NOTE_ID, patchNode, ifMatch, CALLER))
			.isInstanceOf(ConstraintViolationException.class);
		assertThat(note.getBody()).isEqualTo("Kunden ringde.");
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"{\"participants\": \"joe01doe\"}", "{\"subject\": {\"a\": 1}}"
	})
	void updateNoteWithAMemberOfTheWrongTypeGives400(final String patch) {
		runWritesDirectly();
		final var customer = customer();
		lockNote(customer, note(customer));
		final var patchNode = JSON_MAPPER.readTree(patch);
		final var ifMatch = new IfMatch(Set.of("3"));

		assertThatThrownBy(() -> service.updateNote(MUNICIPALITY_ID, PARTY_ID, NOTE_ID, patchNode, ifMatch, CALLER))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST));
	}

	@ParameterizedTest
	@MethodSource("optimisticLockFailures")
	void anOptimisticLockFailureGives412(final RuntimeException failure) {
		when(deadlockRetry.execute(any())).thenThrow(failure);
		final var patch = JSON_MAPPER.readTree("{\"subject\": \"Nytt\"}");
		final var ifMatch = new IfMatch(Set.of("3"));

		assertThatThrownBy(() -> service.updateNote(MUNICIPALITY_ID, PARTY_ID, NOTE_ID, patch, ifMatch, CALLER))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(PRECONDITION_FAILED));
	}

	private static Stream<RuntimeException> optimisticLockFailures() {
		return Stream.of(new ObjectOptimisticLockingFailureException(NoteEntity.class, NOTE_ID), new OptimisticLockException("Row was updated"));
	}

	@Test
	void deleteNote() {
		runWritesDirectly();
		final var customer = customer();
		final var note = note(customer);
		lockNote(customer, note);

		service.deleteNote(MUNICIPALITY_ID, PARTY_ID.toUpperCase(), NOTE_ID.toUpperCase(), new IfMatch(Set.of("3")), CALLER);

		final var order = inOrder(restCustomerWriter, noteRepository, technicalLogService, entityManager, customerDeletion);
		order.verify(restCustomerWriter).lock(MUNICIPALITY_ID, PARTY_ID);
		order.verify(noteRepository).findByIdAndCustomerId(NOTE_ID, customer.getId());
		order.verify(noteRepository).delete(note);
		order.verify(entityManager).flush();
		order.verify(technicalLogService).log(CONTEXT.withObjectId(NOTE_ID), customer, NOTE_DELETED);
		order.verify(customerDeletion).deleteIfUnused(CONTEXT, customer);
	}

	@Test
	void deleteNoteWithAnotherVersionGives412AndDeletesNothing() {
		runWritesDirectly();
		final var customer = customer();
		lockNote(customer, note(customer));
		final var ifMatch = new IfMatch(Set.of());

		assertThatThrownBy(() -> service.deleteNote(MUNICIPALITY_ID, PARTY_ID, NOTE_ID, ifMatch, CALLER))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(PRECONDITION_FAILED));

		verify(noteRepository, never()).delete(any());
	}

	private void runWritesDirectly() {
		when(deadlockRetry.execute(any())).thenAnswer(invocation -> invocation.<Supplier<?>>getArgument(0).get());
	}

	private void lockNote(final CustomerEntity customer, final NoteEntity note) {
		when(restCustomerWriter.lock(MUNICIPALITY_ID, PARTY_ID)).thenReturn(customer);
		when(noteRepository.findByIdAndCustomerId(NOTE_ID, customer.getId())).thenReturn(Optional.of(note));
	}

	private static CustomerEntity customer() {
		return CustomerEntity.create().withId("customer-id").withMunicipalityId(MUNICIPALITY_ID).withPartyId(PARTY_ID).withPartyType(PRIVATE);
	}

	private static NoteEntity note(final CustomerEntity customer) {
		return NoteEntity.create()
			.withId(NOTE_ID)
			.withCustomer(customer)
			.withNamespace("NS")
			.withSubject("Samtal")
			.withBody("Kunden ringde.")
			.withParticipants(new HashSet<>(Set.of(ParticipantEmbeddable.create().withType(ParticipantType.PARTY_ID).withValue(PARTY_ID))))
			.withCreatedBy("ann02doe")
			.withVersion(3);
	}

	private static NoteId noteId(final String id) {
		return () -> id;
	}
}
