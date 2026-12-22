package se.sundsvall.partyoverview.integration.citizen;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.integration.exception.AccessRefusedProblem;
import se.sundsvall.partyoverview.integration.exception.IntegrationOutageException;
import se.sundsvall.partyoverview.integration.util.IntegrationFailureUtil;
import se.sundsvall.partyoverview.integration.util.LegalIdUtil;

import static java.util.Collections.unmodifiableMap;
import static java.util.Objects.requireNonNullElse;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static se.sundsvall.partyoverview.integration.citizen.CitizenMapper.toCitizen;
import static se.sundsvall.partyoverview.integration.citizen.CitizenMapper.toCitizens;
import static se.sundsvall.partyoverview.integration.citizen.configuration.CitizenConfiguration.CLIENT_ID;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;
import static se.sundsvall.partyoverview.integration.util.IntegrationFailureUtil.hasStatus;

/**
 * The calls to Citizen. Every call is made with {@code ShowClassified=true}, so that persons with protected personal
 * data are in the answer.
 * <p>
 * The failures are the same for every method, and never hold a legalId, a partyId or anything from the answer:
 * <ul>
 * <li>{@link IntegrationOutageException}: Citizen or its token endpoint did not answer, or answered 408 or 429.</li>
 * <li>{@link AccessRefusedProblem} with the status 502: Citizen answered 401, which means that the permission in
 * Metakatalogen is missing, or 403, or the token endpoint answered 4xx or gave no token.</li>
 * <li>{@link ClientProblem} with the status 502: Citizen answered another 4xx.</li>
 * <li>{@code ServerProblem} with the status 502: Citizen or its token endpoint answered 5xx, or Citizen's answer could
 * not be read.</li>
 * <li>{@code CallNotPermittedException}: the circuit breaker is open.</li>
 * </ul>
 */
@Component
public class CitizenIntegration {

	/** The integration's name in log lines and problems. */
	public static final String NAME = "Citizen";

	private static final String UNAUTHORIZED_DETAIL = CLIENT_ID + " answered 401 Unauthorized. party-overview's application has no permission in Metakatalogen to call "
		+ "Citizen with ShowClassified=true. Register the permission, then move the messages back from the dead letter queues";

	private final CitizenClient client;

	public CitizenIntegration(final CitizenClient client) {
		this.client = client;
	}

	/**
	 * Looks up the partyIds of personal identity numbers. A number that is not a valid {@code PRIVATE} legalId, with 12
	 * digits and a right check digit, is not sent. A number whose element in the answer has no {@code success} gets no
	 * partyId.
	 *
	 * @param  municipalityId          the municipality
	 * @param  personalIdentityNumbers the numbers
	 * @return                         each number that Citizen found, with its partyId. No call is made when no number is
	 *                                 valid.
	 */
	public Map<String, String> getPartyIds(final String municipalityId, final Collection<String> personalIdentityNumbers) {
		final var numbers = personalIdentityNumbers.stream()
			.filter(number -> LegalIdUtil.isValid(PRIVATE, number))
			.distinct()
			.toList();
		if (numbers.isEmpty()) {
			return Map.of();
		}
		final var requested = Set.copyOf(numbers);
		final var partyIds = new LinkedHashMap<String, String>();
		callForList(() -> client.getPersonIds(municipalityId, numbers)).stream()
			.filter(Objects::nonNull)
			.filter(element -> Boolean.TRUE.equals(element.getSuccess()) && element.getPersonId() != null && element.getPersonNumber() != null)
			.filter(element -> requested.contains(element.getPersonNumber()))
			.forEach(element -> partyIds.putIfAbsent(element.getPersonNumber(), element.getPersonId().toString()));
		return unmodifiableMap(partyIds);
	}

	/**
	 * @param  municipalityId the municipality
	 * @param  partyId        the person's partyId
	 * @return                the person, or empty when Citizen has no person with the partyId (204 or 404)
	 */
	public Optional<Citizen> getCitizen(final String municipalityId, final String partyId) {
		try {
			return client.getCitizen(municipalityId, partyId)
				.map(citizen -> toCitizen(partyId.toLowerCase(Locale.ROOT), citizen));
		} catch (final RuntimeException e) {
			if (hasStatus(e, NOT_FOUND)) {
				return Optional.empty();
			}
			throw translate(e);
		}
	}

	/**
	 * @param  municipalityId the municipality
	 * @param  partyIds       the persons' partyIds
	 * @return                the persons that Citizen has, by their partyId in lower case. A person that is missing has
	 *                        an unknown protection status. No call is made when there are no partyIds.
	 */
	public Map<String, Citizen> getCitizens(final String municipalityId, final Collection<String> partyIds) {
		final var lowerCasePartyIds = partyIds.stream()
			.map(partyId -> partyId.toLowerCase(Locale.ROOT))
			.distinct()
			.toList();
		if (lowerCasePartyIds.isEmpty()) {
			return Map.of();
		}
		final var requested = Set.copyOf(lowerCasePartyIds);
		final var citizens = new LinkedHashMap<String, Citizen>();
		toCitizens(callForList(() -> client.getCitizens(municipalityId, lowerCasePartyIds))).stream()
			.filter(citizen -> requested.contains(citizen.partyId()))
			.forEach(citizen -> citizens.putIfAbsent(citizen.partyId(), citizen));
		return unmodifiableMap(citizens);
	}

	/**
	 * @return the call's answer, or an empty list when the answer has no body
	 */
	private static <T> List<T> callForList(final Supplier<List<T>> call) {
		try {
			return requireNonNullElse(call.get(), List.of());
		} catch (final RuntimeException e) {
			throw translate(e);
		}
	}

	private static RuntimeException translate(final RuntimeException e) {
		if (hasStatus(e, UNAUTHORIZED)) {
			return new AccessRefusedProblem(UNAUTHORIZED_DETAIL);
		}
		return IntegrationFailureUtil.translate(CLIENT_ID, e);
	}
}
