package se.sundsvall.partyoverview.integration.legalentity.configuration;

import feign.Request;
import org.springframework.cloud.openfeign.FeignBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import se.sundsvall.dept44.configuration.feign.FeignConfiguration;
import se.sundsvall.dept44.configuration.feign.FeignMultiCustomizer;
import se.sundsvall.partyoverview.integration.util.IntegrationFailureUtil;

/**
 * The Feign client for LegalEntity: OAuth2 with the client registration {@value #CLIENT_ID}, the timeouts in
 * {@link LegalEntityProperties}, and an error decoder that keeps every error status.
 */
@Import(FeignConfiguration.class)
public class LegalEntityConfiguration {

	public static final String CLIENT_ID = "legalentity";

	@Bean
	FeignBuilderCustomizer feignBuilderCustomizer(final LegalEntityProperties properties, final ClientRegistrationRepository clientRegistrationRepository) {
		return FeignMultiCustomizer.create()
			.withErrorDecoder(IntegrationFailureUtil.errorDecoder(CLIENT_ID))
			.withRetryableOAuth2InterceptorForClientRegistration(clientRegistrationRepository.findByRegistrationId(CLIENT_ID))
			.withRequestOptions(new Request.Options(properties.connectTimeout(), properties.readTimeout(), true))
			.composeCustomizersToOne();
	}
}
