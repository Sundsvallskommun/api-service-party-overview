package se.sundsvall.partyoverview.service.message;

import jakarta.persistence.EntityManagerFactory;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.aopalliance.intercept.MethodInterceptor;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.dept44.requestid.RequestId;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.api.model.HistoryEntry;
import se.sundsvall.partyoverview.api.model.Note;
import se.sundsvall.partyoverview.api.model.Participant;
import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.NoteHistoryRepository;
import se.sundsvall.partyoverview.integration.db.NoteRepository;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.AddressType;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity;
import se.sundsvall.partyoverview.integration.legalentity.model.Officer;
import se.sundsvall.partyoverview.service.NoteService;
import se.sundsvall.partyoverview.service.model.IfMatch;
import tools.jackson.databind.json.JsonMapper;

import static java.time.ZoneId.systemDefault;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.PRECONDITION_FAILED;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POPULATION_REGISTRATION_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.VISITING_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.service.message.MessageTestData.COMPANY;
import static se.sundsvall.partyoverview.service.message.MessageTestData.MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OBJECT_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.ORGANIZATION_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OWNER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P1;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P2;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P4;
import static se.sundsvall.partyoverview.service.message.MessageTestData.PERSONAL_NUMBER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.PROFILE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOLE_TRADER;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.delete;
import static se.sundsvall.partyoverview.service.message.MessageTestData.legalEntity;
import static se.sundsvall.partyoverview.service.message.MessageTestData.privateParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.update;

/**
 * Writes notes through {@link NoteService} against the database: the customer that a new note creates, the deletion
 * of a customer whose last note is deleted, the technical log, and messages that change the same customer at the same
 * time.
 */
@ExtendWith(OutputCaptureExtension.class)
class NoteFlowTest extends AbstractMessageFlowTest {

	private static final Identifier CALLER = Identifier.create().withType(Identifier.Type.AD_ACCOUNT).withValue("joe01doe");
	private static final Identifier OTHER_CALLER = Identifier.create().withType(Identifier.Type.CUSTOM).withValue("the-chat-bot");
	private static final String SUBJECT = "Samtal om bygglov";
	private static final String BODY = "Kunden ringde om sitt bygglov.";
	private static final String PARTICIPANT = "Anna Berg";
	private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

	/** The persons that Citizen knows, by partyId */
	private final Map<String, Citizen> citizens = new HashMap<>();

	@Autowired
	private NoteService noteService;

	@Autowired
	private CustomerRepository customerRepository;

	@Autowired
	private NoteRepository noteRepository;

	@Autowired
	private NoteHistoryRepository noteHistoryRepository;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@BeforeEach
	void setupCitizen() {
		lenient().when(citizenIntegration.getCitizen(anyString(), anyString()))
			.thenAnswer(recorded(invocation -> Optional.ofNullable(citizens.get(invocation.<String>getArgument(1)))));
		lenient().when(citizenIntegration.getCitizens(anyString(), anyCollection())).thenAnswer(recorded(invocation -> {
			final Collection<String> partyIds = invocation.getArgument(1);
			final var answer = new LinkedHashMap<String, Citizen>();
			partyIds.stream().filter(citizens::containsKey).forEach(partyId -> answer.put(partyId, citizens.get(partyId)));
			return answer;
		}));
	}

	@Test
	void aPersonWhoIsNoCustomerBecomesOneWithCitizensAnswer(final CapturedOutput output) {
		citizens.put(P1, citizen(P1, SECRECY_MARKING));
		insertCustomer(MUNICIPALITY_ID, SOLE_TRADER, "ENTERPRISE", NONE, P1);

		final var note = createNote(P1, note("NS"), CALLER);

		assertThat(note.getId()).isNotNull();
		assertThat(note.getVersion()).isZero();
		assertThat(note.getCreatedBy()).isEqualTo("joe01doe");
		assertThat(note.getParticipants()).containsExactly(participant("adAccount", "ann02doe"), participant("custom", PARTICIPANT), participant("partyId", P2));
		assertThat(customer(P1))
			.containsEntry("party_type", "PRIVATE")
			.containsEntry("registry_party_id", P1)
			.containsEntry("registry_party_unknown", false)
			.containsEntry("protection_level", "SECRECY_MARKING")
			.containsEntry("name", "Sara Svensson");
		assertThat(customer(P1).get("name_address_source_modified")).isNotNull();
		assertThat(customerAddresses(P1)).containsExactly("POPULATION_REGISTRATION_ADDRESS:Storgatan 1");
		assertThat(registryPerson(P1))
			.containsEntry("protection", "SECRECY_MARKING")
			.containsEntry("classified", "J")
			.containsEntry("protected_nr", "J");
		assertThat(logRows(MUNICIPALITY_ID, P1)).extracting(row -> row.get("outcome")).containsExactlyInAnyOrder("CUSTOMER_CREATED", "PROTECTION_CHANGED", "NOTE_CREATED");
		assertThat(logRows(MUNICIPALITY_ID, P1)).allSatisfy(row -> assertThat(row)
			.containsEntry("channel", "REST")
			.containsEntry("request_id", REQUEST_ID)
			.containsEntry("performed_by", "joe01doe")
			.containsEntry("message_id", null)
			.containsEntry("source", null));
		assertThat(logRows(MUNICIPALITY_ID, P1)).filteredOn(row -> "NOTE_CREATED".equals(row.get("outcome"))).singleElement()
			.satisfies(row -> assertThat(row).containsEntry("object_id", note.getId()));
		assertThat(logRows(MUNICIPALITY_ID, P1)).filteredOn(row -> !"NOTE_CREATED".equals(row.get("outcome")))
			.allSatisfy(row -> assertThat(row).containsEntry("object_id", null));
		assertThat(marks()).containsKey(customerId(P1));
		assertThat(output).doesNotContain(SUBJECT, BODY, PARTICIPANT, "ann02doe");
	}

	@Test
	void anotherCustomerWhoseLevelChangesIsLoggedWithoutTheCallerAndTheObject() {
		citizens.put(P1, citizen(P1, SECRECY_MARKING));
		insertCustomer(MUNICIPALITY_ID, SOLE_TRADER, "ENTERPRISE", NONE, P1);

		createNote(P1, note(null), CALLER);

		assertThat(customer(SOLE_TRADER)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(logRows(MUNICIPALITY_ID, SOLE_TRADER)).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("outcome", "PROTECTION_CHANGED")
			.containsEntry("channel", "REST")
			.containsEntry("request_id", REQUEST_ID)
			.containsEntry("performed_by", null)
			.containsEntry("source", null)
			.containsEntry("object_type", null)
			.containsEntry("object_id", null)
			.containsEntry("protection_level", "SECRECY_MARKING"));
	}

	@Test
	void aPersonWithoutProtectionGetsNoProtectionChange() {
		citizens.put(P1, citizen(P1, NONE));

		createNote(P1, note(null), CALLER);

		assertThat(customer(P1)).containsEntry("protection_level", "NONE");
		assertThat(outcomes(P1)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "NOTE_CREATED");
	}

	@Test
	void aSoleTraderWhoIsNoCustomerGetsItsDataAndItsProtectedOwnersLevel() {
		personPartyIds.put(PERSONAL_NUMBER, OWNER);
		legalEntities.put(SOLE_TRADER, new LegalEntity(SOLE_TRADER, PERSONAL_NUMBER, "Sara Svenssons Firma", List.of(
			address(POSTAL_ADDRESS, "Box 1"), address(VISITING_ADDRESS, "Storgatan 2")), PROFILE));
		citizens.put(OWNER, citizen(OWNER, SECRECY_MARKING));

		createNote(SOLE_TRADER, note(null), CALLER);

		assertThat(customer(SOLE_TRADER))
			.containsEntry("party_type", "ENTERPRISE")
			.containsEntry("registry_party_id", OWNER)
			.containsEntry("registry_party_unknown", false)
			.containsEntry("protection_level", "SECRECY_MARKING")
			.containsEntry("name", "Sara Svenssons Firma");
		assertThat(customerAddresses(SOLE_TRADER)).containsExactly("POSTAL_ADDRESS:Box 1", "VISITING_ADDRESS:Storgatan 2");
		assertThat(profile(SOLE_TRADER)).containsEntry("legal_form_code", "49");
		assertThat(registryPerson(OWNER))
			.containsEntry("protection", "SECRECY_MARKING")
			.containsEntry("classified", "J")
			.containsEntry("protected_nr", "J");
		assertThat(customer(OWNER)).isNull();
		assertThat(outcomes(SOLE_TRADER)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "PROTECTION_CHANGED", "NOTE_CREATED");
		verify(legalEntityIntegration, never()).getOfficers(anyString(), anyString());
		assertNoNumberIsStored(PERSONAL_NUMBER.substring(2));
	}

	@Test
	void aCompanyWhoseOfficersCannotBeFetchedIsCreatedWithoutAProfile(final CapturedOutput output) {
		legalEntities.put(COMPANY, legalEntity(COMPANY, ORGANIZATION_NUMBER));
		when(legalEntityIntegration.getOfficers(anyString(), anyString())).thenThrow(new ServerProblem(BAD_GATEWAY, "5xx"));

		final var note = createNote(COMPANY, note(null), CALLER);

		assertThat(customer(COMPANY))
			.containsEntry("party_type", "ENTERPRISE")
			.containsEntry("registry_party_id", null)
			.containsEntry("protection_level", "NONE")
			.containsEntry("name", "Företaget AB");
		assertThat(profile(COMPANY)).isNull();
		assertThat(noteService.getNote(MUNICIPALITY_ID, COMPANY, note.getId()).getBody()).isEqualTo(BODY);
		assertThat(output)
			.contains("LegalEntity did not answer while a new company customer was looked up over REST. Customers concerned: 1, officers concerned: 0")
			.doesNotContain(COMPANY, ORGANIZATION_NUMBER);
	}

	/**
	 * The officer is also a customer, whose level is calculated again with Citizen's answer.
	 */
	@Test
	void aCompanyWhoseOfficersAreFoundGetsThemAndTheOfficersCustomerGetsItsLevel(final CapturedOutput output) {
		legalEntities.put(COMPANY, legalEntity(COMPANY, ORGANIZATION_NUMBER));
		personPartyIds.put(PERSONAL_NUMBER, P4);
		citizens.put(P4, citizen(P4, SECRECY_MARKING));
		officers.put(ORGANIZATION_NUMBER, List.of(new Officer("Anna Andersson", "Styrelseledamot", PERSONAL_NUMBER, "PERSONNUMMER")));
		insertCustomer(MUNICIPALITY_ID, P4, "PRIVATE", NONE, P4);

		createNote(COMPANY, note(null), CALLER);

		assertThat(customer(COMPANY))
			.containsEntry("party_type", "ENTERPRISE")
			.containsEntry("registry_party_id", null)
			.containsEntry("registry_party_unknown", false)
			.containsEntry("protection_level", "NONE");
		assertThat(profile(COMPANY)).containsEntry("legal_form_code", "49");
		assertThat(officerRows(COMPANY)).containsExactly(
			Map.of("name", "Anna Andersson", "role", "Styrelseledamot", "party_id", P4, "registry_party_id", P4, "fallback_protection", ""));
		assertThat(registryPerson(P4)).containsEntry("protection", "SECRECY_MARKING");
		assertThat(customer(P4)).containsEntry("protection_level", "SECRECY_MARKING");
		assertThat(logRows(MUNICIPALITY_ID, P4)).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("outcome", "PROTECTION_CHANGED")
			.containsEntry("channel", "REST")
			.containsEntry("performed_by", null)
			.containsEntry("object_id", null));
		assertThat(outcomes(COMPANY)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "NOTE_CREATED");
		assertNoNumberIsStored(PERSONAL_NUMBER.substring(2), ORGANIZATION_NUMBER);
		assertThat(output).doesNotContain(PERSONAL_NUMBER.substring(2), ORGANIZATION_NUMBER, COMPANY, P4, "Anna Andersson");
	}

	@Test
	void aPartyThatNeitherCitizenNorLegalEntityKnowsGives404() {
		final var note = note(null);

		assertThatThrownBy(() -> createNote(P1, note, CALLER))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(NOT_FOUND));

		assertThat(customer(P1)).isNull();
		assertThat(outcomes(P1)).isEmpty();
	}

	static Stream<RuntimeException> noAnswers() {
		return MessageTestData.noAnswers();
	}

	@ParameterizedTest
	@MethodSource("noAnswers")
	void noAnswerWhileThePartyTypeIsDecidedGives503AndWritesNothing(final RuntimeException failure) {
		when(citizenIntegration.getCitizen(anyString(), anyString())).thenThrow(failure);
		final var note = note(null);

		assertThatThrownBy(() -> createNote(P1, note, CALLER))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(SERVICE_UNAVAILABLE));

		assertThat(customer(P1)).isNull();
		assertThat(outcomes(P1)).isEmpty();
		verify(legalEntityIntegration, never()).getLegalEntity(anyString(), anyString());
	}

	@Test
	void aRefusalWhileThePartyTypeIsDecidedGives502AndWritesNothing() {
		when(legalEntityIntegration.getLegalEntity(anyString(), anyString())).thenThrow(new ClientProblem(FORBIDDEN, "403"));
		final var note = note(null);

		assertThatThrownBy(() -> createNote(P1, note, CALLER))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY));

		assertThat(customer(P1)).isNull();
	}

	@Test
	void aNoteIsReadWithItsHistoryAndOnlyItsCustomerFindsIt() {
		citizens.put(P1, citizen(P1, NONE));
		citizens.put(P2, citizen(P2, NONE));
		final var note = createNote(P1, note("NS"), CALLER);
		createNote(P2, note(null), CALLER);

		assertSameNote(noteService.getNote(MUNICIPALITY_ID, P1.toUpperCase(), note.getId().toUpperCase()), note);
		assertThat(noteService.getHistory(MUNICIPALITY_ID, P1, note.getId(), PageRequest.of(0, 20, Sort.by(Sort.Order.desc("occurred")))).getContent())
			.singleElement()
			.satisfies(entry -> {
				assertThat(entry.getType()).isEqualTo("CREATED");
				assertThat(entry.getPerformedBy().getType()).isEqualTo("AD_ACCOUNT");
				assertThat(entry.getPerformedBy().getValue()).isEqualTo("joe01doe");
			});
		assertThatThrownBy(() -> noteService.getNote(MUNICIPALITY_ID, P2, note.getId()))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(NOT_FOUND));
		assertThatThrownBy(() -> updateNote(P2, note.getId(), "{\"subject\": \"x\"}", "0", CALLER))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(NOT_FOUND));
		assertThatThrownBy(() -> deleteNote(P2, note.getId(), "0"))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(NOT_FOUND));
		assertSameNote(noteService.getNote(MUNICIPALITY_ID, P1, note.getId()), note);
	}

	@Test
	void theListHasTheNamespacesNotesAndTheGlobalOnesWithTheParticipantsReadInOneQuery() {
		citizens.put(P1, citizen(P1, NONE));
		final var inA = createNote(P1, note("A"), CALLER);
		final var inB = createNote(P1, note("B"), CALLER);
		final var global = createNote(P1, note(null), CALLER);
		final var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.clear();
		statistics.setStatisticsEnabled(true);
		final List<Note> all;
		try {
			all = noteService.getNotes(MUNICIPALITY_ID, P1, List.of(), PageRequest.of(0, 20, Sort.by(Sort.Order.desc("created"), Sort.Order.desc("id")))).getContent();
		} finally {
			statistics.setStatisticsEnabled(false);
		}

		assertThat(all).extracting(Note::getId).containsExactlyInAnyOrder(inA.getId(), inB.getId(), global.getId());
		assertThat(all).allSatisfy(note -> assertThat(note.getParticipants()).hasSize(3));
		// The customer, the page's ids and the notes, whose participants are loaded by the last query and never fetched one by
		// one
		assertThat(statistics.getQueryExecutionCount()).isEqualTo(3);
		assertThat(statistics.getCollectionLoadCount()).isEqualTo(3);
		assertThat(statistics.getCollectionFetchCount()).isZero();
		assertThat(noteService.getNotes(MUNICIPALITY_ID, P1, List.of("A"), PageRequest.of(0, 20)).getContent())
			.extracting(Note::getId)
			.containsExactlyInAnyOrder(inA.getId(), global.getId());
		assertThat(global.getNamespace()).isNull();
	}

	/**
	 * The creator changes only the participants a second time, so no column of the note itself changes, and the new
	 * version and {@code modified} come from the changed list alone. {@code modified} is first set far back, so that the
	 * new value cannot be the one that was stored.
	 */
	@Test
	void aChangeOfOnlyTheParticipantsIsANewVersionAndTheNamespaceAndCreatorAreKept() {
		citizens.put(P1, citizen(P1, NONE));
		final var created = createNote(P1, note("NS"), CALLER);
		updateNote(P1, created.getId(), "{\"participants\": [{\"type\": \"custom\", \"value\": \"Al\"}]}", "0", CALLER);
		jdbcTemplate.update("update note set modified = '2026-01-01 00:00:00' where id = ?", created.getId());
		jdbcTemplate.update("delete from search_index_queue");

		final var updated = updateNote(P1, created.getId(), """
			{"participants": [{"type": "custom", "value": "Bo"}], "namespace": "OTHER", "createdBy": "x", "version": 7}""", "1", CALLER);

		assertThat(updated.getVersion()).isEqualTo(2L);
		assertThat(updated.getParticipants()).containsExactly(participant("custom", "Bo"));
		assertThat(updated.getNamespace()).isEqualTo("NS");
		assertThat(updated.getSubject()).isEqualTo(SUBJECT);
		assertThat(updated.getCreatedBy()).isEqualTo("joe01doe");
		assertThat(updated.getModifiedBy()).isEqualTo("joe01doe");
		assertThat(updated.getModified()).isAfter(OffsetDateTime.now(systemDefault()).minusHours(1));
		assertSameNote(noteService.getNote(MUNICIPALITY_ID, P1, created.getId()), updated);
		assertThat(noteService.getHistory(MUNICIPALITY_ID, P1, created.getId(), PageRequest.of(0, 20, Sort.by(Sort.Order.desc("occurred")))).getContent())
			.extracting(HistoryEntry::getType, entry -> entry.getPerformedBy().getType(), entry -> entry.getPerformedBy().getValue())
			.containsExactlyInAnyOrder(
				tuple("UPDATED", "AD_ACCOUNT", "joe01doe"),
				tuple("UPDATED", "AD_ACCOUNT", "joe01doe"),
				tuple("CREATED", "AD_ACCOUNT", "joe01doe"));
		assertThat(logRows(MUNICIPALITY_ID, P1)).filteredOn(row -> "NOTE_UPDATED".equals(row.get("outcome"))).hasSize(2)
			.allSatisfy(row -> assertThat(row)
				.containsEntry("object_id", created.getId())
				.containsEntry("performed_by", "joe01doe"));
		assertThat(marks()).containsOnlyKeys(customerId(P1));
	}

	@Test
	void aPatchThatChangesNothingKeepsTheVersionAndWritesNothing() {
		citizens.put(P1, citizen(P1, NONE));
		final var created = createNote(P1, note("NS"), CALLER);

		final var updated = updateNote(P1, created.getId(), "{\"subject\": \"%s\", \"namespace\": \"OTHER\"}".formatted(SUBJECT), "0", CALLER);

		assertSameNote(updated, created);
		assertThat(outcomes(P1)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "NOTE_CREATED");
	}

	@Test
	void aPatchOrDeletionWithAnotherVersionGives412AndChangesNothing() {
		citizens.put(P1, citizen(P1, NONE));
		final var created = createNote(P1, note(null), CALLER);

		assertThatThrownBy(() -> updateNote(P1, created.getId(), "{\"subject\": \"Nytt\"}", "1", CALLER))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(PRECONDITION_FAILED));
		assertThatThrownBy(() -> deleteNote(P1, created.getId(), "1"))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(PRECONDITION_FAILED));

		assertSameNote(noteService.getNote(MUNICIPALITY_ID, P1, created.getId()), created);
	}

	@Test
	void twoPatchesOfTheSameVersionAtTheSameTimeGiveOneChangeAndOne412() throws Exception {
		citizens.put(P1, citizen(P1, NONE));
		final var created = createNote(P1, note(null), CALLER);
		final Supplier<Object> first = () -> outcomeOf(() -> updateNote(P1, created.getId(), "{\"subject\": \"Första\"}", "0", CALLER));
		final Supplier<Object> second = () -> outcomeOf(() -> updateNote(P1, created.getId(), "{\"subject\": \"Andra\"}", "0", OTHER_CALLER));

		final var release = new CountDownLatch(1);
		final var holder = holdLock(LOCK_CUSTOMER, customerId(P1), release, () -> {});
		final List<Object> results = new ArrayList<>();
		try {
			final var firstPatch = CompletableFuture.supplyAsync(first);
			awaitWaiting(WAITS_FOR_A_CUSTOMER, 1);
			final var secondPatch = CompletableFuture.supplyAsync(second);
			awaitWaiting(WAITS_FOR_A_CUSTOMER, 2);
			release.countDown();
			results.add(firstPatch.get(30, SECONDS));
			results.add(secondPatch.get(30, SECONDS));
		} finally {
			release.countDown();
			holder.get(30, SECONDS);
		}

		assertThat(results).filteredOn(Note.class::isInstance).singleElement()
			.satisfies(note -> assertThat(((Note) note).getVersion()).isEqualTo(1L));
		assertThat(results).filteredOn(ThrowableProblem.class::isInstance).singleElement()
			.satisfies(problem -> assertThat(((ThrowableProblem) problem).getStatus()).isEqualTo(PRECONDITION_FAILED));
		assertThat(noteService.getNote(MUNICIPALITY_ID, P1, created.getId()).getVersion()).isEqualTo(1L);
	}

	@Test
	void deletingTheLastNoteDeletesTheCustomerAndThePersonsRowsFromTheSourcesElsewhere() {
		citizens.put(P1, citizen(P1, NONE));
		final var created = createNote(P1, note(null), CALLER);
		final var otherCustomerId = insertCustomer(MUNICIPALITY_ID, P2, "PRIVATE", NONE, P2);
		insertContact(otherCustomerId, SOURCE, P1);
		insertContact(otherCustomerId, "LEGAL_ENTITY", P1);
		insertContact(otherCustomerId, "REST", P1);

		deleteNote(P1, created.getId(), "0");

		assertThat(customer(P1)).isNull();
		assertThat(contacts(P2)).extracting(row -> row.get("source")).containsExactly("LEGAL_ENTITY", "REST");
		assertThat(logRows(MUNICIPALITY_ID, P1)).filteredOn(row -> List.of("NOTE_DELETED", "CUSTOMER_DELETED").contains(row.get("outcome")))
			.hasSize(2)
			.allSatisfy(row -> assertThat(row)
				.containsEntry("channel", "REST")
				.containsEntry("request_id", REQUEST_ID)
				.containsEntry("performed_by", "joe01doe"));
		assertThat(logRows(MUNICIPALITY_ID, P1)).filteredOn(row -> "NOTE_DELETED".equals(row.get("outcome"))).singleElement()
			.satisfies(row -> assertThat(row).containsEntry("object_id", created.getId()));
		assertThat(logRows(MUNICIPALITY_ID, P2)).singleElement().satisfies(row -> assertThat(row)
			.containsEntry("outcome", "CONTACT_REMOVED")
			.containsEntry("channel", "REST")
			.containsEntry("source", SOURCE)
			.containsEntry("object_id", null));
		assertThat(noteRepository.existsById(created.getId())).isFalse();
	}

	@Test
	void aCustomerWithAnEngagementIsKeptWhenItsLastNoteIsDeleted() {
		citizens.put(P1, citizen(P1, NONE));
		handle(update(1, privateParty(P1, "APPLICANT")));
		final var created = createNote(P1, note(null), CALLER);
		jdbcTemplate.update("delete from search_index_queue");

		deleteNote(P1, created.getId(), "0");

		assertThat(customer(P1)).isNotNull();
		assertThat(outcomes(P1)).contains("NOTE_DELETED").doesNotContain("CUSTOMER_DELETED");
		assertThat(marks()).containsOnlyKeys(customerId(P1));
	}

	@Test
	void aNoteWhoseCustomerWasDeletedGives404AndTheCustomerIsNotCreatedAgain() {
		citizens.put(P1, citizen(P1, NONE));
		final var created = createNote(P1, note(null), CALLER);
		jdbcTemplate.update("delete from customer where municipality_id = ? and party_id = ?", MUNICIPALITY_ID, P1);

		assertThatThrownBy(() -> updateNote(P1, created.getId(), "{\"subject\": \"Nytt\"}", "0", CALLER))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(NOT_FOUND));
		assertThatThrownBy(() -> deleteNote(P1, created.getId(), "0"))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(NOT_FOUND));

		assertThat(customer(P1)).isNull();
	}

	/**
	 * A message creates the customer after the note looked for it, but before the note's transaction. The note is written
	 * on the message's customer, whose data is kept.
	 */
	@Test
	void aCustomerThatAMessageCreatesMeanwhileIsUsed() {
		citizens.put(P1, citizen(P1, SECRECY_MARKING));
		final var raced = new AtomicBoolean();
		final MethodInterceptor messageCreatesTheCustomer = invocation -> {
			final var result = invocation.proceed();
			if ("findByMunicipalityIdAndPartyId".equals(invocation.getMethod().getName()) && P1.equals(invocation.getArguments()[1])
				&& ((Optional<?>) result).isEmpty() && raced.compareAndSet(false, true)) {
				CompletableFuture.runAsync(() -> handle(update(1, privateParty(P1, "APPLICANT")))).join();
			}
			return result;
		};
		final Note created;
		final var advised = (Advised) customerRepository;
		advised.addAdvice(0, messageCreatesTheCustomer);
		try {
			created = createNote(P1, note(null), CALLER);
		} finally {
			advised.removeAdvice(messageCreatesTheCustomer);
		}

		assertThat(raced).isTrue();
		assertThat(engagement(P1, SOURCE, OBJECT_ID)).isNotNull();
		assertThat(customer(P1))
			.containsEntry("protection_level", "SECRECY_MARKING")
			.containsEntry("name", null)
			.containsEntry("name_address_source_modified", null);
		assertThat(outcomes(P1)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "PROTECTION_CHANGED", "ENGAGEMENT_CREATED", "NOTE_CREATED");
		assertSameNote(noteService.getNote(MUNICIPALITY_ID, P1, created.getId()), created);
	}

	/**
	 * Another transaction creates the customer and commits after the note's transaction found no customer, but before it
	 * creates the customer. The insert gives a duplicate key, and the second attempt writes the note on that customer.
	 */
	@Test
	void aDuplicateKeyFromACustomerCreatedAtTheSameTimeIsRunAgain(final CapturedOutput output) {
		citizens.put(P1, citizen(P1, NONE));
		final var raced = new AtomicBoolean();
		final MethodInterceptor createElsewhere = invocation -> {
			final var result = invocation.proceed();
			if ("findForUpdateByMunicipalityIdAndPartyId".equals(invocation.getMethod().getName()) && P1.equals(invocation.getArguments()[1])
				&& ((Optional<?>) result).isEmpty() && raced.compareAndSet(false, true)) {
				CompletableFuture.runAsync(() -> insertCustomer(MUNICIPALITY_ID, P1, "PRIVATE", NONE, P1)).join();
			}
			return result;
		};
		final Note created;
		final var advised = (Advised) customerRepository;
		advised.addAdvice(0, createElsewhere);
		try {
			created = createNote(P1, note(null), CALLER);
		} finally {
			advised.removeAdvice(createElsewhere);
		}

		assertThat(raced).isTrue();
		assertThat(output).contains("The transaction failed in attempt 1 of 3");
		assertThat(jdbcTemplate.queryForObject("select count(*) from customer where municipality_id = ? and party_id = ?", Integer.class, MUNICIPALITY_ID, P1))
			.isOne();
		assertThat(outcomes(P1)).containsExactly("NOTE_CREATED");
		assertSameNote(noteService.getNote(MUNICIPALITY_ID, P1, created.getId()), created);
	}

	/**
	 * A message deletes the customer after the note found it, but before the note's transaction. The note's transaction
	 * creates the customer again, without a foreign key error.
	 */
	@Test
	void aCustomerThatAMessageDeletesMeanwhileIsCreatedAgain() {
		citizens.put(P1, citizen(P1, NONE));
		handle(update(1, privateParty(P1, "APPLICANT")));
		final var raced = new AtomicBoolean();
		final MethodInterceptor messageDeletesTheCustomer = invocation -> {
			final var result = invocation.proceed();
			if ("findByMunicipalityIdAndPartyId".equals(invocation.getMethod().getName()) && P1.equals(invocation.getArguments()[1])
				&& ((Optional<?>) result).isPresent() && raced.compareAndSet(false, true)) {
				CompletableFuture.runAsync(() -> handle(delete(2))).join();
			}
			return result;
		};
		final Note created;
		final var advised = (Advised) customerRepository;
		advised.addAdvice(0, messageDeletesTheCustomer);
		try {
			created = createNote(P1, note(null), CALLER);
		} finally {
			advised.removeAdvice(messageDeletesTheCustomer);
		}

		assertThat(raced).isTrue();
		assertThat(customer(P1))
			.containsEntry("party_type", "PRIVATE")
			.containsEntry("registry_party_id", P1)
			.containsEntry("protection_level", "NONE");
		assertThat(outcomes(P1)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "ENGAGEMENT_CREATED", "ENGAGEMENT_REMOVED", "CUSTOMER_DELETED", "CUSTOMER_CREATED",
			"NOTE_CREATED");
		assertSameNote(noteService.getNote(MUNICIPALITY_ID, P1, created.getId()), created);
	}

	/**
	 * A message deletes the customer while the note's transaction waits for the customer's lock. When the lock is
	 * released the customer is gone, so the note's transaction creates it again, without a foreign key error.
	 */
	@Test
	void aCustomerThatAMessageDeletesWhileTheNoteWaitsForItsLockIsCreatedAgain() throws Exception {
		citizens.put(P1, citizen(P1, NONE));
		handle(update(1, privateParty(P1, "APPLICANT")));
		final var deletedId = customerId(P1);
		final var release = new CountDownLatch(1);
		final var holder = holdLock(LOCK_CUSTOMER, deletedId, release, () -> customerRepository.deleteAllByIdIn(List.of(deletedId)));

		final var note = CompletableFuture.supplyAsync(() -> createNote(P1, note(null), CALLER));
		awaitWaiting(WAITS_FOR_A_CUSTOMER, 1);
		release.countDown();
		holder.get(30, SECONDS);
		final var created = note.get(30, SECONDS);

		assertThat(customerId(P1)).isNotEqualTo(deletedId);
		assertThat(customer(P1))
			.containsEntry("party_type", "PRIVATE")
			.containsEntry("registry_party_id", P1);
		assertThat(outcomes(P1)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "ENGAGEMENT_CREATED", "CUSTOMER_CREATED", "NOTE_CREATED");
		assertSameNote(noteService.getNote(MUNICIPALITY_ID, P1, created.getId()), created);
	}

	/**
	 * Another transaction changes the note's version without the customer's lock after the write has read the note, so
	 * the version check when the write is flushed fails.
	 */
	@Test
	void aNoteChangedWithoutTheCustomersLockGives412AndChangesNothing() {
		citizens.put(P1, citizen(P1, NONE));
		final var created = createNote(P1, note("NS"), CALLER);
		final MethodInterceptor changeElsewhere = invocation -> {
			if (List.of("save", "delete").contains(invocation.getMethod().getName())) {
				CompletableFuture.runAsync(() -> jdbcTemplate.update("update note set version = version + 1 where id = ?", created.getId())).join();
			}
			return invocation.proceed();
		};
		final var historyAdvised = (Advised) noteHistoryRepository;
		final var noteAdvised = (Advised) noteRepository;
		historyAdvised.addAdvice(0, changeElsewhere);
		noteAdvised.addAdvice(0, changeElsewhere);
		final Object updated;
		final Object deleted;
		try {
			updated = outcomeOf(() -> updateNote(P1, created.getId(), "{\"subject\": null}", "0", OTHER_CALLER));
			deleted = outcomeOf(() -> {
				deleteNote(P1, created.getId(), "1");
				return null;
			});
		} finally {
			historyAdvised.removeAdvice(changeElsewhere);
			noteAdvised.removeAdvice(changeElsewhere);
		}

		assertThat(List.of(updated, deleted)).allSatisfy(outcome -> assertThat(outcome)
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(PRECONDITION_FAILED)));
		final var stored = noteService.getNote(MUNICIPALITY_ID, P1, created.getId());
		assertThat(stored.getVersion()).isEqualTo(2L);
		assertThat(stored.getSubject()).isEqualTo(SUBJECT);
		assertThat(outcomes(P1)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "NOTE_CREATED");
	}

	@Test
	void aWriteThatMeetsALockFailureIsRunAgain(final CapturedOutput output) {
		citizens.put(P1, citizen(P1, NONE));
		final var failed = new AtomicBoolean();
		final MethodInterceptor failOnce = invocation -> {
			if ("save".equals(invocation.getMethod().getName()) && failed.compareAndSet(false, true)) {
				throw new CannotAcquireLockException("Deadlock found when trying to get lock");
			}
			return invocation.proceed();
		};
		final Note created;
		final var advised = (Advised) noteRepository;
		advised.addAdvice(0, failOnce);
		try {
			created = createNote(P1, note(null), CALLER);
		} finally {
			advised.removeAdvice(failOnce);
		}

		assertThat(failed).isTrue();
		assertThat(output).contains("The transaction failed in attempt 1 of 3");
		assertThat(outcomes(P1)).containsExactlyInAnyOrder("CUSTOMER_CREATED", "NOTE_CREATED");
		assertThat(noteService.getNotes(MUNICIPALITY_ID, P1, List.of(), PageRequest.of(0, 20)).getContent()).singleElement().satisfies(note -> assertSameNote(note, created));
	}

	private Note createNote(final String partyId, final Note note, final Identifier caller) {
		return withRequestId(() -> noteService.createNote(MUNICIPALITY_ID, partyId, note, caller));
	}

	private Note updateNote(final String partyId, final String noteId, final String patch, final String ifMatch, final Identifier caller) {
		return withRequestId(() -> noteService.updateNote(MUNICIPALITY_ID, partyId, noteId, JSON_MAPPER.readTree(patch), new IfMatch(Set.of(ifMatch)), caller));
	}

	private void deleteNote(final String partyId, final String noteId, final String ifMatch) {
		withRequestId(() -> {
			noteService.deleteNote(MUNICIPALITY_ID, partyId, noteId, new IfMatch(Set.of(ifMatch)), CALLER);
			return null;
		});
	}

	private static <T> T withRequestId(final Supplier<T> call) {
		RequestId.init(REQUEST_ID);
		try {
			return call.get();
		} finally {
			RequestId.reset();
		}
	}

	/**
	 * @return the note, or the problem that the call threw
	 */
	private static Object outcomeOf(final Supplier<Note> call) {
		try {
			return call.get();
		} catch (final ThrowableProblem problem) {
			return problem;
		}
	}

	private static Note note(final String namespace) {
		return Note.create()
			.withNamespace(namespace)
			.withSubject(SUBJECT)
			.withBody(BODY)
			.withParticipants(List.of(participant("partyId", P2.toUpperCase()), participant("custom", PARTICIPANT), participant("adAccount", "ann02doe"),
				participant("partyId", P2)));
	}

	private static Participant participant(final String type, final String value) {
		return Participant.create().withType(type).withValue(value);
	}

	private static Citizen citizen(final String partyId, final ProtectionLevel level) {
		return new Citizen(partyId, level, level == NONE ? "N" : "J", level == NONE ? "N" : "J", "Sara Svensson",
			List.of(address(POPULATION_REGISTRATION_ADDRESS, "Storgatan 1")));
	}

	private static AddressEmbeddable address(final AddressType type, final String street) {
		return AddressEmbeddable.create().withAddressType(type).withStreet(street).withPostalCode("851 85").withCity("SUNDSVALL");
	}

	/**
	 * Compares the notes with their times as instants, since a time read from the database can have another offset.
	 */
	private static void assertSameNote(final Note actual, final Note expected) {
		assertThat(actual).usingRecursiveComparison().withComparatorForType(OffsetDateTime.timeLineOrder(), OffsetDateTime.class).isEqualTo(expected);
	}
}
