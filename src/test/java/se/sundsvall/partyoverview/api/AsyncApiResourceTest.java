package se.sundsvall.partyoverview.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.partyoverview.Application;
import se.sundsvall.partyoverview.api.message.MessagesAsyncApi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

@ActiveProfiles("junit")
@SpringBootTest(classes = Application.class, webEnvironment = RANDOM_PORT)
@AutoConfigureWebTestClient
class AsyncApiResourceTest {

	// The å makes the test fail if the body loses its encoding on the way out
	private static final String DOCUMENT = "info:\n  title: Fråga om bygglov\n";

	@MockitoBean
	private MessagesAsyncApi asyncApiMock;

	@Autowired
	private WebTestClient webTestClient;

	@Test
	void asyncApi() {
		when(asyncApiMock.yaml()).thenReturn(DOCUMENT);

		final var response = webTestClient.get()
			.uri("/api-docs/asyncapi.yaml")
			.exchange()
			.expectStatus().isOk()
			.expectHeader().contentType("application/yaml;charset=UTF-8")
			.expectBody(String.class)
			.returnResult()
			.getResponseBody();

		assertThat(response).isEqualTo(DOCUMENT);
		verify(asyncApiMock).yaml();
		verifyNoMoreInteractions(asyncApiMock);
	}
}
