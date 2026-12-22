package se.sundsvall.partyoverview.service.protection;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.db.CustomerRepository.CustomerState;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository.PersonToCheck;
import se.sundsvall.partyoverview.service.model.LockKey;
import se.sundsvall.partyoverview.service.model.RegistryAnswer;
import se.sundsvall.partyoverview.service.party.PartyLookup;

import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MICROS;

/**
 * Looks up in Citizen and LegalEntity what the nightly check writes (§5.4). Is not to be called in a transaction.
 */
@Component
public class RefreshLookup {

	private final PartyLookup partyLookup;

	public RefreshLookup(final PartyLookup partyLookup) {
		this.partyLookup = partyLookup;
	}

	/**
	 * Calls LegalEntity for a company, and Citizen when the company still has {@code registry_party_unknown} and is a
	 * sole trader.
	 *
	 * @param  state      what the company was selected by
	 * @param  profile    true if its profile is to be fetched
	 * @param  unanswered counts the integrations that did not answer
	 * @return            the answer, or empty when LegalEntity did not answer
	 */
	Optional<CompanyAnswer> company(final CustomerState state, final boolean profile, final UnansweredLookups unanswered) {
		final var key = new LockKey(state.getMunicipalityId(), state.getPartyId());
		final var called = OffsetDateTime.now(systemDefault()).truncatedTo(MICROS);
		final var noAnswer = new AtomicBoolean();
		final Consumer<String> onNoAnswer = unanswered::add;
		final var legalEntity = partyLookup.legalEntity(key.municipalityId(), key.partyId(), onNoAnswer.andThen(_ -> noAnswer.set(true)));
		if (noAnswer.get()) {
			return Optional.empty();
		}
		if (legalEntity.isEmpty()) {
			return Optional.of(CompanyAnswer.notFound(key, called));
		}
		if (state.isRegistryPartyUnknown()) {
			final var ownership = partyLookup.newEnterprise(key.municipalityId(), null, legalEntity, called, onNoAnswer, onNoAnswer);
			return Optional.of(new CompanyAnswer(key, called, legalEntity.get(), ownership, ownership.profile()));
		}
		final var fetchedProfile = profile ? partyLookup.profile(key.municipalityId(), legalEntity.get(), called, onNoAnswer, onNoAnswer).orElse(null) : null;
		return Optional.of(new CompanyAnswer(key, called, legalEntity.get(), null, fetchedProfile));
	}

	/**
	 * Calls Citizen once per municipality of the persons.
	 *
	 * @param  persons    the persons
	 * @param  unanswered counts the persons that Citizen did not answer for
	 * @return            the answers for the persons whose municipality Citizen answered for
	 */
	List<PersonAnswer> persons(final List<PersonToCheck> persons, final UnansweredLookups unanswered) {
		final var byMunicipality = new TreeMap<String, List<String>>();
		persons.forEach(person -> byMunicipality.computeIfAbsent(person.getMunicipalityId(), _ -> new ArrayList<>()).add(person.getPartyId()));
		final var answers = new ArrayList<PersonAnswer>();
		byMunicipality.forEach((municipalityId, partyIds) -> {
			final var checked = OffsetDateTime.now(systemDefault());
			partyLookup.citizens(municipalityId, partyIds, integration -> unanswered.add(integration, partyIds.size()))
				.ifPresent(citizens -> partyIds.forEach(partyId -> {
					final var citizen = citizens.get(partyId.toLowerCase(Locale.ROOT));
					answers.add(new PersonAnswer(partyId, municipalityId, RegistryAnswer.of(citizen, checked), citizen));
				}));
		});
		return answers;
	}
}
