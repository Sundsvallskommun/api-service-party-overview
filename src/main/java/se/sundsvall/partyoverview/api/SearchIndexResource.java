package se.sundsvall.partyoverview.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import se.sundsvall.dept44.common.validators.annotation.ValidUuid;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.dept44.support.Identifier;
import se.sundsvall.partyoverview.api.model.ReindexJob;
import se.sundsvall.partyoverview.api.util.SentByUtil;
import se.sundsvall.partyoverview.service.search.SearchReindexService;

import static org.springframework.http.HttpHeaders.LOCATION;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;
import static org.springframework.http.ResponseEntity.accepted;
import static org.springframework.http.ResponseEntity.ok;
import static org.springframework.web.util.UriComponentsBuilder.fromPath;

@RestController
@Validated
@RequestMapping("/search/reindex-jobs")
@Tag(name = "Search index", description = "The jobs that rebuild the customers' search index from the database")
@ApiResponse(responseCode = "400", description = "Bad request", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(oneOf = {
	Problem.class, ConstraintViolationProblem.class
})))
@ApiResponse(responseCode = "500", description = "Internal server error", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
class SearchIndexResource {

	private final SearchReindexService searchReindexService;

	SearchIndexResource(final SearchReindexService searchReindexService) {
		this.searchReindexService = searchReindexService;
	}

	@PostMapping(produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Start a reindexing",
		description = """
			Starts a job that drops the search index and builds it anew from the database, and answers before the job is done. \
			Until the job is done, the search finds only the customers indexed so far. The relay pauses while the job runs, and catches up afterwards. \
			Needed when the search is turned on for the first time, after a changed mapping and after a deletion directly in the database. \
			createdBy is the value in X-Sent-By.""",
		responses = {
			@ApiResponse(responseCode = "202",
				description = "Accepted",
				useReturnTypeSchema = true,
				headers = @Header(name = LOCATION, description = "The job", schema = @Schema(type = "string"))),
			@ApiResponse(responseCode = "409",
				description = "A reindexing is running, or the relay is writing to the index",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
			@ApiResponse(responseCode = "503",
				description = "The search is not turned on in this environment",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<ReindexJob> createReindexJob(
		@Parameter(name = Identifier.HEADER_NAME, description = "The caller, saved as createdBy", example = "joe01doe; type=adAccount") @RequestHeader(Identifier.HEADER_NAME) final String xSentBy) {

		final var job = searchReindexService.start(SentByUtil.getCaller().getValue());
		final var location = fromPath("/search/reindex-jobs/{jobId}").buildAndExpand(job.getId()).toUri();
		return accepted().location(location).body(job);
	}

	@GetMapping(produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Get the reindexing jobs",
		description = """
			Returns the saved jobs, the latest first and not paged: the ten latest ended jobs and any running one. \
			Readable also when the search is not turned on.""",
		responses = @ApiResponse(responseCode = "200", description = "Successful operation", useReturnTypeSchema = true))
	ResponseEntity<List<ReindexJob>> getReindexJobs() {
		return ok(searchReindexService.getJobs());
	}

	@GetMapping(path = "/{jobId}", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Get a reindexing job",
		description = "Returns the job. Readable also when the search is not turned on.",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful operation", useReturnTypeSchema = true),
			@ApiResponse(responseCode = "404", description = "Not found", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<ReindexJob> getReindexJob(
		@Parameter(name = "jobId", description = "The job's id", example = "7d4c2b1a-3e5f-4a6b-8c7d-9e0f1a2b3c4d") @ValidUuid @PathVariable final String jobId) {

		return ok(searchReindexService.getJob(jobId));
	}
}
