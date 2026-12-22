package se.sundsvall.partyoverview.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import se.sundsvall.dept44.common.validators.annotation.ValidMunicipalityId;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.api.model.PartyRole;
import se.sundsvall.partyoverview.api.model.SourcePartyRoles;
import se.sundsvall.partyoverview.api.util.SentByUtil;
import se.sundsvall.partyoverview.service.party.PartyRoleService;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;
import static org.springframework.http.ResponseEntity.noContent;
import static org.springframework.http.ResponseEntity.ok;
import static se.sundsvall.partyoverview.integration.rabbitmq.configuration.SourceProperties.SOURCE_NAME;

@RestController
@Validated
@RequestMapping("/{municipalityId}/party-roles")
@Tag(name = "Party roles", description = "The classification of the sources' role codes, which decides who becomes a customer and who becomes a contact person")
@ApiResponse(responseCode = "400", description = "Bad request", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(oneOf = {
	Problem.class, ConstraintViolationProblem.class
})))
@ApiResponse(responseCode = "500", description = "Internal server error", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
class PartyRoleResource {

	private static final String SOURCE_DESCRIPTION = "The source, as it is named in the service's configuration";
	private static final String INVALID_SOURCE = "not a valid source. Must be 1-64 characters, start with A-Z and can only contain A-Z, 0-9 and _";

	private final PartyRoleService partyRoleService;

	PartyRoleResource(final PartyRoleService partyRoleService) {
		this.partyRoleService = partyRoleService;
	}

	@GetMapping(produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Get party roles",
		description = """
			Returns all party roles in the municipality, grouped by source and not paged. \
			A role that has occurred in a message without being classified has the classification UNCLASSIFIED.""",
		responses = @ApiResponse(responseCode = "200", description = "Successful operation", useReturnTypeSchema = true))
	ResponseEntity<List<SourcePartyRoles>> getPartyRoles(
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId) {

		return ok(partyRoleService.getPartyRoles(municipalityId));
	}

	@GetMapping(path = "/{source}", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Get the party roles of a source",
		description = """
			Returns all roles of the source, also the ones with the classification UNCLASSIFIED, in the form that PUT takes. \
			Each UNCLASSIFIED must be replaced by a classification before the list is sent back with PUT. \
			A configured source without roles gives an empty list. A source that is not configured gives 404, \
			unless a removed source left roles, which are then returned.""",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful operation", useReturnTypeSchema = true),
			@ApiResponse(responseCode = "404", description = "Not found", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<List<PartyRole>> getSourcePartyRoles(
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "source", description = SOURCE_DESCRIPTION, example = "SUPPORT_MANAGEMENT") @Pattern(regexp = SOURCE_NAME, message = INVALID_SOURCE) @PathVariable final String source) {

		return ok(partyRoleService.getPartyRoles(municipalityId, source));
	}

	@PutMapping(path = "/{source}", consumes = APPLICATION_JSON_VALUE)
	@Operation(summary = "Replace the party roles of a source",
		description = """
			Replaces all roles of the source, also the ones with the classification UNCLASSIFIED. An empty list removes them all. \
			The list has at most 10 000 roles, and the same role cannot occur twice with the same namespace, regardless of case. \
			A source that is not configured gives 400, except with an empty list, which removes the roles that a removed source left. \
			A change applies from the next message about each object.""",
		responses = @ApiResponse(responseCode = "204", description = "Successful operation", useReturnTypeSchema = true))
	ResponseEntity<Void> replacePartyRoles(
		@Parameter(name = Identifier.HEADER_NAME, description = "The caller, saved on every role", example = "joe01doe; type=adAccount") @RequestHeader(Identifier.HEADER_NAME) final String xSentBy,
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "source", description = SOURCE_DESCRIPTION, example = "SUPPORT_MANAGEMENT") @Pattern(regexp = SOURCE_NAME, message = INVALID_SOURCE) @PathVariable final String source,
		@RequestBody @Size(max = 10_000) final List<@NotNull @Valid PartyRole> partyRoles) {

		partyRoleService.replacePartyRoles(municipalityId, source, partyRoles, SentByUtil.getCaller().getValue());
		return noContent().build();
	}
}
