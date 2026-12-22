package se.sundsvall.partyoverview.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.OffsetDateTime;
import java.util.Set;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import se.sundsvall.dept44.common.validators.annotation.ValidMunicipalityId;
import se.sundsvall.dept44.common.validators.annotation.ValidUuid;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.api.model.TechnicalLogEntry;
import se.sundsvall.partyoverview.api.util.PagingUtil;
import se.sundsvall.partyoverview.api.util.SentByUtil;
import se.sundsvall.partyoverview.service.technicallog.TechnicalLogService;

import static org.springframework.data.domain.Sort.Direction.DESC;
import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;
import static org.springframework.http.ResponseEntity.noContent;
import static org.springframework.http.ResponseEntity.ok;

@RestController
@Validated
@RequestMapping("/{municipalityId}")
@Tag(name = "Technical log", description = "What has happened to each customer, read per party and deleted per party or for the municipality by age")
@ApiResponse(responseCode = "400", description = "Bad request", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(oneOf = {
	Problem.class, ConstraintViolationProblem.class
})))
@ApiResponse(responseCode = "500", description = "Internal server error", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
class TechnicalLogResource {

	private static final Set<String> TECHNICAL_LOG_SORT = Set.of("created");
	private static final String X_SENT_BY_EXAMPLE = "joe01doe; type=adAccount";
	private static final String X_SENT_BY_DESCRIPTION = "The caller, written with the deletion to the application log";
	private static final String PARTY_ID_EXAMPLE = "81471222-5798-11e9-ae24-57fa13b361e1";
	private static final String CREATED_BEFORE_PARAMETER = "createdBefore";
	private static final String CREATED_BEFORE_FORMAT = """
		A point in time with a zone in ISO 8601, such as 2021-01-01T00:00:00Z. A + in the offset is written as %2B in the URL. \
		Must not be in the future.""";

	private final TechnicalLogService technicalLogService;

	TechnicalLogResource(final TechnicalLogService technicalLogService) {
		this.technicalLogService = technicalLogService;
	}

	@GetMapping(path = "/customers/{partyId}/technical-log", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Get a party's technical log",
		description = """
			Returns what has happened to the customer with the partyId, also after the customer was deleted. \
			Sorted by created,desc by default, and only created can be sorted by. At most 100 per page.""",
		responses = @ApiResponse(responseCode = "200", description = "Successful operation", useReturnTypeSchema = true))
	ResponseEntity<Page<TechnicalLogEntry>> getPartyTechnicalLog(
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "partyId", description = "The party's partyId", example = PARTY_ID_EXAMPLE) @ValidUuid @PathVariable final String partyId,
		@ParameterObject @PageableDefault(size = 20, sort = "created", direction = DESC) final Pageable pageable) {

		return ok(technicalLogService.getPartyLog(municipalityId, partyId, PagingUtil.sortedBy(pageable, TECHNICAL_LOG_SORT)));
	}

	@DeleteMapping(path = "/customers/{partyId}/technical-log")
	@Operation(summary = "Delete a party's technical log",
		description = """
			Deletes the party's rows in the technical log, or with createdBefore only the rows created before it, also after the \
			customer was deleted. The deletion is written to the application log with the caller, but without the partyId.""",
		responses = @ApiResponse(responseCode = "204", description = "Successful operation", useReturnTypeSchema = true))
	ResponseEntity<Void> deletePartyTechnicalLog(
		@Parameter(name = Identifier.HEADER_NAME, description = X_SENT_BY_DESCRIPTION, example = X_SENT_BY_EXAMPLE) @RequestHeader(Identifier.HEADER_NAME) final String xSentBy,
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "partyId", description = "The party's partyId", example = PARTY_ID_EXAMPLE) @ValidUuid @PathVariable final String partyId,
		@Parameter(name = CREATED_BEFORE_PARAMETER,
			description = "Only the rows created before this are deleted, and without it all of the party's rows. " + CREATED_BEFORE_FORMAT,
			example = "2021-01-01T00:00:00Z") @RequestParam(name = CREATED_BEFORE_PARAMETER, required = false) @DateTimeFormat(iso = DATE_TIME) final OffsetDateTime createdBefore,
		@Parameter(hidden = true) final HttpServletRequest request) {

		// A blank value is converted to null, and is not to delete all of the party's rows as a missing value does
		if (createdBefore == null && request.getParameter(CREATED_BEFORE_PARAMETER) != null) {
			throw Problem.badRequest("createdBefore must be a point in time with a zone in ISO 8601, or be left out");
		}
		final var caller = SentByUtil.getCaller();
		technicalLogService.deletePartyLog(municipalityId, partyId, createdBefore, caller);
		return noContent().build();
	}

	@DeleteMapping(path = "/technical-log")
	@Operation(summary = "Delete the municipality's technical log by age",
		description = """
			Deletes the municipality's rows in the technical log that were created before createdBefore. \
			The deletion is written to the application log with the caller.""",
		responses = @ApiResponse(responseCode = "204", description = "Successful operation", useReturnTypeSchema = true))
	ResponseEntity<Void> deleteMunicipalityTechnicalLog(
		@Parameter(name = Identifier.HEADER_NAME, description = X_SENT_BY_DESCRIPTION, example = X_SENT_BY_EXAMPLE) @RequestHeader(Identifier.HEADER_NAME) final String xSentBy,
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = CREATED_BEFORE_PARAMETER, description = "The rows created before this are deleted. " + CREATED_BEFORE_FORMAT, example = "2021-01-01T00:00:00Z") @RequestParam(
			name = CREATED_BEFORE_PARAMETER) @DateTimeFormat(iso = DATE_TIME) final OffsetDateTime createdBefore) {

		final var caller = SentByUtil.getCaller();
		technicalLogService.deleteMunicipalityLog(municipalityId, createdBefore, caller);
		return noContent().build();
	}
}
