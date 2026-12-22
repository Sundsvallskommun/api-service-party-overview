package se.sundsvall.partyoverview.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import se.sundsvall.dept44.common.validators.annotation.OneOf;
import se.sundsvall.dept44.common.validators.annotation.ValidMunicipalityId;
import se.sundsvall.dept44.common.validators.annotation.ValidNamespace;
import se.sundsvall.dept44.common.validators.annotation.ValidUuid;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.partyoverview.api.model.Engagement;
import se.sundsvall.partyoverview.api.model.HistoryEntry;
import se.sundsvall.partyoverview.api.util.NamespaceFilterUtil;
import se.sundsvall.partyoverview.api.util.PagingUtil;
import se.sundsvall.partyoverview.integration.db.model.ObjectType;
import se.sundsvall.partyoverview.service.engagement.EngagementService;

import static org.springframework.data.domain.Sort.Direction.DESC;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;
import static org.springframework.http.ResponseEntity.ok;

@RestController
@Validated
@RequestMapping("/{municipalityId}/customers/{partyId}/engagements")
@Tag(name = "Engagements", description = "Customers' errands, assets and contracts in the sources, with the contact details in each object")
@ApiResponse(responseCode = "400", description = "Bad request", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(oneOf = {
	Problem.class, ConstraintViolationProblem.class
})))
@ApiResponse(responseCode = "404", description = "Not found", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
@ApiResponse(responseCode = "500", description = "Internal server error", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
class EngagementResource {

	private static final Set<String> ENGAGEMENT_SORT = Set.of("sourceModified", "sourceCreated");
	private static final Set<String> HISTORY_SORT = Set.of("occurred");

	private final EngagementService engagementService;

	EngagementResource(final EngagementService engagementService) {
		this.engagementService = engagementService;
	}

	/**
	 * Makes {@code ?objectType=} without a value mean no filter, as {@code ?namespace=} does.
	 */
	@InitBinder("objectType")
	void initObjectTypeBinder(final WebDataBinder binder) {
		binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
	}

	@GetMapping(produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Get a customer's engagements",
		description = """
			Returns the customer's engagements, each with the customer's contact details and the contact persons in its object. \
			Without a namespace filter the engagements in all namespaces are returned, and with it the engagements without a namespace too. \
			Sorted by sourceModified,desc by default, and only sourceModified and sourceCreated can be sorted by. At most 100 per page. \
			Each engagement has the customer's protectionLevel.""",
		responses = @ApiResponse(responseCode = "200", description = "Successful operation", useReturnTypeSchema = true))
	ResponseEntity<Page<Engagement>> getEngagements(
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "partyId", description = "The customer's partyId", example = "81471222-5798-11e9-ae24-57fa13b361e1") @ValidUuid @PathVariable final String partyId,
		@Parameter(name = "namespace", description = "Only the engagements in these namespaces, and those without a namespace. At most 10 values.", example = "CONTACTCENTER") @RequestParam(
			name = "namespace",
			required = false) @Size(max = 10) final List<@ValidNamespace String> namespaces,
		@Parameter(name = "objectType", description = "Only the engagements of this object type. Without a value, the engagements of all types", example = "ERRAND", schema = @Schema(allowableValues = {
			"ERRAND", "ASSET", "CONTRACT"
		})) @RequestParam(name = "objectType", required = false) @OneOf(value = {
			"ERRAND", "ASSET", "CONTRACT"
		}, nullable = true) final String objectType,
		@ParameterObject @PageableDefault(size = 20, sort = "sourceModified", direction = DESC) final Pageable pageable) {

		return ok(engagementService.getEngagements(municipalityId, partyId, NamespaceFilterUtil.of(namespaces), objectType == null ? null : ObjectType.valueOf(objectType),
			PagingUtil.sortedBy(pageable, ENGAGEMENT_SORT)));
	}

	@GetMapping(path = "/{engagementId}", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Get an engagement",
		description = """
			Returns the engagement with the customer's contact details and the contact persons in its object. An engagement of \
			another customer gives 404. The engagement has the customer's protectionLevel.""",
		responses = @ApiResponse(responseCode = "200", description = "Successful operation", useReturnTypeSchema = true))
	ResponseEntity<Engagement> getEngagement(
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "partyId", description = "The customer's partyId", example = "81471222-5798-11e9-ae24-57fa13b361e1") @ValidUuid @PathVariable final String partyId,
		@Parameter(name = "engagementId", description = "The engagement's id", example = "0d64beb2-3aa9-4a7c-8d5f-a5e1d1b3a6f1") @ValidUuid @PathVariable final String engagementId) {

		return ok(engagementService.getEngagement(municipalityId, partyId, engagementId));
	}

	@GetMapping(path = "/{engagementId}/history", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Get an engagement's history",
		description = "Returns the engagement's history, sorted by occurred,desc by default. Only occurred can be sorted by.",
		responses = @ApiResponse(responseCode = "200", description = "Successful operation", useReturnTypeSchema = true))
	ResponseEntity<Page<HistoryEntry>> getHistory(
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "partyId", description = "The customer's partyId", example = "81471222-5798-11e9-ae24-57fa13b361e1") @ValidUuid @PathVariable final String partyId,
		@Parameter(name = "engagementId", description = "The engagement's id", example = "0d64beb2-3aa9-4a7c-8d5f-a5e1d1b3a6f1") @ValidUuid @PathVariable final String engagementId,
		@ParameterObject @PageableDefault(size = 20, sort = "occurred", direction = DESC) final Pageable pageable) {

		return ok(engagementService.getHistory(municipalityId, partyId, engagementId, PagingUtil.sortedBy(pageable, HISTORY_SORT)));
	}
}
