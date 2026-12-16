package se.sundsvall.partyoverview.service;

import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.CustomerAddressRepository;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ContactSource;
import se.sundsvall.partyoverview.integration.db.model.CustomerAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.service.enterprise.EnterpriseProfileService;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.model.NewCustomer;
import se.sundsvall.partyoverview.service.model.PreparedCustomer;
import se.sundsvall.partyoverview.service.model.RegistryAnswer;
import se.sundsvall.partyoverview.service.model.ResolvedParty;
import se.sundsvall.partyoverview.service.model.ResolvedParty.EnterpriseParty;
import se.sundsvall.partyoverview.service.model.ResolvedParty.PrivateParty;
import se.sundsvall.partyoverview.service.protection.ProtectionService;
import se.sundsvall.partyoverview.service.util.ColumnValueUtil;

import static java.time.ZoneId.systemDefault;
import static java.util.Comparator.comparing;
import static org.springframework.transaction.annotation.Propagation.MANDATORY;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.CUSTOMER_CREATED;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.PROTECTION_CHANGED;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.PRIVATE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;
import static se.sundsvall.partyoverview.service.CustomerService.CUSTOMER_NOT_FOUND;
import static se.sundsvall.partyoverview.service.util.ColumnValueUtil.fit;

/**
 * Creates, locks and deletes the customer of a write over REST, such as a note (§3.6, §7.2).
 * <p>
 * A write that may create its customer first calls {@link #prepare} outside the transaction, which decides the party
 * type of an unknown partyId with Citizen and LegalEntity, and then {@link #lockOrCreate} in the transaction. A write
 * that never creates its customer calls only {@link #lock}. Both lock the customer with {@code FOR UPDATE} before
 * anything else is read, in a transaction that {@code DeadlockRetry} runs with READ COMMITTED.
 */
@Component
public class RestCustomerWriter {

	private static final Logger LOG = LoggerFactory.getLogger(RestCustomerWriter.class);
	private static final String PARTY_NOT_FOUND = "Neither Citizen nor LegalEntity knows the party";
	private static final int NAME_MAX_LENGTH = 255;
	private static final Comparator<LockKey> LOCK_ORDER = comparing(LockKey::partyId).thenComparing(LockKey::municipalityId);

	private final CustomerRepository customerRepository;
	private final CustomerAddressRepository customerAddressRepository;
	private final ContactRepository contactRepository;
	private final PartyResolver partyResolver;
	private final PartyLookup partyLookup;
	private final ProtectionService protectionService;
	private final EnterpriseProfileService enterpriseProfileService;
	private final CustomerDeletion customerDeletion;
	private final TechnicalLogService technicalLogService;
	private final EntityManager entityManager;

	public RestCustomerWriter(final CustomerRepository customerRepository, final CustomerAddressRepository customerAddressRepository,
		final ContactRepository contactRepository, final PartyResolver partyResolver, final PartyLookup partyLookup, final ProtectionService protectionService,
		final EnterpriseProfileService enterpriseProfileService, final CustomerDeletion customerDeletion, final TechnicalLogService technicalLogService,
		final EntityManager entityManager) {
		this.customerRepository = customerRepository;
		this.customerAddressRepository = customerAddressRepository;
		this.contactRepository = contactRepository;
		this.partyResolver = partyResolver;
		this.partyLookup = partyLookup;
		this.protectionService = protectionService;
		this.enterpriseProfileService = enterpriseProfileService;
		this.customerDeletion = customerDeletion;
		this.technicalLogService = technicalLogService;
		this.entityManager = entityManager;
	}

	/**
	 * Looks up what is needed to create the customer when it does not exist. Is not to be called in a transaction, since
	 * it calls Citizen and LegalEntity:
	 * <ul>
	 * <li>A person that Citizen knows is {@code PRIVATE}, with Citizen's name, address and status.</li>
	 * <li>A company that only LegalEntity knows is {@code ENTERPRISE}, with LegalEntity's name, addresses and profile.
	 * A sole trader's owner is looked up and gets the population register's status. When the owner or the officers
	 * cannot be looked up, since Citizen or LegalEntity did not answer, the customer is still created, with an unknown
	 * owner or without a profile, and the integration is logged on WARN without partyIds.</li>
	 * </ul>
	 *
	 * @param  municipalityId   the municipality
	 * @param  partyId          the customer's partyId
	 * @return                  the customer to lock or create
	 * @throws ThrowableProblem 404 when neither Citizen nor LegalEntity knows the partyId, 503 when either does not
	 *                          answer while the party type is decided, and 502 when it refuses the call
	 */
	public PreparedCustomer prepare(final String municipalityId, final String partyId) {
		final var existing = customerRepository.findByMunicipalityIdAndPartyId(municipalityId, partyId);
		if (existing.isPresent()) {
			return PreparedCustomer.existing(municipalityId, partyId, existing.get().getPartyType());
		}
		final var fetched = OffsetDateTime.now(systemDefault());
		final var party = partyResolver.resolve(municipalityId, partyId).orElseThrow(() -> Problem.notFound(PARTY_NOT_FOUND));
		return switch (party) {
			case final PrivateParty person -> new PreparedCustomer(municipalityId, partyId, PRIVATE, party, new NewCustomer(partyId, false, null),
				Map.of(partyId, RegistryAnswer.of(person.citizen(), fetched)));
			case final EnterpriseParty company -> prepareEnterprise(municipalityId, partyId, company, fetched);
		};
	}

	private PreparedCustomer prepareEnterprise(final String municipalityId, final String partyId, final EnterpriseParty company, final OffsetDateTime fetched) {
		final var noAnswers = new NoAnswers();
		final var newCustomer = partyLookup.newEnterprise(municipalityId, null, Optional.of(company.legalEntity()), fetched, noAnswers::customer,
			noAnswers::officer);
		final var personPartyIds = new TreeSet<String>();
		Optional.ofNullable(newCustomer.registryPartyId()).ifPresent(personPartyIds::add);
		final var officerPartyIds = officerPartyIds(newCustomer);
		personPartyIds.addAll(officerPartyIds);
		final var registryAnswers = partyLookup.registryAnswers(municipalityId, personPartyIds, (integration, unanswered) -> {
			if (unanswered.contains(newCustomer.registryPartyId())) {
				noAnswers.customer(integration);
			}
			officerPartyIds.stream().filter(unanswered::contains).forEach(_ -> noAnswers.officer(integration));
		});
		noAnswers.log();
		return new PreparedCustomer(municipalityId, partyId, company.partyType(), company, newCustomer, registryAnswers);
	}

	/**
	 * @return the partyIds of the persons that the new company's officers point at
	 */
	private static List<String> officerPartyIds(final NewCustomer newCustomer) {
		return Optional.ofNullable(newCustomer.profile()).stream()
			.flatMap(profile -> profile.officers().stream())
			.map(officer -> officer.protection().registryPartyId())
			.filter(Objects::nonNull)
			.toList();
	}

	/**
	 * Locks the customer, or creates it when it is missing, together with the customers that point at a person that
	 * Citizen answered for, in partyId order. Citizen's answers are written in {@code registry_person}, and the level of
	 * each locked customer is calculated again.
	 * <ul>
	 * <li>A new customer gets the name, addresses and profile that were looked up, and {@code CUSTOMER_CREATED}, and
	 * {@code PROTECTION_CHANGED} when its first level is not {@code NONE}.</li>
	 * <li>A customer that a message created after the write was prepared keeps its data, but its level is calculated
	 * again with Citizen's answer.</li>
	 * <li>A customer that existed when the write was prepared, but was deleted since, is created without answers. A
	 * private customer points at its person, whose row is created with {@code UNKNOWN} when it is missing, and a company
	 * gets {@code registry_party_unknown}. The nightly check fills in the rest.</li>
	 * <li>Another customer whose level changes gets {@code PROTECTION_CHANGED} without the caller.</li>
	 * </ul>
	 *
	 * @param  prepared the customer that {@link #prepare} gave
	 * @param  context  the context of the write, without an object
	 * @return          the customer, locked
	 */
	@Transactional(propagation = MANDATORY)
	public CustomerEntity lockOrCreate(final PreparedCustomer prepared, final LogContext context) {
		final var target = new LockKey(prepared.municipalityId(), prepared.partyId());
		final var keys = new TreeSet<>(LOCK_ORDER);
		keys.add(target);
		if (!prepared.registryAnswers().isEmpty()) {
			customerRepository.findKeysByRegistryPartyIdIn(prepared.registryAnswers().keySet())
				.forEach(key -> keys.add(new LockKey(key.getMunicipalityId(), key.getPartyId())));
		}

		final var locked = new ArrayList<CustomerEntity>();
		CustomerEntity customer = null;
		var created = false;
		for (final var key : keys) {
			final var found = customerRepository.findForUpdateByMunicipalityIdAndPartyId(key.municipalityId(), key.partyId());
			if (key.equals(target)) {
				created = found.isEmpty();
				customer = found.orElseGet(() -> create(prepared, context));
				locked.add(customer);
			} else {
				found.ifPresent(locked::add);
			}
		}

		final var newCustomer = created ? prepared.newCustomer() : null;
		writePersons(prepared, created ? customer : null, newCustomer);
		if (newCustomer != null && newCustomer.profile() != null) {
			enterpriseProfileService.write(customer, newCustomer.profile());
		}
		entityManager.flush();
		if (created || !prepared.registryAnswers().isEmpty()) {
			recalculateProtection(locked, customer, created, context);
		}
		return customer;
	}

	/**
	 * Locks the customer of a write that never creates it, such as a change of a note.
	 *
	 * @param  municipalityId   the municipality
	 * @param  partyId          the customer's partyId
	 * @return                  the customer, locked
	 * @throws ThrowableProblem 404 when the customer does not exist, so that a deleted customer is not created again
	 */
	@Transactional(propagation = MANDATORY)
	public CustomerEntity lock(final String municipalityId, final String partyId) {
		return customerRepository.findForUpdateByMunicipalityIdAndPartyId(municipalityId, partyId)
			.orElseThrow(() -> Problem.notFound(CUSTOMER_NOT_FOUND));
	}

	/**
	 * Deletes the customer when the write has left it with nothing that keeps it (§3.6), and the person's contact rows
	 * from the sources' objects at other customers in the municipality. The rows of the officers from LegalEntity and of
	 * the contact persons from REST are kept. Is to be called last in the transaction, since the persistence context is
	 * cleared when the customer is deleted.
	 *
	 * @param customer the customer, locked
	 * @param context  the context of the write, without an object
	 */
	@Transactional(propagation = MANDATORY)
	public void deleteIfUnused(final CustomerEntity customer, final LogContext context) {
		if (!customerDeletion.isUnused(customer)) {
			return;
		}
		customerDeletion.removeContactRows(context, customer.getMunicipalityId(), contactRepository
			.findRowsByPartyIdAndCustomerMunicipalityIdAndCustomerPartyIdNotAndSourceNotIn(customer.getPartyId(), customer.getMunicipalityId(),
				customer.getPartyId(), ContactSource.ALL));
		customerDeletion.delete(context, List.of(customer));
	}

	private CustomerEntity create(final PreparedCustomer prepared, final LogContext context) {
		final var customer = CustomerEntity.create()
			.withMunicipalityId(prepared.municipalityId())
			.withPartyId(prepared.partyId())
			.withPartyType(prepared.partyType())
			.withProtectionLevel(UNKNOWN);
		final var newCustomer = prepared.newCustomer();
		if (newCustomer != null) {
			customer.withRegistryPartyId(newCustomer.registryPartyId()).withRegistryPartyUnknown(newCustomer.registryPartyUnknown());
		} else if (prepared.partyType() == PRIVATE) {
			customer.withRegistryPartyId(prepared.partyId());
		} else {
			customer.withRegistryPartyUnknown(true);
		}
		final var party = prepared.party();
		if (party != null) {
			customer.withName(fit(nameOf(party), NAME_MAX_LENGTH)).withNameAddressSourceModified(OffsetDateTime.now(systemDefault()));
		}
		customerRepository.saveAndFlush(customer);
		if (party != null) {
			customerAddressRepository.saveAll(addressesOf(party).stream()
				.map(address -> CustomerAddressEntity.create().withCustomer(customer).withAddress(ColumnValueUtil.fitAddress(address)))
				.toList());
		}
		technicalLogService.log(context, customer, CUSTOMER_CREATED);
		return customer;
	}

	private static String nameOf(final ResolvedParty party) {
		return switch (party) {
			case final PrivateParty person -> person.citizen().name();
			case final EnterpriseParty company -> company.legalEntity().name();
		};
	}

	private static List<AddressEmbeddable> addressesOf(final ResolvedParty party) {
		return switch (party) {
			case final PrivateParty person -> person.citizen().addresses();
			case final EnterpriseParty company -> company.legalEntity().addresses();
		};
	}

	/**
	 * Writes Citizen's answers, and gives the persons that a created customer and its officers point at a row, in
	 * partyId order after all the customers.
	 *
	 * @param created     the customer when this write created it, otherwise null
	 * @param newCustomer how the customer was created with the answers, or null
	 */
	private void writePersons(final PreparedCustomer prepared, final CustomerEntity created, final NewCustomer newCustomer) {
		final Set<String> partyIds = new TreeSet<>(prepared.registryAnswers().keySet());
		Optional.ofNullable(created).map(CustomerEntity::getRegistryPartyId).ifPresent(partyIds::add);
		Optional.ofNullable(newCustomer).ifPresent(customer -> partyIds.addAll(officerPartyIds(customer)));
		partyIds.forEach(partyId -> protectionService.writePerson(partyId, prepared.municipalityId(), prepared.registryAnswers().get(partyId)));
	}

	/**
	 * A changed level is logged, and so is a new customer's first level unless it is {@code NONE}. A customer that the
	 * write is not about gets a row without the caller.
	 */
	private void recalculateProtection(final List<CustomerEntity> locked, final CustomerEntity customer, final boolean created, final LogContext context) {
		for (final var lockedCustomer : locked) {
			final var changed = protectionService.recalculate(lockedCustomer);
			if (lockedCustomer != customer) {
				if (changed) {
					technicalLogService.log(context.withoutObject(), lockedCustomer, PROTECTION_CHANGED);
				}
			} else if (created ? lockedCustomer.getProtectionLevel() != NONE : changed) {
				technicalLogService.log(context, lockedCustomer, PROTECTION_CHANGED);
			}
		}
	}

	/**
	 * Counts, per integration, whether a new company customer gets an unknown owner or no profile, and how many of its
	 * officers get an unverified protection, because Citizen or LegalEntity did not answer.
	 */
	private static final class NoAnswers {

		private final Map<String, Concerned> concerned = new TreeMap<>();

		void customer(final String integration) {
			concerned.merge(integration, new Concerned(1, 0), (counted, _) -> new Concerned(1, counted.officers()));
		}

		void officer(final String integration) {
			concerned.merge(integration, new Concerned(0, 1), (counted, _) -> new Concerned(counted.customers(), counted.officers() + 1));
		}

		/**
		 * Logs one WARN per integration that did not answer, without partyIds.
		 */
		void log() {
			concerned.forEach((integration, count) -> LOG.warn("{} did not answer while a new company customer was looked up over REST. "
				+ "Customers concerned: {}, officers concerned: {}", integration, count.customers(), count.officers()));
		}

		/**
		 * @param customers 1 when the new customer is concerned, since the write has one customer, otherwise 0
		 * @param officers  the number of officers concerned
		 */
		private record Concerned(long customers, long officers) {
		}
	}

	/**
	 * A customer to lock, by municipality and partyId.
	 */
	private record LockKey(String municipalityId, String partyId) {
	}
}
