package se.sundsvall.partyoverview.api;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.springframework.http.MediaType.APPLICATION_YAML_VALUE;

/**
 * Serves the message contract, the AsyncAPI document in src/main/resources/api/party-overview-messages.yaml, next to
 * the OpenAPI document. Hidden from the OpenAPI document, so the REST contract does not describe it.
 * <p>
 * The file is written to the response as it is, the way dept44 serves the OpenAPI document.
 * <p>
 * Like the OpenAPI document, it is left out when openapi.enabled is false.
 */
@RestController
@Hidden
@ConditionalOnProperty(name = "openapi.enabled", havingValue = "true", matchIfMissing = true)
class AsyncApiResource {

	private final Resource document;

	AsyncApiResource(@Value("classpath:api/party-overview-messages.yaml") final Resource document) {
		this.document = document;
	}

	// GET /api-docs/asyncapi.yaml
	@GetMapping(path = "${springdoc.api-docs.path}/asyncapi.yaml", produces = APPLICATION_YAML_VALUE)
	void asyncApi(final HttpServletResponse response) throws IOException {
		// Returned as a String, the YAML message converter would write the document as one quoted YAML string
		response.setContentType(APPLICATION_YAML_VALUE);
		response.setCharacterEncoding(UTF_8);
		response.getOutputStream().write(document.getContentAsByteArray());
	}
}
