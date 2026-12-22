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
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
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
import se.sundsvall.partyoverview.api.model.Customer;
import se.sundsvall.partyoverview.api.model.CustomerLookup;
import se.sundsvall.partyoverview.api.util.NamespaceFilterUtil;
import se.sundsvall.partyoverview.api.util.SentByUtil;
import se.sundsvall.partyoverview.service.customer.CustomerLookupService;
import se.sundsvall.partyoverview.service.customer.CustomerService;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;
import static org.springframework.http.ResponseEntity.noContent;
import static org.springframework.http.ResponseEntity.ok;

@RestController
@Validated
@RequestMapping("/{municipalityId}/customers")
@Tag(name = "Customers", description = "The municipality's customers, with their own details and nothing from their engagements")
@ApiResponse(responseCode = "400", description = "Bad request", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(oneOf = {
	Problem.class, ConstraintViolationProblem.class
})))
@ApiResponse(responseCode = "500", description = "Internal server error", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
class CustomerResource {

	private static final String NAMESPACE_FILTER = """
		Only the contact details and contact persons in these namespaces, and the global ones, are returned. \
		Without the filter all of the customer's own are returned. At most 10 values.""";

	private final CustomerService customerService;
	private final CustomerLookupService customerLookupService;

	CustomerResource(final CustomerService customerService, final CustomerLookupService customerLookupService) {
		this.customerService = customerService;
		this.customerLookupService = customerLookupService;
	}

	@GetMapping(path = "/{partyId}", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Get a customer",
		description = """
			Returns the customer with all its addresses, and with its own contact details and contact persons by the namespace filter. \
			Nothing from the customer's engagements is returned. A protected customer is returned with all its details and its protection level.""",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful operation", useReturnTypeSchema = true),
			@ApiResponse(responseCode = "404",
				description = "The municipality has no customer with the partyId",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<Customer> getCustomer(
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "partyId", description = "The customer's partyId", example = "81471222-5798-11e9-ae24-57fa13b361e1") @ValidUuid @PathVariable final String partyId,
		@Parameter(name = "namespace", description = NAMESPACE_FILTER, example = "CONTACTCENTER") @RequestParam(name = "namespace", required = false) @Size(max = 10) final List<@ValidNamespace String> namespaces) {

		return ok(customerService.getCustomer(municipalityId, partyId, NamespaceFilterUtil.of(namespaces)));
	}

	@PostMapping(path = "/lookup", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Look a customer up on a number",
		description = """
			Maps a personal identity number or an organization number to a partyId with Citizen or LegalEntity, and returns the customer as GET does. \
			The number is in the body to keep it out of the URL, and it is never stored or logged. \
			A sole trader is looked up with ENTERPRISE and the owner's personal identity number.""",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful operation", useReturnTypeSchema = true),
			@ApiResponse(responseCode = "404",
				description = "The number has no partyId, or the municipality has no customer with it",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
			@ApiResponse(responseCode = "502",
				description = "Citizen or LegalEntity refused the call, such as for a missing permission",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE,
					schema = @Schema(
						implementation = Problem.class))),
			@ApiResponse(responseCode = "503",
				description = "Citizen or LegalEntity did not answer",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE,
					schema = @Schema(
						implementation = Problem.class)))
		})
	ResponseEntity<Customer> lookupCustomer(
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "namespace", description = NAMESPACE_FILTER, example = "CONTACTCENTER") @RequestParam(name = "namespace", required = false) @Size(max = 10) final List<@ValidNamespace String> namespaces,
		@RequestBody @NotNull @Valid final CustomerLookup lookup) {

		return ok(customerLookupService.lookup(municipalityId, lookup, NamespaceFilterUtil.of(namespaces)));
	}

	@DeleteMapping(path = "/{partyId}")
	@Operation(summary = "Delete a customer",
		description = """
			Deletes the customer with everything it owns, and the person's contact rows at other customers in the municipality, \
			from every source and also when the person is only a contact person. The sole traders that the person owns are not deleted. \
			The technical log is kept, and is deleted separately. The caller in X-Sent-By is saved in the technical log.""",
		responses = {
			@ApiResponse(responseCode = "204", description = "Successful operation", useReturnTypeSchema = true),
			@ApiResponse(responseCode = "404",
				description = "The party is neither a customer nor a contact person at a customer in the municipality",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<Void> deleteCustomer(
		@Parameter(name = Identifier.HEADER_NAME, description = "The caller, saved in the technical log", example = "joe01doe; type=adAccount") @RequestHeader(Identifier.HEADER_NAME) final String xSentBy,
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "partyId", description = "The customer's partyId", example = "81471222-5798-11e9-ae24-57fa13b361e1") @ValidUuid @PathVariable final String partyId) {

		final var caller = SentByUtil.getCaller();
		customerService.deleteCustomer(municipalityId, partyId, caller);
		return noContent().build();
	}
}
