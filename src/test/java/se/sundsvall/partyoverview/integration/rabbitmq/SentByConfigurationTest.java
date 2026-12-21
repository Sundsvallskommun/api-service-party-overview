package se.sundsvall.partyoverview.integration.rabbitmq;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.listener.DirectMessageListenerContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class SentByConfigurationTest {

	@Test
	void removesSentByAndKeepsTheOtherHeaders() {
		final var container = mock(DirectMessageListenerContainer.class);
		final var captor = ArgumentCaptor.forClass(MessagePostProcessor.class);

		new SentByConfiguration().sentByRemover().configure(container);

		verify(container).addAfterReceivePostProcessors(captor.capture());
		final Message message = MessageBuilder.withBody(new byte[0])
			.setHeader("X-Sent-By", "8e2c9f0b-5a3d-4c11-9d0e-2f1b7a6c4d21; type=partyId")
			.setHeader("x-request-id", "the-request-id")
			.setHeader("cloudEvents:source", "CASE_DATA")
			.build();
		final var processed = captor.getValue().postProcessMessage(message);
		assertThat(processed.getMessageProperties().getHeaders())
			.doesNotContainKey("X-Sent-By")
			.containsOnlyKeys("x-request-id", "cloudEvents:source");
	}
}
