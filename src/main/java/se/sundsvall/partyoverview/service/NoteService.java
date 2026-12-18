package se.sundsvall.partyoverview.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.dept44.requestid.RequestId;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.api.model.HistoryEntry;
import se.sundsvall.partyoverview.api.model.Note;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.DeadlockRetry;
import se.sundsvall.partyoverview.integration.db.NoteHistoryRepository;
import se.sundsvall.partyoverview.integration.db.NoteRepository;
import se.sundsvall.partyoverview.integration.db.NoteRepository.NoteId;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.NoteEntity;
import se.sundsvall.partyoverview.integration.db.model.NoteHistoryEntity;
import se.sundsvall.partyoverview.service.mapper.HistoryMapper;
import se.sundsvall.partyoverview.service.model.IfMatch;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.util.MergePatchUtil;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.toMap;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.PRECONDITION_FAILED;
import static org.springframework.transaction.annotation.Isolation.REPEATABLE_READ;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.NOTE_CREATED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.NOTE_DELETED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.NOTE_UPDATED;
import static se.sundsvall.partyoverview.service.CustomerService.CUSTOMER_NOT_FOUND;
import static se.sundsvall.partyoverview.service.mapper.NoteMapper.toNote;
import static se.sundsvall.partyoverview.service.mapper.NoteMapper.toParticipantEmbeddables;

/**
 * Reads and writes the customers' notes (§6.1).
 * <p>
 * A write locks the customer with {@code FOR UPDATE} before it reads the note, in a transaction that
 * {@link DeadlockRetry} runs with READ COMMITTED (§3.6). A new note creates its customer when it is missing, with what
 * Citizen or LegalEntity answered before the transaction. A change or a deletion never creates the customer. A change
 * and a deletion require the note's version in {@code If-Match}. Every write is logged in the technical log with the
 * note's id and the caller, but never with the note's subject, text or participants.
 */
@Service
public class NoteService {

	private static final String NOTE_NOT_FOUND = "The note is not found at the customer";
	private static final String NOTE_CHANGED = "The note has been changed since it was read. Read it again and repeat the change";
	private static final Set<String> PATCHABLE_FIELDS = Set.of("subject", "body", "participants");
	private static final String CREATED = "CREATED";
	private static final String UPDATED = "UPDATED";

	private final CustomerRepository customerRepository;
	private final NoteRepository noteRepository;
	private final NoteHistoryRepository noteHistoryRepository;
	private final RestCustomerWriter restCustomerWriter;
	private final CustomerDeletion customerDeletion;
	private final TechnicalLogService technicalLogService;
	private final DeadlockRetry deadlockRetry;
	private final JsonMapper jsonMapper;
	private final Validator validator;
	private final EntityManager entityManager;

	public NoteService(final CustomerRepository customerRepository, final NoteRepository noteRepository, final NoteHistoryRepository noteHistoryRepository,
		final RestCustomerWriter restCustomerWriter, final CustomerDeletion customerDeletion, final TechnicalLogService technicalLogService,
		final DeadlockRetry deadlockRetry, final JsonMapper jsonMapper, final Validator validator, final EntityManager entityManager) {
		this.customerRepository = customerRepository;
		this.noteRepository = noteRepository;
		this.noteHistoryRepository = noteHistoryRepository;
		this.restCustomerWriter = restCustomerWriter;
		this.customerDeletion = customerDeletion;
		this.technicalLogService = technicalLogService;
		this.deadlockRetry = deadlockRetry;
		this.jsonMapper = jsonMapper;
		this.validator = validator;
		this.entityManager = entityManager;
	}

	/**
	 * Reads a page of the customer's notes. With a namespace filter the notes without a namespace are read too. The
	 * participants of the page's notes are read with one query.
	 *
	 * @param  municipalityId   the municipality
	 * @param  partyId          the customer's partyId, in any case
	 * @param  namespaces       the namespaces whose notes are read besides the global ones, or empty for all
	 * @param  pageable         the page and its order
	 * @return                  the page
	 * @throws ThrowableProblem 404 when the municipality has no customer with the partyId
	 */
	@Transactional(readOnly = true, isolation = REPEATABLE_READ)
	public Page<Note> getNotes(final String municipalityId, final String partyId, final Collection<String> namespaces, final Pageable pageable) {
		final var customer = findCustomer(municipalityId, partyId);
		final var ids = namespaces.isEmpty()
			? noteRepository.findIdsByCustomerId(customer.getId(), pageable)
			: noteRepository.findIdsByCustomerIdAndNamespaceInOrCustomerIdAndNamespaceIsNull(customer.getId(), namespaces, customer.getId(), pageable);
		// REPEATABLE READ reads both queries from one snapshot, so a note deleted in between is still found
		final var notes = ids.hasContent()
			? noteRepository.findWithParticipantsByIdIn(ids.map(NoteId::getId).toList()).stream().collect(toMap(NoteEntity::getId, identity()))
			: Map.<String, NoteEntity>of();
		return ids.map(id -> toNote(notes.get(id.getId())));
	}

	/**
	 * @param  municipalityId   the municipality
	 * @param  partyId          the customer's partyId, in any case
	 * @param  noteId           the note's id, in any case
	 * @return                  the note
	 * @throws ThrowableProblem 404 when the municipality has no customer with the partyId, or the customer has no note
	 *                          with the id
	 */
	@Transactional(readOnly = true)
	public Note getNote(final String municipalityId, final String partyId, final String noteId) {
		return toNote(findNote(findCustomer(municipalityId, partyId), noteId));
	}

	/**
	 * @param  municipalityId   the municipality
	 * @param  partyId          the customer's partyId, in any case
	 * @param  noteId           the note's id, in any case
	 * @param  pageable         the page and its order
	 * @return                  a page of the note's history
	 * @throws ThrowableProblem 404 when the municipality has no customer with the partyId, or the customer has no note
	 *                          with the id
	 */
	@Transactional(readOnly = true)
	public Page<HistoryEntry> getHistory(final String municipalityId, final String partyId, final String noteId, final Pageable pageable) {
		final var note = findNote(findCustomer(municipalityId, partyId), noteId);
		return noteHistoryRepository.findByNoteId(note.getId(), pageable)
			.map(HistoryMapper::toHistoryEntry);
	}

	/**
	 * Creates a note, and the customer when it is missing. Is not to be called in a transaction, since Citizen and
	 * LegalEntity may be called first.
	 *
	 * @param  municipalityId   the municipality
	 * @param  partyId          the customer's partyId, in any case
	 * @param  note             the note, validated. Its read-only fields are ignored.
	 * @param  caller           the caller from {@code X-Sent-By}
	 * @return                  the note as it was saved, with its version
	 * @throws ThrowableProblem 404 when the customer is missing and neither Citizen nor LegalEntity knows the partyId,
	 *                          503 when either does not answer while the party type is decided, and 502 when it refuses
	 *                          the call
	 */
	public Note createNote(final String municipalityId, final String partyId, final Note note, final Identifier caller) {
		final var prepared = restCustomerWriter.prepare(municipalityId, partyId.toLowerCase(Locale.ROOT));
		final var context = LogContext.rest(RequestId.get(), caller.getValue());
		return write(() -> {
			final var customer = restCustomerWriter.lockOrCreate(prepared, context);
			final var entity = noteRepository.save(NoteEntity.create()
				.withCustomer(customer)
				.withNamespace(note.getNamespace())
				.withSubject(note.getSubject())
				.withBody(note.getBody())
				.withParticipants(toParticipantEmbeddables(note.getParticipants()))
				.withCreatedBy(caller.getValue()));
			writeHistory(entity, CREATED, caller);
			technicalLogService.log(context.withObjectId(entity.getId()), customer, NOTE_CREATED);
			entityManager.flush();
			return toNote(entity);
		});
	}

	/**
	 * Changes a note with a JSON Merge Patch. Only {@code subject}, {@code body} and {@code participants} can be changed,
	 * and the other members of the patch are ignored. The patched note is validated as a new note. A patch that changes
	 * nothing gives the note as it is, with the same version.
	 *
	 * @param  municipalityId   the municipality
	 * @param  partyId          the customer's partyId, in any case
	 * @param  noteId           the note's id, in any case
	 * @param  patch            the patch, a JSON object
	 * @param  ifMatch          the ETags in {@code If-Match}
	 * @param  caller           the caller from {@code X-Sent-By}
	 * @return                  the note after the change, with its version
	 * @throws ThrowableProblem 404 when the customer or the note is missing, 412 when no ETag is the note's version, and
	 *                          400 when the patched note is not valid
	 */
	public Note updateNote(final String municipalityId, final String partyId, final String noteId, final JsonNode patch, final IfMatch ifMatch,
		final Identifier caller) {
		final var context = LogContext.rest(RequestId.get(), caller.getValue());
		return write(() -> {
			final var customer = restCustomerWriter.lock(municipalityId, partyId.toLowerCase(Locale.ROOT));
			final var note = findNote(customer, noteId);
			requireVersion(note, ifMatch);
			final var patched = patch(note, patch);
			final var participants = toParticipantEmbeddables(patched.getParticipants());
			if (Objects.equals(note.getSubject(), patched.getSubject()) && Objects.equals(note.getBody(), patched.getBody())
				&& note.getParticipants().equals(participants)) {
				return toNote(note);
			}
			note.setSubject(patched.getSubject());
			note.setBody(patched.getBody());
			note.getParticipants().clear();
			note.getParticipants().addAll(participants);
			note.setModifiedBy(caller.getValue());
			writeHistory(note, UPDATED, caller);
			technicalLogService.log(context.withObjectId(note.getId()), customer, NOTE_UPDATED);
			entityManager.flush();
			return toNote(note);
		});
	}

	/**
	 * Deletes a note with its participants, attachments and history. A customer that the note was the last thing to keep
	 * is deleted too, with the person's contact rows at other customers (§3.6).
	 *
	 * @param  municipalityId   the municipality
	 * @param  partyId          the customer's partyId, in any case
	 * @param  noteId           the note's id, in any case
	 * @param  ifMatch          the ETags in {@code If-Match}
	 * @param  caller           the caller from {@code X-Sent-By}
	 * @throws ThrowableProblem 404 when the customer or the note is missing, and 412 when no ETag is the note's version
	 */
	public void deleteNote(final String municipalityId, final String partyId, final String noteId, final IfMatch ifMatch, final Identifier caller) {
		final var context = LogContext.rest(RequestId.get(), caller.getValue());
		write(() -> {
			final var customer = restCustomerWriter.lock(municipalityId, partyId.toLowerCase(Locale.ROOT));
			final var note = findNote(customer, noteId);
			requireVersion(note, ifMatch);
			noteRepository.delete(note);
			entityManager.flush();
			technicalLogService.log(context.withObjectId(note.getId()), customer, NOTE_DELETED);
			customerDeletion.deleteIfUnused(context, customer);
			return null;
		});
	}

	/**
	 * Runs a write with {@link DeadlockRetry}. The customer is locked before the note is read, so a concurrent change
	 * waits and then sees the new version. An optimistic lock failure, which the lock should prevent, still gives 412.
	 */
	private <T> T write(final Supplier<T> work) {
		try {
			return deadlockRetry.execute(work);
		} catch (final OptimisticLockingFailureException | OptimisticLockException _) {
			// A flush in the work throws JPA's exception, which DeadlockRetry rethrows; one at commit throws Spring's
			throw Problem.valueOf(PRECONDITION_FAILED, NOTE_CHANGED);
		}
	}

	private static void requireVersion(final NoteEntity note, final IfMatch ifMatch) {
		if (!ifMatch.matches(note.getVersion())) {
			throw Problem.valueOf(PRECONDITION_FAILED, NOTE_CHANGED);
		}
	}

	/**
	 * Applies the patch's {@code subject}, {@code body} and {@code participants} to the note, and validates the result
	 * as a new note.
	 *
	 * @throws ThrowableProblem             400 when a member has the wrong type
	 * @throws ConstraintViolationException when the patched note is not valid, which gives 400
	 */
	private Note patch(final NoteEntity note, final JsonNode patch) {
		final ObjectNode changes = jsonMapper.createObjectNode();
		PATCHABLE_FIELDS.stream().filter(patch::has).forEach(field -> changes.set(field, patch.get(field)));
		final Note patched;
		try {
			final ObjectNode stored = jsonMapper.valueToTree(toNote(note));
			stored.retain(PATCHABLE_FIELDS);
			patched = jsonMapper.treeToValue(MergePatchUtil.apply(stored, changes), Note.class);
		} catch (final JacksonException _) {
			throw Problem.valueOf(BAD_REQUEST, "The patch has a member with the wrong type");
		}
		final var violations = validator.validate(patched);
		if (!violations.isEmpty()) {
			throw new ConstraintViolationException(violations);
		}
		return patched;
	}

	private void writeHistory(final NoteEntity note, final String type, final Identifier caller) {
		noteHistoryRepository.save(NoteHistoryEntity.create()
			.withNote(note)
			.withType(type)
			.withPerformedByType(caller.getType().name())
			.withPerformedBy(caller.getValue())
			.withOccurred(OffsetDateTime.now(systemDefault()).truncatedTo(MILLIS)));
	}

	private CustomerEntity findCustomer(final String municipalityId, final String partyId) {
		return customerRepository.findByMunicipalityIdAndPartyId(municipalityId, partyId.toLowerCase(Locale.ROOT))
			.orElseThrow(() -> Problem.notFound(CUSTOMER_NOT_FOUND));
	}

	private NoteEntity findNote(final CustomerEntity customer, final String noteId) {
		return noteRepository.findByIdAndCustomerId(noteId.toLowerCase(Locale.ROOT), customer.getId())
			.orElseThrow(() -> Problem.notFound(NOTE_NOT_FOUND));
	}
}
