package se.sundsvall.partyoverview.apptest;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.core.io.Resource;
import org.springframework.test.context.ActiveProfiles;
import se.sundsvall.dept44.util.ResourceUtils;
import se.sundsvall.partyoverview.Application;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;

/**
 * Guards the AsyncAPI document that the service serves the way OpenApiSpecificationIT guards the OpenAPI document,
 * except that it compares the text instead of the parsed YAML. MessagesAsyncApiTest compares the same document with the
 * baseline in the test phase.
 * <p>
 * Comparing text works because the document comes out the same every time. MessagesAsyncApi builds channels,
 * operations and keys in a fixed order, swagger-core sorts the schema names and the required lists, properties follow
 * the record components, and there is no servers block with a random port. Text also shows changes that parsing hides,
 * such as quoting, and a failure is a line diff. The cost is that a cosmetic change, for example after a Jackson or
 * swagger-core upgrade, fails the test too. Then copy target/asyncapi.yaml, which MessagesAsyncApiTest writes, over the
 * baseline. Newlines are normalized, so a Windows checkout with CRLF passes.
 */
@ActiveProfiles("it")
@SpringBootTest(
	webEnvironment = WebEnvironment.RANDOM_PORT,
	classes = Application.class,
	properties = {
		"spring.main.banner-mode=off",
		"logging.level.se.sundsvall.dept44.payload=OFF",
		"wiremock.server.port=10101"
	})
@AutoConfigureTestRestTemplate
class AsyncApiSpecificationIT {

	private static final String PATH = "/api-docs/asyncapi.yaml";

	@Value("classpath:/api/asyncapi.yaml")
	private Resource asyncApiResource;

	@Autowired
	private TestRestTemplate restTemplate;

	@Test
	void compareAsyncApiSpecifications() {
		assertThat(fetchAsyncApiSpecification()).isEqualToNormalizingNewlines(ResourceUtils.asString(asyncApiResource));
	}

	/**
	 * Reads the body as bytes. The YAML message converter would try to parse application/yaml into the String.
	 */
	private String fetchAsyncApiSpecification() {
		return restTemplate.execute(PATH, GET, null, response -> new String(response.getBody().readAllBytes(), UTF_8));
	}
}
