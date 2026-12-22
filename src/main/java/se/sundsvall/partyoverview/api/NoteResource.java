package se.sundsvall.partyoverview.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import se.sundsvall.dept44.common.validators.annotation.ValidMunicipalityId;
import se.sundsvall.dept44.common.validators.annotation.ValidNamespace;
import se.sundsvall.dept44.common.validators.annotation.ValidUuid;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.api.model.HistoryEntry;
import se.sundsvall.partyoverview.api.model.Note;
import se.sundsvall.partyoverview.api.model.NotePatch;
import se.sundsvall.partyoverview.api.util.ETagUtil;
import se.sundsvall.partyoverview.api.util.NamespaceFilterUtil;
import se.sundsvall.partyoverview.api.util.PagingUtil;
import se.sundsvall.partyoverview.api.util.SentByUtil;
import se.sundsvall.partyoverview.service.note.NoteService;
import tools.jackson.databind.JsonNode;

import static org.springframework.data.domain.Sort.Direction.DESC;
import static org.springframework.http.HttpHeaders.ETAG;
import static org.springframework.http.HttpHeaders.IF_MATCH;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;
import static org.springframework.http.ResponseEntity.created;
import static org.springframework.http.ResponseEntity.noContent;
import static org.springframework.http.ResponseEntity.ok;
import static org.springframework.web.util.UriComponentsBuilder.fromPath;

@RestController
@Validated
@RequestMapping("/{municipalityId}/customers/{partyId}/notes")
@Tag(name = "Notes", description = "Notes on customers, with their history")
@ApiResponse(responseCode = "400", description = "Bad request", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(oneOf = {
	Problem.class, ConstraintViolationProblem.class
})))
@ApiResponse(responseCode = "500", description = "Internal server error", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
class NoteResource {

	private static final String MERGE_PATCH_JSON_VALUE = "application/merge-patch+json";

	private static final Set<String> NOTE_SORT = Set.of("created", "modified");
	private static final Set<String> HISTORY_SORT = Set.of("occurred");
	private static final String X_SENT_BY_EXAMPLE = "joe01doe; type=adAccount";
	private static final String PARTY_ID_EXAMPLE = "81471222-5798-11e9-ae24-57fa13b361e1";
	private static final String NOTE_ID_EXAMPLE = "3c1d6a0e-5b8f-4f0a-9d2e-6f7a8b9c0d1e";
	private static final String IF_MATCH_DESCRIPTION = "The note's ETag from the latest read. Several ETags can be given, and a weak ETag is compared as a strong one";
	private static final String CUSTOMER_NOT_FOUND = "The municipality has no customer with the partyId";
	private static final String NOTE_NOT_FOUND = "The municipality has no customer with the partyId, or the customer has no note with the noteId";

	private final NoteService noteService;

	NoteResource(final NoteService noteService) {
		this.noteService = noteService;
	}

	@GetMapping(produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Get a customer's notes",
		description = """
			Returns the customer's notes. Without a namespace filter the notes in all namespaces are returned, and with it the notes \
			without a namespace too. Sorted by created,desc by default, and only created and modified can be sorted by. At most 100 per page.""",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful operation", useReturnTypeSchema = true),
			@ApiResponse(responseCode = "404",
				description = CUSTOMER_NOT_FOUND,
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<Page<Note>> getNotes(
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "partyId", description = "The customer's partyId", example = PARTY_ID_EXAMPLE) @ValidUuid @PathVariable final String partyId,
		@Parameter(name = "namespace", description = "Only the notes in these namespaces, and those without a namespace. At most 10 values.", example = "CONTACTCENTER") @RequestParam(
			name = "namespace",
			required = false) @Size(max = 10) final List<@ValidNamespace String> namespaces,
		@ParameterObject @PageableDefault(size = 20, sort = "created", direction = DESC) final Pageable pageable) {

		return ok(noteService.getNotes(municipalityId, partyId, NamespaceFilterUtil.of(namespaces), PagingUtil.sortedBy(pageable, NOTE_SORT)));
	}

	@PostMapping(consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Create a note",
		description = """
			Creates a note on the customer, and the customer when party-overview does not know it yet. The party type, name, address and \
			protection of a new customer are taken from Citizen, or from LegalEntity when Citizen does not know the partyId. \
			Without a namespace the note is global. createdBy is the value in X-Sent-By.""",
		responses = {
			@ApiResponse(responseCode = "201",
				description = "Created",
				useReturnTypeSchema = true,
				headers = @Header(name = ETAG, description = "The note's version as a strong ETag", schema = @Schema(type = "string"))),
			@ApiResponse(responseCode = "404",
				description = "Neither party-overview, Citizen nor LegalEntity knows the partyId",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
			@ApiResponse(responseCode = "502",
				description = "Citizen or LegalEntity refused the call that decides the party type, such as for a missing permission",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
			@ApiResponse(responseCode = "503",
				description = "Citizen or LegalEntity did not answer, so the party type could not be decided",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<Note> createNote(
		@Parameter(name = Identifier.HEADER_NAME, description = "The caller, saved as createdBy", example = X_SENT_BY_EXAMPLE) @RequestHeader(Identifier.HEADER_NAME) final String xSentBy,
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "partyId", description = "The customer's partyId", example = PARTY_ID_EXAMPLE) @ValidUuid @PathVariable final String partyId,
		@RequestBody @NotNull @Valid final Note note) {

		final var caller = SentByUtil.getCaller();
		final var created = noteService.createNote(municipalityId, partyId, note, caller);
		final var location = fromPath("/{municipalityId}/customers/{partyId}/notes/{noteId}")
			.buildAndExpand(municipalityId, partyId, created.getId())
			.toUri();
		return created(location).header(ETAG, ETagUtil.of(created.getVersion())).body(created);
	}

	@GetMapping(path = "/{noteId}", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Get a note",
		description = "Returns the note, with its version as ETag. A note of another customer gives 404.",
		responses = {
			@ApiResponse(responseCode = "200",
				description = "Successful operation",
				useReturnTypeSchema = true,
				headers = @Header(name = ETAG, description = "The note's version as a strong ETag", schema = @Schema(type = "string"))),
			@ApiResponse(responseCode = "404",
				description = NOTE_NOT_FOUND,
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<Note> getNote(
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "partyId", description = "The customer's partyId", example = PARTY_ID_EXAMPLE) @ValidUuid @PathVariable final String partyId,
		@Parameter(name = "noteId", description = "The note's id", example = NOTE_ID_EXAMPLE) @ValidUuid @PathVariable final String noteId) {

		final var note = noteService.getNote(municipalityId, partyId, noteId);
		return ok().header(ETAG, ETagUtil.of(note.getVersion())).body(note);
	}

	@PatchMapping(path = "/{noteId}", consumes = MERGE_PATCH_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Change a note",
		description = """
			Changes subject or body with a JSON Merge Patch (RFC 7396). A missing member is left as it is, and null clears it. \
			body cannot be cleared. Other members, such as namespace, are ignored. \
			The patched note is validated as a new note. modifiedBy is the value in X-Sent-By. \
			If-Match must have the note's ETag, and the response has the new one.""",
		responses = {
			@ApiResponse(responseCode = "200",
				description = "Successful operation",
				useReturnTypeSchema = true,
				headers = @Header(name = ETAG, description = "The note's new version as a strong ETag", schema = @Schema(type = "string"))),
			@ApiResponse(responseCode = "404",
				description = NOTE_NOT_FOUND,
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
			@ApiResponse(responseCode = "412",
				description = "The note has been changed since it was read, or If-Match has no ETag",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
			@ApiResponse(responseCode = "415",
				description = "The body is not application/merge-patch+json",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
			@ApiResponse(responseCode = "428",
				description = "If-Match is missing, or is *",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<Note> updateNote(
		@Parameter(name = Identifier.HEADER_NAME, description = "The caller, saved as modifiedBy", example = X_SENT_BY_EXAMPLE) @RequestHeader(Identifier.HEADER_NAME) final String xSentBy,
		@Parameter(name = IF_MATCH, description = IF_MATCH_DESCRIPTION, example = "\"3\"") @RequestHeader(name = IF_MATCH, required = false) final String ifMatch,
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "partyId", description = "The customer's partyId", example = PARTY_ID_EXAMPLE) @ValidUuid @PathVariable final String partyId,
		@Parameter(name = "noteId", description = "The note's id", example = NOTE_ID_EXAMPLE) @ValidUuid @PathVariable final String noteId,
		@io.swagger.v3.oas.annotations.parameters.RequestBody(description = "The members to change", content = @Content(mediaType = MERGE_PATCH_JSON_VALUE, schema = @Schema(implementation = NotePatch.class))) @RequestBody final JsonNode patch) {

		final var caller = SentByUtil.getCaller();
		final var etags = ETagUtil.ifMatch(ifMatch);
		if (!patch.isObject()) {
			throw Problem.badRequest("The body must be a JSON object");
		}
		final var note = noteService.updateNote(municipalityId, partyId, noteId, patch, etags, caller);
		return ok().header(ETAG, ETagUtil.of(note.getVersion())).body(note);
	}

	@DeleteMapping(path = "/{noteId}")
	@Operation(summary = "Delete a note",
		description = """
			Deletes the note with its attachments and history. A customer that has nothing else left is deleted too \
			(no engagements, notes, contact persons from REST or CUSTOMER data). If-Match must have the note's ETag.""",
		responses = {
			@ApiResponse(responseCode = "204", description = "Successful operation", useReturnTypeSchema = true),
			@ApiResponse(responseCode = "404",
				description = NOTE_NOT_FOUND,
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
			@ApiResponse(responseCode = "412",
				description = "The note has been changed since it was read, or If-Match has no ETag",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
			@ApiResponse(responseCode = "428",
				description = "If-Match is missing, or is *",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<Void> deleteNote(
		@Parameter(name = Identifier.HEADER_NAME, description = "The caller, saved in the technical log", example = X_SENT_BY_EXAMPLE) @RequestHeader(Identifier.HEADER_NAME) final String xSentBy,
		@Parameter(name = IF_MATCH, description = IF_MATCH_DESCRIPTION, example = "\"3\"") @RequestHeader(name = IF_MATCH, required = false) final String ifMatch,
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "partyId", description = "The customer's partyId", example = PARTY_ID_EXAMPLE) @ValidUuid @PathVariable final String partyId,
		@Parameter(name = "noteId", description = "The note's id", example = NOTE_ID_EXAMPLE) @ValidUuid @PathVariable final String noteId) {

		final var caller = SentByUtil.getCaller();
		noteService.deleteNote(municipalityId, partyId, noteId, ETagUtil.ifMatch(ifMatch), caller);
		return noContent().build();
	}

	@GetMapping(path = "/{noteId}/history", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Get a note's history",
		description = "Returns the note's history, sorted by occurred,desc by default. Only occurred can be sorted by.",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful operation", useReturnTypeSchema = true),
			@ApiResponse(responseCode = "404",
				description = NOTE_NOT_FOUND,
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<Page<HistoryEntry>> getHistory(
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "partyId", description = "The customer's partyId", example = PARTY_ID_EXAMPLE) @ValidUuid @PathVariable final String partyId,
		@Parameter(name = "noteId", description = "The note's id", example = NOTE_ID_EXAMPLE) @ValidUuid @PathVariable final String noteId,
		@ParameterObject @PageableDefault(size = 20, sort = "occurred", direction = DESC) final Pageable pageable) {

		return ok(noteService.getHistory(municipalityId, partyId, noteId, PagingUtil.sortedBy(pageable, HISTORY_SORT)));
	}
}
