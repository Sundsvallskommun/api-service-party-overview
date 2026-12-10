package se.sundsvall.partyoverview.integration.legalentity.configuration;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import se.sundsvall.partyoverview.integration.util.IntegrationUrlUtil;

/**
 * The URL and the timeouts of the calls to LegalEntity, bound from {@code integration.legalentity}.
 *
 * @param url            the URL, written as {@link IntegrationUrlUtil#requireLogbookForm(String)} requires, since
 *                       {@code logbook.excluded.paths} is built from it
 * @param connectTimeout the longest wait for a connection
 * @param readTimeout    the longest wait for the response
 */
@Validated
@ConfigurationProperties("integration.legalentity")
public record LegalEntityProperties(String url, @NotNull Duration connectTimeout, @NotNull Duration readTimeout) {

	public LegalEntityProperties {
		IntegrationUrlUtil.requireLogbookForm(url);
	}
}
