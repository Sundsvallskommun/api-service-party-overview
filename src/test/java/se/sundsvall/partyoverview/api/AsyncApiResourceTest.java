package se.sundsvall.partyoverview.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.dept44.util.ResourceUtils;

import static org.assertj.core.api.Assertions.assertThat;

@ResourceTest
class AsyncApiResourceTest {

	@Autowired
	private WebTestClient webTestClient;

	@Test
	void asyncApi() {
		final var response = webTestClient.get()
			.uri("/api-docs/asyncapi.yaml")
			.exchange()
			.expectStatus().isOk()
			.expectHeader().contentType("application/yaml;charset=UTF-8")
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		// The å in the document makes the test fail if the body loses its encoding on the way out
		assertThat(response)
			.isEqualTo(ResourceUtils.asString(new ClassPathResource("api/party-overview-messages.yaml")))
			.contains("Fråga om bygglov");
	}
}
