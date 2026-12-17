package se.sundsvall.partyoverview.service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.citizen.CitizenIntegration;
import se.sundsvall.partyoverview.integration.citizen.model.Citizen;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.integration.legalentity.LegalEntityIntegration;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity.Kind;
import se.sundsvall.partyoverview.integration.legalentity.model.Officer;
import se.sundsvall.partyoverview.integration.util.LegalIdUtil;
import se.sundsvall.partyoverview.service.model.ContactProtection;
import se.sundsvall.partyoverview.service.model.FetchedProfile;
import se.sundsvall.partyoverview.service.model.NewCustomer;
import se.sundsvall.partyoverview.service.model.OfficerContact;
import se.sundsvall.partyoverview.service.model.RegistryAnswer;

import static java.time.ZoneId.systemDefault;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;
import static se.sundsvall.partyoverview.integration.util.IntegrationFailureUtil.isNoAnswer;
import static se.sundsvall.partyoverview.integration.util.LegalIdUtil.isPersonalIdentityNumber;

/**
 * Looks up in Citizen and LegalEntity what is needed to create a company customer or to check the protection of a
 * company that is a contact person: whether the company is a sole trader and who owns it, and its profile with the
 * officers. Also fetches the population register's status of persons. Is not to be called in a transaction.
 * <p>
 * When Citizen or LegalEntity gives no answer, the method's callback gets the integration's name, and the method
 * returns what can be had without the answer, such as an unknown owner, no profile or no status. Every other failure,
 * such as a 401, is thrown as it is. Nothing that Citizen or LegalEntity answers is logged.
 */
@Component
public class PartyLookup {

	private static final Set<String> PERSON_IDENTITY_TYPES = Set.of("PERSONNUMMER", "SAMORDNINGSNUMMER");
	private static final Set<String> ORGANIZATION_IDENTITY_TYPES = Set.of("ORGANISATIONSNUMMER");

	private final CitizenIntegration citizenIntegration;
	private final LegalEntityIntegration legalEntityIntegration;
	private final RegistryPersonRepository registryPersonRepository;

	public PartyLookup(final CitizenIntegration citizenIntegration, final LegalEntityIntegration legalEntityIntegration,
		final RegistryPersonRepository registryPersonRepository) {
		this.citizenIntegration = citizenIntegration;
		this.legalEntityIntegration = legalEntityIntegration;
		this.registryPersonRepository = registryPersonRepository;
	}

	/**
	 * @param  municipalityId the municipality
	 * @param  partyId        the company's partyId
	 * @param  onNoAnswer     gets the integration when LegalEntity did not answer
	 * @return                the company, or empty when LegalEntity does not know it or did not answer
	 */
	public Optional<LegalEntity> legalEntity(final String municipalityId, final String partyId, final Consumer<String> onNoAnswer) {
		return orNoAnswer(onNoAnswer, () -> ask(LegalEntityIntegration.NAME, () -> legalEntityIntegration.getLegalEntity(municipalityId, partyId)));
	}

	/**
	 * Tells how a new company customer is created: who owns it when it is a sole trader, and its profile with the
	 * officers, whose numbers are looked up. A sole trader has no officers.
	 *
	 * @param  municipalityId     the municipality
	 * @param  organizationNumber the company's number from a message, or null to take it from LegalEntity's answer
	 * @param  legalEntity        LegalEntity's answer, or empty when LegalEntity does not know the company or did not
	 *                            answer
	 * @param  fetched            when the call to LegalEntity started
	 * @param  onNoAnswer         gets the integration when the owner or the officers could not be looked up, since it did
	 *                            not answer
	 * @param  onOfficerNoAnswer  gets the integration once for each officer that is a sole trader whose owner Citizen did
	 *                            not answer for, when the officers are returned
	 * @return                    the new customer. It has {@code registryPartyUnknown} when it cannot be told whether the
	 *                            company is a sole trader or who owns it, and no profile when LegalEntity gave none or the
	 *                            officers could not be looked up.
	 */
	public NewCustomer newEnterprise(final String municipalityId, final String organizationNumber, final Optional<LegalEntity> legalEntity,
		final OffsetDateTime fetched, final Consumer<String> onNoAnswer, final Consumer<String> onOfficerNoAnswer) {
		final var kind = organizationNumber != null ? kindOf(organizationNumber) : legalEntity.map(LegalEntity::kind).orElse(Kind.UNKNOWN);
		final var number = organizationNumber != null ? organizationNumber : legalEntity.map(LegalEntity::organizationNumber).orElse(null);

		final NewCustomer withoutProfile = switch (kind) {
			case COMPANY -> new NewCustomer(null, false, null);
			case UNKNOWN -> new NewCustomer(null, true, null);
			case SOLE_TRADER -> ownerPartyId(municipalityId, number, onNoAnswer)
				.map(owner -> new NewCustomer(owner, false, null))
				.orElseGet(() -> new NewCustomer(null, true, null));
		};
		final var profile = legalEntity.flatMap(answer -> profile(municipalityId, answer, kind == Kind.SOLE_TRADER, fetched, onNoAnswer, onOfficerNoAnswer));
		return new NewCustomer(withoutProfile.registryPartyId(), withoutProfile.registryPartyUnknown(), profile.orElse(null));
	}

	/**
	 * Gives a company's profile from LegalEntity's answer, with the officers, whose numbers are looked up. A sole trader,
	 * as LegalEntity's organization number tells, has no officers.
	 *
	 * @param  municipalityId    the municipality
	 * @param  legalEntity       LegalEntity's answer
	 * @param  fetched           when the call to LegalEntity started
	 * @param  onNoAnswer        gets the integration when the officers could not be looked up, since it did not answer
	 * @param  onOfficerNoAnswer gets the integration once for each officer that is a sole trader whose owner Citizen did
	 *                           not answer for, when the officers are returned
	 * @return                   the profile, or empty when LegalEntity gave none or the officers could not be looked up
	 */
	public Optional<FetchedProfile> profile(final String municipalityId, final LegalEntity legalEntity, final OffsetDateTime fetched,
		final Consumer<String> onNoAnswer, final Consumer<String> onOfficerNoAnswer) {
		return profile(municipalityId, legalEntity, legalEntity.kind() == Kind.SOLE_TRADER, fetched, onNoAnswer, onOfficerNoAnswer);
	}

	private Optional<FetchedProfile> profile(final String municipalityId, final LegalEntity legalEntity, final boolean soleTrader, final OffsetDateTime fetched,
		final Consumer<String> onNoAnswer, final Consumer<String> onOfficerNoAnswer) {
		if (legalEntity.profile() == null) {
			return Optional.empty();
		}
		return officers(municipalityId, soleTrader ? null : legalEntity.organizationNumber(), onNoAnswer, onOfficerNoAnswer)
			.map(officers -> new FetchedProfile(legalEntity.profile(), officers, fetched));
	}

	/**
	 * Checks a company that is no customer, or whose ownership is unknown, as a new company customer.
	 *
	 * @param  municipalityId     the municipality
	 * @param  partyId            the company's partyId
	 * @param  organizationNumber the number from the message, or null to fetch it from LegalEntity
	 * @param  onNoAnswer         gets the integration that did not answer
	 * @return                    the owner for a sole trader, {@code NONE} for another company, and {@code UNVERIFIED}
	 *                            when it cannot be told which it is or who owns it
	 */
	public ContactProtection enterpriseProtection(final String municipalityId, final String partyId, final String organizationNumber,
		final Consumer<String> onNoAnswer) {
		var number = organizationNumber;
		if (number == null) {
			final var legalEntity = legalEntity(municipalityId, partyId, onNoAnswer);
			if (legalEntity.map(LegalEntity::kind).orElse(Kind.UNKNOWN) == Kind.UNKNOWN) {
				return ContactProtection.unverified();
			}
			number = legalEntity.get().organizationNumber();
		}
		if (kindOf(number) == Kind.COMPANY) {
			return ContactProtection.company();
		}
		return ownerPartyId(municipalityId, number, onNoAnswer).map(ContactProtection::registry).orElseGet(ContactProtection::unverified);
	}

	/**
	 * Fetches the population register's status of the persons that are missing in {@code registry_person} or have
	 * {@code UNKNOWN}. A person that Citizen has no record for gets an answer with {@code UNKNOWN}.
	 *
	 * @param  municipalityId the municipality that Citizen is called with
	 * @param  partyIds       the persons' partyIds
	 * @param  onNoAnswer     gets the integration and the persons when Citizen did not answer
	 * @return                the answers by partyId, or no answers when Citizen did not answer
	 */
	public Map<String, RegistryAnswer> registryAnswers(final String municipalityId, final Collection<String> partyIds,
		final BiConsumer<String, Set<String>> onNoAnswer) {
		if (partyIds.isEmpty()) {
			return Map.of();
		}
		final var storedLevels = new HashMap<String, ProtectionLevel>();
		registryPersonRepository.findByPartyIdIn(partyIds).forEach(person -> storedLevels.put(person.getPartyId(), person.getProtection()));
		final var toFetch = partyIds.stream()
			.filter(partyId -> storedLevels.getOrDefault(partyId, UNKNOWN) == UNKNOWN)
			.toList();
		if (toFetch.isEmpty()) {
			return Map.of();
		}
		final var checked = OffsetDateTime.now(systemDefault());
		final var citizens = orNoAnswer(integration -> onNoAnswer.accept(integration, new HashSet<>(toFetch)),
			() -> Optional.of(ask(CitizenIntegration.NAME, () -> citizenIntegration.getCitizens(municipalityId, toFetch))));
		if (citizens.isEmpty()) {
			return Map.of();
		}
		final var answers = new LinkedHashMap<String, RegistryAnswer>();
		toFetch.forEach(partyId -> answers.put(partyId, Optional.ofNullable(citizens.get().get(partyId))
			.map(citizen -> RegistryAnswer.of(citizen, checked))
			.orElseGet(() -> RegistryAnswer.noRecord(checked))));
		return answers;
	}

	/**
	 * Fetches the population register's records of persons, whatever their status is.
	 *
	 * @param  municipalityId the municipality that Citizen is called with
	 * @param  partyIds       the persons' partyIds
	 * @param  onNoAnswer     gets the integration when Citizen did not answer
	 * @return                the persons that Citizen has a record for, by their partyId in lower case, or empty when
	 *                        Citizen did not answer
	 */
	public Optional<Map<String, Citizen>> citizens(final String municipalityId, final Collection<String> partyIds, final Consumer<String> onNoAnswer) {
		return orNoAnswer(onNoAnswer, () -> Optional.of(ask(CitizenIntegration.NAME, () -> citizenIntegration.getCitizens(municipalityId, partyIds))));
	}

	/**
	 * @param  organizationNumber the company's number, or null for a sole trader, which has no officers
	 * @param  onNoAnswer         gets the integration when Citizen or LegalEntity did not answer
	 * @param  onOfficerNoAnswer  gets the integration for each officer whose owner Citizen did not answer for, when the
	 *                            officers are returned
	 * @return                    the officers with their numbers looked up, or empty when Citizen or LegalEntity did not
	 *                            answer, so that no profile is written
	 */
	private Optional<List<OfficerContact>> officers(final String municipalityId, final String organizationNumber, final Consumer<String> onNoAnswer,
		final Consumer<String> onOfficerNoAnswer) {
		if (organizationNumber == null) {
			return Optional.of(List.of());
		}
		final var unansweredOfficers = new ArrayList<String>();
		final Optional<List<OfficerContact>> officerContacts = orNoAnswer(onNoAnswer, () -> {
			final var officers = ask(LegalEntityIntegration.NAME, () -> legalEntityIntegration.getOfficers(municipalityId, organizationNumber));
			final var personalIdentityNumbers = officers.stream()
				.filter(officer -> identityTypeIn(officer, PERSON_IDENTITY_TYPES) && isPersonalIdentityNumber(officer.identityCode()))
				.map(officer -> LegalIdUtil.toTwelveDigits(officer.identityCode(), LocalDate.now(systemDefault())))
				.toList();
			final var personPartyIds = ask(CitizenIntegration.NAME, () -> citizenIntegration.getPartyIds(municipalityId, personalIdentityNumbers));
			return Optional.of(officers.stream().map(officer -> toOfficerContact(municipalityId, officer, personPartyIds, unansweredOfficers::add)).toList());
		});
		if (officerContacts.isPresent()) {
			unansweredOfficers.forEach(onOfficerNoAnswer);
		}
		return officerContacts;
	}

	/**
	 * @param onNoAnswer gets the integration when the officer is a sole trader whose owner Citizen did not answer for
	 */
	private OfficerContact toOfficerContact(final String municipalityId, final Officer officer, final Map<String, String> personPartyIds,
		final Consumer<String> onNoAnswer) {
		if (identityTypeIn(officer, PERSON_IDENTITY_TYPES)) {
			final var partyId = isPersonalIdentityNumber(officer.identityCode())
				? personPartyIds.get(LegalIdUtil.toTwelveDigits(officer.identityCode(), LocalDate.now(systemDefault())))
				: null;
			return new OfficerContact(officer.name(), officer.function(), partyId,
				partyId == null ? ContactProtection.unverified() : ContactProtection.registry(partyId));
		}
		if (identityTypeIn(officer, ORGANIZATION_IDENTITY_TYPES)) {
			final var partyId = ask(LegalEntityIntegration.NAME, () -> legalEntityIntegration.getPartyId(municipalityId, officer.identityCode())).orElse(null);
			return new OfficerContact(officer.name(), officer.function(), partyId,
				partyId == null ? ContactProtection.unverified() : enterpriseProtection(municipalityId, partyId, officer.identityCode(), onNoAnswer));
		}
		return new OfficerContact(officer.name(), officer.function(), null, ContactProtection.unverified());
	}

	private static boolean identityTypeIn(final Officer officer, final Set<String> types) {
		return officer.identityCode() != null && officer.identityType() != null && types.contains(officer.identityType().toUpperCase(Locale.ROOT));
	}

	private static Kind kindOf(final String organizationNumber) {
		return isPersonalIdentityNumber(organizationNumber) ? Kind.SOLE_TRADER : Kind.COMPANY;
	}

	/**
	 * @param  onNoAnswer gets the integration when Citizen did not answer
	 * @return            the partyId of a sole trader's owner, or empty when Citizen does not know the owner or did not
	 *                    answer
	 */
	private Optional<String> ownerPartyId(final String municipalityId, final String organizationNumber, final Consumer<String> onNoAnswer) {
		final var number = LegalIdUtil.toTwelveDigits(organizationNumber, LocalDate.now(systemDefault()));
		return orNoAnswer(onNoAnswer, () -> Optional.ofNullable(ask(CitizenIntegration.NAME, () -> citizenIntegration.getPartyIds(municipalityId, List.of(number))).get(number)));
	}

	/**
	 * Calls Citizen or LegalEntity.
	 *
	 * @param  integration       the integration's name, for the callback
	 * @return                   the call's answer
	 * @throws NoAnswerException when the integration gave no answer. Every other failure is thrown as it is.
	 */
	private static <T> T ask(final String integration, final Supplier<T> call) {
		try {
			return call.get();
		} catch (final RuntimeException e) {
			if (isNoAnswer(e)) {
				throw new NoAnswerException(integration, e);
			}
			throw e;
		}
	}

	/**
	 * @param  onNoAnswer gets the integration that gave no answer
	 * @param  lookup     a lookup that calls the integrations with {@link #ask}
	 * @return            the lookup's result, or empty when an integration gave no answer
	 */
	private static <T> Optional<T> orNoAnswer(final Consumer<String> onNoAnswer, final Supplier<Optional<T>> lookup) {
		try {
			return lookup.get();
		} catch (final NoAnswerException e) {
			onNoAnswer.accept(e.integration);
			return Optional.empty();
		}
	}

	/**
	 * No answer from Citizen or LegalEntity, thrown by {@link #ask} and caught by {@link #orNoAnswer}, so that it never
	 * leaves the class.
	 */
	private static final class NoAnswerException extends RuntimeException {

		private static final long serialVersionUID = 1L;

		private final String integration;

		NoAnswerException(final String integration, final RuntimeException cause) {
			super(integration + " did not answer", cause, false, false);
			this.integration = integration;
		}
	}
}
