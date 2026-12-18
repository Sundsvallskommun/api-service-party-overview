package se.sundsvall.partyoverview.integration.rabbitmq;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.config.ContainerCustomizer;
import org.springframework.amqp.rabbit.listener.DirectMessageListenerContainer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import se.sundsvall.dept44.support.Identifier;

/**
 * Keeps the producer's {@code X-Sent-By} off the listeners' threads (§9).
 * <p>
 * dept44's advice puts a message's {@code X-Sent-By} in the MDC as {@code sent_by}, which the PII masking does not
 * cover, and its Feign clients forward it to Citizen and LegalEntity. The queue gets every change on the shared
 * exchange, also from the sources that are skipped, and the value may be a citizen's partyId. The message flow never
 * uses it, so the header is removed in an after-receive post-processor, which the container runs before the advice
 * chain.
 */
@Configuration
class SentByConfiguration {

	/**
	 * Spring Boot applies a {@code ContainerCustomizer<DirectMessageListenerContainer>} to its container factory only when
	 * there is one such bean, so another one would turn this off.
	 *
	 * @return the customizer that every direct container gets
	 */
	@Bean
	ContainerCustomizer<DirectMessageListenerContainer> sentByRemover() {
		return container -> container.addAfterReceivePostProcessors(SentByConfiguration::removeSentBy);
	}

	private static Message removeSentBy(final Message message) {
		message.getMessageProperties().getHeaders().remove(Identifier.HEADER_NAME);
		return message;
	}
}
