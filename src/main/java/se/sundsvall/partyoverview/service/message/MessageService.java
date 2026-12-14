package se.sundsvall.partyoverview.service.message;

import generated.se.sundsvall.partyoverview.ObjectMessage;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import se.sundsvall.dept44.requestid.RequestId;
import se.sundsvall.partyoverview.integration.citizen.CitizenIntegration;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.DeadlockRetry;
import se.sundsvall.partyoverview.integration.db.PartyRoleRepository;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.PartyRoleEntity;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.integration.legalentity.LegalEntityIntegration;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity;
import se.sundsvall.partyoverview.integration.legalentity.model.LegalEntity.Kind;
import se.sundsvall.partyoverview.integration.legalentity.model.Officer;
import se.sundsvall.partyoverview.integration.util.LegalIdUtil;
import se.sundsvall.partyoverview.service.mapper.ObjectChangeMapper;
import se.sundsvall.partyoverview.service.message.PartyClassifier.ClassifiedParties;
import se.sundsvall.partyoverview.service.message.PreparedMessage.ContactPerson;
import se.sundsvall.partyoverview.service.message.PreparedMessage.CustomerParty;
import se.sundsvall.partyoverview.service.message.PreparedMessage.NewCustomer;
import se.sundsvall.partyoverview.service.model.ContactProtection;
import se.sundsvall.partyoverview.service.model.FetchedProfile;
import se.sundsvall.partyoverview.service.model.ObjectChange;
import se.sundsvall.partyoverview.service.model.OfficerContact;
import se.sundsvall.partyoverview.service.model.PartyChange;
import se.sundsvall.partyoverview.service.model.RegistryAnswer;

import static java.time.ZoneId.systemDefault;
import static java.util.Objects.requireNonNullElse;
import static se.sundsvall.partyoverview.integration.db.model.Operation.DELETE;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.UNCLASSIFIED;
import static se.sundsvall.partyoverview.integration.util.IntegrationFailureUtil.isNoAnswer;
import static se.sundsvall.partyoverview.integration.util.LegalIdUtil.isPersonalIdentityNumber;

/**
 * Applies the messages about errands, assets, contracts and customers.
 * <p>
 * The message is validated, and its parties are looked up in Citizen and LegalEntity outside any transaction, so that
 * a slow integration holds no locks in the database. {@link MessageWriter} then writes the message in a transaction
 * that {@link DeadlockRetry} runs again on a deadlock, a lock timeout or a duplicate key.
 * <ul>
 * <li>A legalId is mapped to a partyId for every party except those whose roles are all {@code IGNORED}. A legalId that
 * Citizen or LegalEntity does not know, or that has the wrong format, skips the party. A failure to look it up is
 * thrown, so that the message is tried again.</li>
 * <li>A role that the source has not classified is saved as {@code UNCLASSIFIED} in a transaction of its own.</li>
 * <li>A new company customer, and a company contact person that is not a customer, is checked for being a sole trader,
 * whose owner's protection is fetched from the population register. A new company customer also gets its profile and
 * officers from LegalEntity.</li>
 * <li>The population register's status is fetched for every person that a new customer, a contact person or an officer
 * points at, and that is missing in {@code registry_person} or has {@code UNKNOWN}.</li>
 * </ul>
 * When Citizen or LegalEntity does not answer one of the last two, the message is applied anyway, with an unknown or
 * unverified protection, or without a profile, and one WARN per integration gives the message's source and the number
 * of customers and contact persons concerned. A 401 from Citizen, and every other {@code ClientProblem}, is thrown.
 * Nothing that Citizen or LegalEntity answers is logged, and no log line has a legalId or a partyId.
 * <p>
 * The only party of a {@code CUSTOMER} message is the customer whatever its roles, so the source's roles are neither
 * read nor saved. The message is ignored, with a WARN that gives the source and the message's id, when the party has
 * neither a partyId nor a legalId that can be mapped. A {@code DELETE} needs no other lookup.
 */
@Service
@Validated
public class MessageService {

	private static final Logger LOG = LoggerFactory.getLogger(MessageService.class);
	private static final Set<String> PERSON_IDENTITY_TYPES = Set.of("PERSONNUMMER", "SAMORDNINGSNUMMER");
	private static final Set<String> ORGANIZATION_IDENTITY_TYPES = Set.of("ORGANISATIONSNUMMER");
	private static final String CITIZEN_NAME = "Citizen";
	private static final String LEGAL_ENTITY_NAME = "LegalEntity";

	private final PartyRoleRepository partyRoleRepository;
	private final CustomerRepository customerRepository;
	private final RegistryPersonRepository registryPersonRepository;
	private final CitizenIntegration citizenIntegration;
	private final LegalEntityIntegration legalEntityIntegration;
	private final DeadlockRetry deadlockRetry;
	private final MessageWriter messageWriter;

	public MessageService(final PartyRoleRepository partyRoleRepository, final CustomerRepository customerRepository, final RegistryPersonRepository registryPersonRepository,
		final CitizenIntegration citizenIntegration, final LegalEntityIntegration legalEntityIntegration, final DeadlockRetry deadlockRetry,
		final MessageWriter messageWriter) {
		this.partyRoleRepository = partyRoleRepository;
		this.customerRepository = customerRepository;
		this.registryPersonRepository = registryPersonRepository;
		this.citizenIntegration = citizenIntegration;
		this.legalEntityIntegration = legalEntityIntegration;
		this.deadlockRetry = deadlockRetry;
		this.messageWriter = messageWriter;
	}

	/**
	 * Applies a message about an errand, an asset, a contract or a customer. Must not be called in a transaction.
	 *
	 * @param  source                   the source, from the queue the message came on
	 * @param  messageId                the message's {@code message-id}
	 * @param  message                  the message, which is validated
	 * @throws IllegalArgumentException if the message is about a contact setting
	 */
	public void handle(final String source, final String messageId, @Valid final ObjectMessage message) {
		final var change = ObjectChangeMapper.toObjectChange(source, messageId, RequestId.get(), message);
		final var prepared = switch (change.objectType()) {
			case ERRAND, ASSET, CONTRACT -> Optional.of(change.operation() == DELETE ? PreparedMessage.withoutParties(change) : prepareObject(change));
			case CUSTOMER -> prepareCustomer(change);
			case CONTACT_SETTING -> throw new IllegalArgumentException("MessageService applies errands, assets, contracts and customers, not " + change.objectType());
		};
		prepared.ifPresent(preparedMessage -> deadlockRetry.execute(() -> {
			messageWriter.apply(preparedMessage);
			return null;
		}));
	}

	/**
	 * Prepares a {@code CUSTOMER} message, whose only party is the customer whatever its roles. The source's roles are
	 * not read, and no role is saved.
	 *
	 * @return the message, or empty when it is ignored, since its party has neither a partyId nor a legalId that can be
	 *         mapped
	 */
	private Optional<PreparedMessage> prepareCustomer(final ObjectChange change) {
		final var customer = mapCustomerLegalId(change);
		if (customer.isEmpty()) {
			LOG.warn("The CUSTOMER message {} from {} is ignored, since its party has neither a partyId nor a legalId that can be mapped", change.messageId(),
				change.source());
			return Optional.empty();
		}
		if (change.operation() == DELETE) {
			return Optional.of(PreparedMessage.customerDelete(change, customer.get()));
		}
		return Optional.of(lookUpParties(change, new ClassifiedParties(List.of(customer.get()), List.of(), Set.of())));
	}

	/**
	 * @return the message's only party with its partyId, or empty when it has no partyId and no legalId that Citizen or
	 *         LegalEntity knows. A failure to look the legalId up is thrown, so that the message is tried again.
	 */
	private Optional<PartyChange> mapCustomerLegalId(final ObjectChange change) {
		final var party = change.parties().getFirst();
		if (party.partyId() != null) {
			return Optional.of(party);
		}
		if (party.legalId() == null) {
			return Optional.empty();
		}
		final var municipalityId = change.municipalityId();
		final var partyId = party.partyType() == PRIVATE
			? Optional.ofNullable(citizenIntegration.getPartyIds(municipalityId, List.of(party.legalId())).get(party.legalId()))
			: legalEntityIntegration.getPartyId(municipalityId, party.legalId());
		return partyId.map(party::withPartyId);
	}

	private PreparedMessage prepareObject(final ObjectChange change) {
		final var roleRows = partyRoleRepository.findByMunicipalityIdAndSource(change.municipalityId(), change.source());
		final var classifier = new PartyClassifier(change.objectType(), change.namespace(), RoleClassifications.of(roleRows));
		final var classified = classifier.classify(mapLegalIds(change, classifier));
		saveMissingRoles(change, classifier.missingRoles(change.parties()));
		return lookUpParties(change, classified);
	}

	/**
	 * @return the parties that are applied: those with a partyId, those whose legalId could be mapped, and those without
	 *         either. A party whose roles are all {@code IGNORED} is left out without its legalId being mapped.
	 */
	private List<PartyChange> mapLegalIds(final ObjectChange change, final PartyClassifier classifier) {
		final var toMap = change.parties().stream()
			.filter(party -> party.partyId() == null && party.legalId() != null)
			.filter(party -> !classifier.summarize(party.roles()).ignoredOnly())
			.collect(Collectors.toSet());
		final var personalIdentityNumbers = toMap.stream()
			.filter(party -> party.partyType() == PRIVATE)
			.map(PartyChange::legalId)
			.toList();
		// A sole trader's number is also its owner's, so the partyIds are kept per party type
		final Map<String, String> personPartyIds = personalIdentityNumbers.isEmpty() ? Map.of()
			: citizenIntegration.getPartyIds(change.municipalityId(), personalIdentityNumbers);
		final var enterprisePartyIds = new HashMap<String, String>();
		toMap.stream()
			.filter(party -> party.partyType() == ENTERPRISE)
			.map(PartyChange::legalId)
			.distinct()
			.forEach(number -> legalEntityIntegration.getPartyId(change.municipalityId(), number).ifPresent(partyId -> enterprisePartyIds.put(number, partyId)));

		final var mapped = new ArrayList<PartyChange>();
		for (final var party : change.parties()) {
			if (party.partyId() != null || party.legalId() == null) {
				mapped.add(party);
			} else if (toMap.contains(party)) {
				final var partyIds = party.partyType() == PRIVATE ? personPartyIds : enterprisePartyIds;
				Optional.ofNullable(partyIds.get(party.legalId())).ifPresentOrElse(
					partyId -> mapped.add(party.withPartyId(partyId)),
					() -> LOG.warn("A party of the object {} from {} is skipped, since its legalId is not known or has the wrong format", change.objectId(),
						change.source()));
			}
		}
		return mapped;
	}

	private void saveMissingRoles(final ObjectChange change, final List<String> missingRoles) {
		if (missingRoles.isEmpty()) {
			return;
		}
		missingRoles.forEach(role -> LOG.warn("{} has no classification of the role '{}' in party_role", change.source(), role));
		final var namespaceKey = requireNonNullElse(change.namespace(), "");
		deadlockRetry.execute(() -> {
			missingRoles.stream()
				.filter(role -> !partyRoleRepository.existsByKey(change.municipalityId(), change.source(), namespaceKey, role))
				.forEach(role -> partyRoleRepository.saveAndFlush(PartyRoleEntity.create()
					.withMunicipalityId(change.municipalityId())
					.withSource(change.source())
					.withNamespace(change.namespace())
					.withRole(role)
					.withClassification(UNCLASSIFIED)));
			return null;
		});
	}

	/**
	 * Looks up what is needed to create the new customers and to check the contact persons' protection, and the
	 * population register's status of the persons they point at.
	 */
	private PreparedMessage lookUpParties(final ObjectChange change, final ClassifiedParties classified) {
		final var municipalityId = change.municipalityId();
		final var noAnswers = new NoAnswers();
		final var partyIds = new LinkedHashSet<String>();
		classified.customers().forEach(party -> partyIds.add(party.partyId()));
		classified.contactPersons().stream().map(contact -> contact.party().partyId()).filter(Objects::nonNull).forEach(partyIds::add);
		final Map<String, CustomerEntity> existing = partyIds.isEmpty() ? Map.of()
			: customerRepository.findByMunicipalityIdAndPartyIdIn(municipalityId, partyIds).stream()
				.collect(Collectors.toMap(CustomerEntity::getPartyId, Function.identity()));

		final var registryPartyIds = new LinkedHashSet<String>();
		final var customers = new ArrayList<CustomerParty>();
		for (final var party : classified.customers()) {
			final var newCustomer = existing.containsKey(party.partyId()) ? null : newCustomer(municipalityId, party, noAnswers);
			if (newCustomer != null) {
				Optional.ofNullable(newCustomer.registryPartyId()).ifPresent(registryPartyIds::add);
				Optional.ofNullable(newCustomer.profile()).ifPresent(profile -> profile.officers().stream()
					.map(officer -> officer.protection().registryPartyId())
					.filter(Objects::nonNull)
					.forEach(registryPartyIds::add));
			}
			customers.add(new CustomerParty(party, newCustomer));
		}

		final var contactPersons = new ArrayList<ContactPerson>();
		for (final var candidate : classified.contactPersons()) {
			final var protection = contactProtection(municipalityId, candidate.party(), existing, noAnswers::contactPerson);
			Optional.ofNullable(protection.registryPartyId()).ifPresent(registryPartyIds::add);
			contactPersons.add(new ContactPerson(candidate.party(), candidate.role(), protection));
		}

		final var registryAnswers = registryAnswers(municipalityId, registryPartyIds,
			(integration, unanswered) -> noAnswers.persons(integration, unanswered, customers, contactPersons));
		noAnswers.log(change.source());
		return new PreparedMessage(change, customers, contactPersons, classified.retainablePartyIds(), registryAnswers);
	}

	private NewCustomer newCustomer(final String municipalityId, final PartyChange party, final NoAnswers noAnswers) {
		if (party.partyType() != ENTERPRISE) {
			return new NewCustomer(party.partyId(), false, null);
		}
		final var fetched = OffsetDateTime.now(systemDefault());
		final Optional<LegalEntity> legalEntity = orNoAnswer(noAnswers::customer,
			() -> ask(LEGAL_ENTITY_NAME, () -> legalEntityIntegration.getLegalEntity(municipalityId, party.partyId())));
		final var kind = party.legalId() != null ? kindOf(party.legalId()) : legalEntity.map(LegalEntity::kind).orElse(Kind.UNKNOWN);
		final var organizationNumber = party.legalId() != null ? party.legalId() : legalEntity.map(LegalEntity::organizationNumber).orElse(null);

		final NewCustomer withoutProfile = switch (kind) {
			case COMPANY -> new NewCustomer(null, false, null);
			case UNKNOWN -> new NewCustomer(null, true, null);
			case SOLE_TRADER -> ownerPartyId(municipalityId, organizationNumber, noAnswers::customer)
				.map(owner -> new NewCustomer(owner, false, null))
				.orElseGet(() -> new NewCustomer(null, true, null));
		};
		final var profile = legalEntity
			.filter(answer -> answer.profile() != null)
			.flatMap(answer -> officers(municipalityId, kind == Kind.SOLE_TRADER ? null : answer.organizationNumber(), noAnswers)
				.map(officers -> new FetchedProfile(answer.profile(), officers, fetched)));
		return new NewCustomer(withoutProfile.registryPartyId(), withoutProfile.registryPartyUnknown(), profile.orElse(null));
	}

	/**
	 * @param  organizationNumber the company's number, or null for a sole trader, which has no officers
	 * @param  noAnswers          counts the customer when Citizen or LegalEntity did not answer, and an officer whose
	 *                            owner Citizen did not answer for, when the officers are returned
	 * @return                    the officers with their numbers looked up, or empty when Citizen or LegalEntity did not
	 *                            answer, so that no profile is written
	 */
	private Optional<List<OfficerContact>> officers(final String municipalityId, final String organizationNumber, final NoAnswers noAnswers) {
		if (organizationNumber == null) {
			return Optional.of(List.of());
		}
		final var unansweredOfficers = new ArrayList<String>();
		final Optional<List<OfficerContact>> officerContacts = orNoAnswer(noAnswers::customer, () -> {
			final var officers = ask(LEGAL_ENTITY_NAME, () -> legalEntityIntegration.getOfficers(municipalityId, organizationNumber));
			final var personalIdentityNumbers = officers.stream()
				.filter(officer -> identityTypeIn(officer, PERSON_IDENTITY_TYPES) && isPersonalIdentityNumber(officer.identityCode()))
				.map(officer -> LegalIdUtil.toTwelveDigits(officer.identityCode(), LocalDate.now(systemDefault())))
				.toList();
			final var personPartyIds = ask(CITIZEN_NAME, () -> citizenIntegration.getPartyIds(municipalityId, personalIdentityNumbers));
			return Optional.of(officers.stream().map(officer -> toOfficerContact(municipalityId, officer, personPartyIds, unansweredOfficers::add)).toList());
		});
		if (officerContacts.isPresent()) {
			unansweredOfficers.forEach(noAnswers::contactPerson);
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
			final var partyId = ask(LEGAL_ENTITY_NAME, () -> legalEntityIntegration.getPartyId(municipalityId, officer.identityCode())).orElse(null);
			return new OfficerContact(officer.name(), officer.function(), partyId,
				partyId == null ? ContactProtection.unverified() : enterpriseProtection(municipalityId, partyId, officer.identityCode(), onNoAnswer));
		}
		return new OfficerContact(officer.name(), officer.function(), null, ContactProtection.unverified());
	}

	private static boolean identityTypeIn(final Officer officer, final Set<String> types) {
		return officer.identityCode() != null && officer.identityType() != null && types.contains(officer.identityType().toUpperCase(Locale.ROOT));
	}

	private ContactProtection contactProtection(final String municipalityId, final PartyChange party, final Map<String, CustomerEntity> existing,
		final Consumer<String> onNoAnswer) {
		if (party.partyId() == null) {
			return ContactProtection.unverified();
		}
		if (party.partyType() != ENTERPRISE) {
			return ContactProtection.registry(party.partyId());
		}
		final var customer = existing.get(party.partyId());
		if (customer != null && !customer.isRegistryPartyUnknown()) {
			return customer.getRegistryPartyId() != null ? ContactProtection.registry(customer.getRegistryPartyId()) : ContactProtection.company();
		}
		return enterpriseProtection(municipalityId, party.partyId(), party.legalId(), onNoAnswer);
	}

	/**
	 * Checks a company that is no customer, or whose ownership is unknown, as a new company customer.
	 *
	 * @param  organizationNumber the number from the message, or null to fetch it from LegalEntity
	 * @param  onNoAnswer         gets the integration that did not answer
	 * @return                    the owner for a sole trader, {@code NONE} for another company, and {@code UNVERIFIED}
	 *                            when it cannot be told which it is or who owns it
	 */
	private ContactProtection enterpriseProtection(final String municipalityId, final String partyId, final String organizationNumber,
		final Consumer<String> onNoAnswer) {
		var number = organizationNumber;
		if (number == null) {
			final var legalEntity = orNoAnswer(onNoAnswer, () -> ask(LEGAL_ENTITY_NAME, () -> legalEntityIntegration.getLegalEntity(municipalityId, partyId)));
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
		return orNoAnswer(onNoAnswer, () -> Optional.ofNullable(ask(CITIZEN_NAME, () -> citizenIntegration.getPartyIds(municipalityId, List.of(number))).get(number)));
	}

	/**
	 * Fetches the population register's status of the persons that are missing in {@code registry_person} or have
	 * {@code UNKNOWN}. A person that Citizen has no record for gets an answer with {@code UNKNOWN}.
	 *
	 * @param  onNoAnswer gets the integration and the persons when Citizen did not answer
	 * @return            the answers by partyId, or no answers when Citizen did not answer
	 */
	private Map<String, RegistryAnswer> registryAnswers(final String municipalityId, final Collection<String> partyIds,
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
			() -> Optional.of(ask(CITIZEN_NAME, () -> citizenIntegration.getCitizens(municipalityId, toFetch))));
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
	 * Calls Citizen or LegalEntity.
	 *
	 * @param  integration       the integration's name, for the log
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
	 * leaves the service.
	 */
	private static final class NoAnswerException extends RuntimeException {

		private static final long serialVersionUID = 1L;

		private final String integration;

		NoAnswerException(final String integration, final RuntimeException cause) {
			super(integration + " did not answer", cause, false, false);
			this.integration = integration;
		}
	}

	/**
	 * Counts, per integration, the customers and contact persons of a message that get an unknown or unverified
	 * protection, or no profile, because Citizen or LegalEntity did not answer.
	 */
	private static final class NoAnswers {

		private final Map<String, Concerned> concerned = new TreeMap<>();

		void customer(final String integration) {
			add(integration, 1, 0);
		}

		void contactPerson(final String integration) {
			add(integration, 0, 1);
		}

		/**
		 * Counts the new customers, the contact persons and the new companies' officers that point at a person whose status
		 * the integration did not answer for.
		 */
		void persons(final String integration, final Set<String> partyIds, final List<CustomerParty> customers, final List<ContactPerson> contactPersons) {
			final var newCustomers = customers.stream().map(CustomerParty::newCustomer).filter(Objects::nonNull).toList();
			final var officers = newCustomers.stream()
				.map(NewCustomer::profile)
				.filter(Objects::nonNull)
				.flatMap(profile -> profile.officers().stream())
				.filter(officer -> partyIds.contains(officer.protection().registryPartyId()))
				.count();
			add(integration,
				newCustomers.stream().filter(newCustomer -> partyIds.contains(newCustomer.registryPartyId())).count(),
				contactPersons.stream().filter(contactPerson -> partyIds.contains(contactPerson.protection().registryPartyId())).count() + officers);
		}

		private void add(final String integration, final long customers, final long contactPersons) {
			concerned.merge(integration, new Concerned(customers, contactPersons), Concerned::plus);
		}

		/**
		 * Logs one WARN per integration that did not answer, with the message's source and the numbers, and without
		 * partyIds.
		 */
		void log(final String source) {
			concerned.forEach((integration, count) -> LOG.warn("{} did not answer in a message from {}. Customers concerned: {}, contact persons concerned: {}",
				integration, source, count.customers(), count.contactPersons()));
		}

		private record Concerned(long customers, long contactPersons) {

			Concerned plus(final Concerned other) {
				return new Concerned(customers + other.customers, contactPersons + other.contactPersons);
			}
		}
	}
}
