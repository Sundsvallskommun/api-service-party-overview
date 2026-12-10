package se.sundsvall.partyoverview.integration.legalentity;

import generated.se.sundsvall.legalentity.LegalEntity2;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.springframework.core.io.ClassPathResource;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * LegalEntity's answer for SCA Forest Products, whose officers are made up.
 */
public final class LegalEntityFixtures {

	public static final String SCA_PARTY_ID = "442530dc-97c7-48af-945f-e684a7211085";
	public static final String SCA_ORGANIZATION_NUMBER = "5563793586";
	private static final String SCA_ANSWER_FILE = "legalentity/sca-forest-products.json";

	private LegalEntityFixtures() {}

	/**
	 * @return the answer as LegalEntity sends it
	 */
	public static String scaJson() {
		try {
			return new ClassPathResource(SCA_ANSWER_FILE).getContentAsString(UTF_8);
		} catch (final IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/**
	 * @return the answer as LegalEntity gives it, read as Spring reads it, without failing on fields that are not in the
	 *         specification
	 */
	public static LegalEntity2 sca() {
		return JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build().readValue(scaJson(), LegalEntity2.class);
	}

	/**
	 * @return the answer as the integration maps it
	 */
	public static LegalEntity scaLegalEntity() {
		return LegalEntityMapper.toLegalEntity(SCA_PARTY_ID, sca());
	}
}
