package se.sundsvall.partyoverview.service.customer;

import jakarta.persistence.EntityManager;
import java.util.Collection;
import java.util.HashSet;
import java.util.Optional;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.service.enterprise.EnterpriseProfileService;
import se.sundsvall.partyoverview.service.model.FetchedProfile;
import se.sundsvall.partyoverview.service.model.LockKey;
import se.sundsvall.partyoverview.service.model.LogContext;
import se.sundsvall.partyoverview.service.model.NewCustomer;
import se.sundsvall.partyoverview.service.model.PreparedCustomer;
import se.sundsvall.partyoverview.service.technicallog.TechnicalLogWriter;

import static org.springframework.transaction.annotation.Propagation.MANDATORY;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.PROTECTION_CHANGED;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.service.util.CustomerUtil.CUSTOMER_NOT_FOUND;

/**
 * Locks the customer of a write over REST, such as a note, and creates it when it is missing (§3.6, §7.2).
 * <p>
 * A write that may create its customer first calls {@link RestCustomerPreparer} outside the transaction and then
 * {@link #lockOrCreate} in the transaction. A write that never creates its customer calls only {@link #lock}. Both lock
 * the customer with {@code FOR UPDATE} before anything else is read, in a transaction that {@code DeadlockRetry} runs
 * with READ COMMITTED.
 */
@Component
@Transactional(propagation = MANDATORY)
public class RestCustomerWriter {

	private final CustomerRepository customerRepository;
	private final CustomerLocker customerLocker;
	private final CustomerCreator customerCreator;
	private final RegistryNameAddressWriter registryNameAddressWriter;
	private final ProtectionService protectionService;
	private final EnterpriseProfileService enterpriseProfileService;
	private final TechnicalLogWriter technicalLogWriter;
	private final EntityManager entityManager;

	public RestCustomerWriter(final CustomerRepository customerRepository, final CustomerLocker customerLocker, final CustomerCreator customerCreator,
		final RegistryNameAddressWriter registryNameAddressWriter, final ProtectionService protectionService,
		final EnterpriseProfileService enterpriseProfileService, final TechnicalLogWriter technicalLogWriter, final EntityManager entityManager) {
		this.customerRepository = customerRepository;
		this.customerLocker = customerLocker;
		this.customerCreator = customerCreator;
		this.registryNameAddressWriter = registryNameAddressWriter;
		this.protectionService = protectionService;
		this.enterpriseProfileService = enterpriseProfileService;
		this.technicalLogWriter = technicalLogWriter;
		this.entityManager = entityManager;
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
	 * @param  prepared the customer that {@link RestCustomerPreparer#prepare} gave
	 * @param  context  the context of the write, without an object
	 * @return          the customer, locked
	 */
	public CustomerEntity lockOrCreate(final PreparedCustomer prepared, final LogContext context) {
		final var target = new LockKey(prepared.municipalityId(), prepared.partyId());
		final var keys = new HashSet<>(customerLocker.keysPointingAt(prepared.registryAnswers().keySet()));
		keys.add(target);
		final var missing = new AtomicBoolean();
		final var locked = customerLocker.lock(keys, key -> {
			if (!key.equals(target)) {
				return Optional.empty();
			}
			missing.set(true);
			return Optional.of(create(prepared, context));
		});
		final var customer = locked.get(target);
		final var created = missing.get();

		writePersons(prepared, customer, created);
		if (created) {
			profileOf(prepared).ifPresent(profile -> enterpriseProfileService.write(customer, profile));
		}
		entityManager.flush();
		if (created || !prepared.registryAnswers().isEmpty()) {
			recalculateProtection(locked.values(), customer, created, context);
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
	public CustomerEntity lock(final String municipalityId, final String partyId) {
		return customerRepository.findForUpdateByMunicipalityIdAndPartyId(municipalityId, partyId)
			.orElseThrow(() -> Problem.notFound(CUSTOMER_NOT_FOUND));
	}

	private CustomerEntity create(final PreparedCustomer prepared, final LogContext context) {
		final var customer = customerCreator.create(new LockKey(prepared.municipalityId(), prepared.partyId()), prepared.partyType(), prepared.newCustomer(), context);
		if (prepared.party() != null) {
			registryNameAddressWriter.writeNew(customer, prepared.party());
		}
		return customer;
	}

	/**
	 * Writes Citizen's answers, and gives the persons that a created customer and its officers point at a row, in
	 * partyId order after all the customers.
	 */
	private void writePersons(final PreparedCustomer prepared, final CustomerEntity customer, final boolean created) {
		final var partyIds = new TreeSet<>(prepared.registryAnswers().keySet());
		if (created) {
			Optional.ofNullable(customer.getRegistryPartyId()).ifPresent(partyIds::add);
			profileOf(prepared).map(FetchedProfile::officerRegistryPartyIds).ifPresent(partyIds::addAll);
		}
		partyIds.forEach(partyId -> protectionService.writePerson(partyId, prepared.municipalityId(), prepared.registryAnswers().get(partyId)));
	}

	private static Optional<FetchedProfile> profileOf(final PreparedCustomer prepared) {
		return Optional.ofNullable(prepared.newCustomer()).map(NewCustomer::profile);
	}

	/**
	 * A changed level is logged, and so is a new customer's first level unless it is {@code NONE}. A customer that the
	 * write is not about gets a row without the caller.
	 */
	private void recalculateProtection(final Collection<CustomerEntity> locked, final CustomerEntity customer, final boolean created, final LogContext context) {
		for (final var lockedCustomer : locked) {
			final var isTarget = lockedCustomer == customer;
			final var changed = protectionService.recalculate(lockedCustomer);
			if (isTarget && created ? customer.getProtectionLevel() != NONE : changed) {
				technicalLogWriter.log(isTarget ? context : context.withoutObject(), lockedCustomer, PROTECTION_CHANGED);
			}
		}
	}
}
