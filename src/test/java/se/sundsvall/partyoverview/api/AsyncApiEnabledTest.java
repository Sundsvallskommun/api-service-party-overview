package se.sundsvall.partyoverview.api;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import se.sundsvall.partyoverview.api.message.MessagesAsyncApi;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The AsyncAPI document follows openapi.enabled, like the OpenAPI document.
 */
class AsyncApiEnabledTest {

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
		.withPropertyValues("openapi.title=api-partyoverview")
		.withUserConfiguration(MessagesAsyncApi.class, AsyncApiResource.class);

	@Test
	void documentIsServedByDefault() {
		contextRunner.run(context -> assertThat(context)
			.hasSingleBean(MessagesAsyncApi.class)
			.hasSingleBean(AsyncApiResource.class));
	}

	@Test
	void documentIsLeftOutWhenOpenApiIsDisabled() {
		contextRunner.withPropertyValues("openapi.enabled=false")
			.run(context -> assertThat(context)
				.doesNotHaveBean(MessagesAsyncApi.class)
				.doesNotHaveBean(AsyncApiResource.class));
	}
}
