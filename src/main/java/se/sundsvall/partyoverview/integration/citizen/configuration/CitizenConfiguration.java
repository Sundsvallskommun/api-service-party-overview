package se.sundsvall.partyoverview.integration.citizen.configuration;

import feign.Request;
import feign.RequestTemplate;
import org.springframework.cloud.openfeign.FeignBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import se.sundsvall.dept44.configuration.feign.FeignConfiguration;
import se.sundsvall.dept44.configuration.feign.FeignMultiCustomizer;
import se.sundsvall.partyoverview.integration.util.IntegrationFailureUtil;

/**
 * The Feign client for Citizen: OAuth2 with the client registration {@value #CLIENT_ID}, {@code ShowClassified=true} on
 * every call, the timeouts in {@link CitizenProperties}, and an error decoder that keeps every error status.
 */
@Import(FeignConfiguration.class)
public class CitizenConfiguration {

	public static final String CLIENT_ID = "citizen";

	/**
	 * Includes persons with protected personal data in every answer, also from {@code guid/batch}, whose specification
	 * lacks the parameter (decision 93).
	 */
	private static final String SHOW_CLASSIFIED = "ShowClassified";

	@Bean
	FeignBuilderCustomizer feignBuilderCustomizer(final CitizenProperties properties, final ClientRegistrationRepository clientRegistrationRepository) {
		return FeignMultiCustomizer.create()
			.withErrorDecoder(IntegrationFailureUtil.errorDecoder(CLIENT_ID))
			.withRetryableOAuth2InterceptorForClientRegistration(clientRegistrationRepository.findByRegistrationId(CLIENT_ID))
			.withRequestInterceptor(CitizenConfiguration::showClassified)
			.withRequestOptions(new Request.Options(properties.connectTimeout(), properties.readTimeout(), true))
			.composeCustomizersToOne();
	}

	/**
	 * Feign applies the interceptors to the same request again when it retries a call with a new token.
	 */
	private static void showClassified(final RequestTemplate template) {
		if (!template.queries().containsKey(SHOW_CLASSIFIED)) {
			template.query(SHOW_CLASSIFIED, "true");
		}
	}
}
