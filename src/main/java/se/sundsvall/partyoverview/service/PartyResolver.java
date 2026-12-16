package se.sundsvall.partyoverview.service;

import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.integration.citizen.CitizenIntegration;
import se.sundsvall.partyoverview.integration.legalentity.LegalEntityIntegration;
import se.sundsvall.partyoverview.service.model.ResolvedParty;
import se.sundsvall.partyoverview.service.model.ResolvedParty.EnterpriseParty;
import se.sundsvall.partyoverview.service.model.ResolvedParty.PrivateParty;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static se.sundsvall.partyoverview.integration.util.IntegrationFailureUtil.isNoAnswer;

/**
 * Decides the party type of a partyId that only the caller knows, such as when a note or a contact person creates the
 * customer. Citizen is asked first, and LegalEntity only when Citizen has no person with the partyId.
 */
@Service
public class PartyResolver {

	private static final Logger LOG = LoggerFactory.getLogger(PartyResolver.class);
	private static final String NO_ANSWER = "%s did not answer, so the party type could not be decided";
	private static final String REFUSED = "%s refused the call, so the party type could not be decided";

	private final CitizenIntegration citizenIntegration;
	private final LegalEntityIntegration legalEntityIntegration;

	public PartyResolver(final CitizenIntegration citizenIntegration, final LegalEntityIntegration legalEntityIntegration) {
		this.citizenIntegration = citizenIntegration;
		this.legalEntityIntegration = legalEntityIntegration;
	}

	/**
	 * Is not to be called in a transaction, since it calls Citizen and LegalEntity. A failure never becomes an empty
	 * answer, so that a temporary failure is never taken for a partyId that nobody knows.
	 *
	 * @param  municipalityId   the municipality
	 * @param  partyId          the partyId
	 * @return                  the party with Citizen's or LegalEntity's answer, or empty when neither knows the partyId
	 * @throws ThrowableProblem 503 when Citizen or LegalEntity does not answer, and 502 when it refuses the call, such as
	 *                          for a missing permission. The reason for a refusal is logged, not put in the problem.
	 *                          Another failure is thrown as it is.
	 */
	public Optional<ResolvedParty> resolve(final String municipalityId, final String partyId) {
		final var citizen = ask(CitizenIntegration.NAME, () -> citizenIntegration.getCitizen(municipalityId, partyId));
		if (citizen.isPresent()) {
			return citizen.map(PrivateParty::new);
		}
		return ask(LegalEntityIntegration.NAME, () -> legalEntityIntegration.getLegalEntity(municipalityId, partyId)).map(EnterpriseParty::new);
	}

	private static <T> T ask(final String integration, final Supplier<T> call) {
		try {
			return call.get();
		} catch (final RuntimeException e) {
			if (isNoAnswer(e)) {
				throw Problem.valueOf(SERVICE_UNAVAILABLE, NO_ANSWER.formatted(integration));
			}
			if (e instanceof final ClientProblem refusal) {
				LOG.error("{} refused a call that decides a party type: {}", integration, refusal.getDetail());
				throw Problem.valueOf(BAD_GATEWAY, REFUSED.formatted(integration));
			}
			throw e;
		}
	}
}
