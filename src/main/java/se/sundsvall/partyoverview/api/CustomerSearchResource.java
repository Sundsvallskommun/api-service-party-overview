package se.sundsvall.partyoverview.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import se.sundsvall.dept44.common.validators.annotation.ValidMunicipalityId;
import se.sundsvall.dept44.common.validators.annotation.ValidNamespace;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.partyoverview.api.model.CustomerSearch;
import se.sundsvall.partyoverview.api.model.CustomerSearchHit;
import se.sundsvall.partyoverview.api.util.NamespaceFilterUtil;
import se.sundsvall.partyoverview.api.util.PagingUtil;
import se.sundsvall.partyoverview.service.search.CustomerSearchService;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;
import static org.springframework.http.ResponseEntity.ok;

@RestController
@Validated
@RequestMapping("/{municipalityId}/customers/search")
@Tag(name = "Customer search", description = "Free-text search among the municipality's customers in the search index")
@ApiResponse(responseCode = "400", description = "Bad request", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(oneOf = {
	Problem.class, ConstraintViolationProblem.class
})))
@ApiResponse(responseCode = "500", description = "Internal server error", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
class CustomerSearchResource {

	private static final Set<String> SORT = Set.of("name");

	private final CustomerSearchService customerSearchService;

	CustomerSearchResource(final CustomerSearchService customerSearchService) {
		this.customerSearchService = customerSearchService;
	}

	@PostMapping(consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Search customers",
		description = """
			Searches the municipality's customers for the words in the query, in their names, addresses, contact details and \
			contact persons, engagements, notes, and a company's business and workplaces. Every word must be found in some field. \
			With a namespace filter, the contact details, engagements and notes in those namespaces and the global ones are \
			searched, and without it those in all namespaces. A protected customer is found like other customers, and each hit \
			has the customer's protection level from the database. The query is in the body to keep it out of the URL, and it \
			is never logged. Sorted by relevance and then by name by default, and only name can be sorted by. Hits that sort \
			equally come in a fixed order, so that the pages are stable. At most 100 per page, and at most 10000 hits can be \
			paged through.""",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful operation", useReturnTypeSchema = true),
			@ApiResponse(responseCode = "503",
				description = "The search is not turned on in this environment, or the search index cannot be used",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
			@ApiResponse(responseCode = "504",
				description = "The search index did not answer in time",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<Page<CustomerSearchHit>> searchCustomers(
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "namespace", description = """
			Only the contact details, engagements and notes in these namespaces, and the global ones, are searched, and only their \
			contact persons count in hasProtectedContacts. At most 10 values.""", example = "CONTACTCENTER") @RequestParam(name = "namespace", required = false) @Size(
			max = 10) final List<@ValidNamespace String> namespaces,
		@ParameterObject @PageableDefault(size = 20) final Pageable pageable,
		@RequestBody @NotNull @Valid final CustomerSearch search) {

		return ok(customerSearchService.search(municipalityId, search, NamespaceFilterUtil.of(namespaces), PagingUtil.sortedBy(pageable, SORT)));
	}
}
