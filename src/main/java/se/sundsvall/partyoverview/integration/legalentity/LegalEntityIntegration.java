package se.sundsvall.partyoverview.integration.legalentity;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.partyoverview.integration.IntegrationOutageException;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity;
import se.sundsvall.partyoverview.integration.legalentity.model.Officer;
import se.sundsvall.partyoverview.integration.util.LegalIdUtil;

import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.strip;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityMapper.toLegalEntity;
import static se.sundsvall.partyoverview.integration.legalentity.configuration.LegalEntityConfiguration.CLIENT_ID;
import static se.sundsvall.partyoverview.integration.util.IntegrationFailureUtil.hasStatus;
import static se.sundsvall.partyoverview.integration.util.IntegrationFailureUtil.translate;

/**
 * The calls to LegalEntity.
 * <p>
 * The failures are the same for every method, and never hold an organization number, a partyId or anything from the
 * answer:
 * <ul>
 * <li>{@link IntegrationOutageException}: LegalEntity or its token endpoint did not answer, or answered 408 or
 * 429.</li>
 * <li>{@code ClientProblem} with the status 502: LegalEntity answered another 4xx than the ones each method
 * describes, or the token endpoint answered 4xx or gave no token.</li>
 * <li>{@link ServerProblem} with the status 502: LegalEntity or its token endpoint answered 5xx, or LegalEntity's
 * answer could not be read.</li>
 * <li>{@code CallNotPermittedException}: the circuit breaker is open.</li>
 * </ul>
 */
@Component
public class LegalEntityIntegration {

	/** The integration's name in log lines and problems. */
	public static final String NAME = "LegalEntity";

	private static final Pattern UUID_FORMAT = Pattern.compile("\\p{XDigit}{8}-\\p{XDigit}{4}-\\p{XDigit}{4}-\\p{XDigit}{4}-\\p{XDigit}{12}");

	private final LegalEntityClient client;

	public LegalEntityIntegration(final LegalEntityClient client) {
		this.client = client;
	}

	/**
	 * Looks up the partyId of an organization number. A number that is not a valid {@code ENTERPRISE} legalId is not
	 * sent. A sole trader's number, the owner's personal identity number, is sent with 10 digits.
	 *
	 * @param  municipalityId     the municipality
	 * @param  organizationNumber the organization number, with 10 digits, or with 10 or 12 for a sole trader
	 * @return                    the partyId in lower case, or empty when the number is not valid, or when LegalEntity
	 *                            answers without a body (204), or 404 or 400
	 */
	public Optional<String> getPartyId(final String municipalityId, final String organizationNumber) {
		if (!LegalIdUtil.isValid(ENTERPRISE, organizationNumber)) {
			return Optional.empty();
		}
		final String answer;
		try {
			answer = client.getPartyId(municipalityId, LegalIdUtil.toTenDigits(organizationNumber));
		} catch (final RuntimeException e) {
			if (hasStatus(e, NOT_FOUND) || hasStatus(e, BAD_REQUEST)) {
				return Optional.empty();
			}
			throw translate(CLIENT_ID, e);
		}
		return isBlank(answer) ? Optional.empty() : Optional.of(toPartyId(answer));
	}

	/**
	 * @param  municipalityId the municipality
	 * @param  partyId        the company's partyId
	 * @return                the company, or empty when LegalEntity has no company with the partyId (204 or 404)
	 */
	public Optional<LegalEntity> getLegalEntity(final String municipalityId, final String partyId) {
		try {
			return client.getLegalEntity(municipalityId, partyId)
				.map(legalEntity -> toLegalEntity(partyId.toLowerCase(Locale.ROOT), legalEntity));
		} catch (final RuntimeException e) {
			if (hasStatus(e, NOT_FOUND)) {
				return Optional.empty();
			}
			throw translate(CLIENT_ID, e);
		}
	}

	/**
	 * Fetches a company's officers. A sole trader has none, and its number, the owner's personal identity number, is
	 * never sent, since it would be in the URL.
	 *
	 * @param  municipalityId     the municipality
	 * @param  organizationNumber the organization number from {@link #getLegalEntity(String, String)}
	 * @return                    the officers, or an empty list when the number is not a valid {@code ENTERPRISE}
	 *                            legalId or is a sole trader's, or when LegalEntity answers 204 or 404
	 */
	public List<Officer> getOfficers(final String municipalityId, final String organizationNumber) {
		if (!LegalIdUtil.isValid(ENTERPRISE, organizationNumber) || LegalIdUtil.isPersonalIdentityNumber(organizationNumber)) {
			return List.of();
		}
		try {
			return client.getEngagements(municipalityId, organizationNumber)
				.map(LegalEntityMapper::toOfficers)
				.orElse(List.of());
		} catch (final RuntimeException e) {
			if (hasStatus(e, NOT_FOUND)) {
				return List.of();
			}
			throw translate(CLIENT_ID, e);
		}
	}

	private static String toPartyId(final String answer) {
		final var partyId = strip(answer, "\" \t\r\n");
		if (!UUID_FORMAT.matcher(partyId).matches()) {
			throw new ServerProblem(BAD_GATEWAY, CLIENT_ID + " answered with a partyId that is not a UUID");
		}
		return partyId.toLowerCase(Locale.ROOT);
	}
}
