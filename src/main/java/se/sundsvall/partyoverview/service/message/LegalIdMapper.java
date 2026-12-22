package se.sundsvall.partyoverview.service.message;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.citizen.CitizenIntegration;
import se.sundsvall.partyoverview.integration.db.model.PartyType;
import se.sundsvall.partyoverview.integration.legalentity.LegalEntityIntegration;
import se.sundsvall.partyoverview.service.model.ObjectChange;
import se.sundsvall.partyoverview.service.model.PartyChange;

import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;
import static se.sundsvall.partyoverview.service.util.LogValueUtil.loggable;

/**
 * Maps the parties' legalIds to partyIds with Citizen and LegalEntity. A legalId that neither knows, or that has the
 * wrong format, has no partyId. A failure to look a legalId up is thrown, so that the message is tried again. No
 * legalId or partyId is logged. Is not to be called in a transaction.
 */
@Component
class LegalIdMapper {

	private static final Logger LOG = LoggerFactory.getLogger(LegalIdMapper.class);

	private final CitizenIntegration citizenIntegration;
	private final LegalEntityIntegration legalEntityIntegration;

	LegalIdMapper(final CitizenIntegration citizenIntegration, final LegalEntityIntegration legalEntityIntegration) {
		this.citizenIntegration = citizenIntegration;
		this.legalEntityIntegration = legalEntityIntegration;
	}

	/**
	 * Maps the only party of a {@code CUSTOMER} message.
	 *
	 * @param  change the message's change
	 * @return        the party with its partyId, or empty when it has neither a partyId nor a legalId that can be mapped
	 */
	Optional<PartyChange> mapCustomer(final ObjectChange change) {
		final var party = change.parties().getFirst();
		if (!needsMapping(party)) {
			return Optional.of(party).filter(customer -> customer.partyId() != null);
		}
		return partyIds(change.municipalityId(), List.of(party)).of(party).map(party::withPartyId);
	}

	/**
	 * Maps the parties of a message about an errand, an asset or a contract. Each party whose legalId cannot be mapped is
	 * skipped and logged on WARN with the object.
	 *
	 * @param  change     the message's change
	 * @param  classifier the classification of the source's roles
	 * @return            the parties that are applied: those with a partyId, those whose legalId could be mapped, and
	 *                    those without either. A party whose roles are all {@code IGNORED} is left out without its legalId
	 *                    being mapped.
	 */
	List<PartyChange> mapParties(final ObjectChange change, final PartyClassifier classifier) {
		final var parties = change.parties().stream()
			.filter(party -> !needsMapping(party) || !classifier.summarize(party.roles()).ignoredOnly())
			.toList();
		final var partyIds = partyIds(change.municipalityId(), parties.stream().filter(LegalIdMapper::needsMapping).toList());

		final var mapped = new ArrayList<PartyChange>();
		for (final var party : parties) {
			if (!needsMapping(party)) {
				mapped.add(party);
				continue;
			}
			partyIds.of(party).map(party::withPartyId).ifPresentOrElse(mapped::add, () -> {
				final var objectId = loggable(change.objectId());
				LOG.warn("A party of the object {} from {} is skipped, since its legalId is not known or has the wrong format", objectId, change.source());
			});
		}
		return mapped;
	}

	private static boolean needsMapping(final PartyChange party) {
		return party.partyId() == null && party.legalId() != null;
	}

	/**
	 * Looks up the partyIds of parties with a legalId, with one call to Citizen for all the persons and one call to
	 * LegalEntity per company.
	 */
	private PartyIds partyIds(final String municipalityId, final List<PartyChange> parties) {
		final var personalIdentityNumbers = legalIds(parties, PRIVATE);
		final Map<String, String> persons = personalIdentityNumbers.isEmpty() ? Map.of()
			: citizenIntegration.getPartyIds(municipalityId, personalIdentityNumbers);
		final var companies = new HashMap<String, String>();
		legalIds(parties, ENTERPRISE)
			.forEach(number -> legalEntityIntegration.getPartyId(municipalityId, number).ifPresent(partyId -> companies.put(number, partyId)));
		return new PartyIds(persons, companies);
	}

	private static List<String> legalIds(final List<PartyChange> parties, final PartyType partyType) {
		return parties.stream()
			.filter(party -> party.partyType() == partyType)
			.map(PartyChange::legalId)
			.distinct()
			.toList();
	}

	/**
	 * The partyIds by legalId. A sole trader's number is also its owner's, so they are kept per party type.
	 */
	private record PartyIds(Map<String, String> persons, Map<String, String> companies) {

		Optional<String> of(final PartyChange party) {
			return Optional.ofNullable((party.partyType() == PRIVATE ? persons : companies).get(party.legalId()));
		}
	}
}
