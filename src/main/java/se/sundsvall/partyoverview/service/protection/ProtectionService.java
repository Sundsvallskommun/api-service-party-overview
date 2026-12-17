package se.sundsvall.partyoverview.service.protection;

import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.partyoverview.integration.db.CustomerAssertedProtectionRepository;
import se.sundsvall.partyoverview.integration.db.CustomerAssertedProtectionRepository.AssertedProtection;
import se.sundsvall.partyoverview.integration.db.EngagementRepository;
import se.sundsvall.partyoverview.integration.db.EngagementRepository.PartyProtection;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.integration.db.model.RegistryPersonEntity;
import se.sundsvall.partyoverview.service.model.RegistryAnswer;
import se.sundsvall.partyoverview.service.util.ColumnValueUtil;

import static org.springframework.transaction.annotation.Propagation.MANDATORY;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;

/**
 * Calculates customers' protection levels and writes the population register's status of persons in
 * {@code registry_person}.
 * <p>
 * A customer's effective level is the highest of the population register's level, the protection that sources state in
 * {@code CUSTOMER} messages and the protection that sources state in the customer's engagements. The population
 * register's level is the level in the row of the person the customer points at, {@code UNKNOWN} when that row is
 * missing or when it could not be told whether a company is a sole trader or who owns it, and {@code NONE} for another
 * company. A source's {@code SECRECY_MARKING} or {@code PROTECTED_REGISTRATION} goes before {@code UNKNOWN}, but a
 * source without protection does not change it.
 * <p>
 * Every method must be called in a transaction, which has locked the customers concerned with {@code FOR UPDATE} before
 * any person's row.
 */
@Service
@Transactional(propagation = MANDATORY)
public class ProtectionService {

	private static final Logger LOG = LoggerFactory.getLogger(ProtectionService.class);
	private static final int FLAG_MAX_LENGTH = 32;

	private final RegistryPersonRepository registryPersonRepository;
	private final CustomerAssertedProtectionRepository customerAssertedProtectionRepository;
	private final EngagementRepository engagementRepository;

	public ProtectionService(final RegistryPersonRepository registryPersonRepository, final CustomerAssertedProtectionRepository customerAssertedProtectionRepository,
		final EngagementRepository engagementRepository) {
		this.registryPersonRepository = registryPersonRepository;
		this.customerAssertedProtectionRepository = customerAssertedProtectionRepository;
		this.engagementRepository = engagementRepository;
	}

	/**
	 * Calculates the customer's level and stores it on the customer.
	 *
	 * @param  customer the customer, locked
	 * @return          true if the level changed
	 */
	public boolean recalculate(final CustomerEntity customer) {
		final var sourceLevels = Stream.concat(
			customerAssertedProtectionRepository.findProtectionsByCustomerId(customer.getId()).stream().map(AssertedProtection::getProtection),
			engagementRepository.findDistinctPartyProtectionsByCustomerIdAndPartyProtectionNotNull(customer.getId()).stream().map(PartyProtection::getPartyProtection))
			.toList();
		final var level = effectiveLevel(registryLevel(customer), sourceLevels);
		if (level == customer.getProtectionLevel()) {
			return false;
		}
		customer.setProtectionLevel(level);
		return true;
	}

	/**
	 * @param  registryLevel the population register's level
	 * @param  sourceLevels  the levels that the sources state
	 * @return               the highest of them
	 */
	static ProtectionLevel effectiveLevel(final ProtectionLevel registryLevel, final Collection<ProtectionLevel> sourceLevels) {
		return ProtectionLevel.highest(Stream.concat(Stream.of(registryLevel), sourceLevels.stream())).orElse(NONE);
	}

	private ProtectionLevel registryLevel(final CustomerEntity customer) {
		if (customer.isRegistryPartyUnknown()) {
			return UNKNOWN;
		}
		return Optional.ofNullable(customer.getRegistryPartyId())
			.map(partyId -> registryPersonRepository.findByPartyId(partyId).map(RegistryPersonEntity::getProtection).orElse(UNKNOWN))
			.orElse(NONE);
	}

	/**
	 * Writes the population register's status of a person in the person's row, which is locked, or created when it is
	 * missing. A missing row is created with the answer, or with {@code UNKNOWN} without one. An existing row only takes
	 * an answer whose call started later than the call of the stored answer, so that an older answer that arrives after a
	 * newer one changes nothing. A flag that is longer than its column is shortened, and logged with its length.
	 *
	 * @param  partyId        the person's partyId
	 * @param  municipalityId the municipality that Citizen is called with for the person, used when the row is created
	 * @param  answer         Citizen's answer, or null when Citizen did not answer
	 * @return                true if the row was created or took the answer, and false if the row exists and there was no
	 *                        answer or a later call's answer is stored
	 */
	public boolean writePerson(final String partyId, final String municipalityId, final RegistryAnswer answer) {
		final var existing = registryPersonRepository.findForUpdateByPartyId(partyId);
		if (existing.isEmpty()) {
			final var person = RegistryPersonEntity.create()
				.withPartyId(partyId)
				.withMunicipalityId(municipalityId)
				.withProtection(UNKNOWN);
			if (answer != null) {
				apply(person, answer);
			}
			registryPersonRepository.saveAndFlush(person);
			return true;
		}
		final var person = existing.get();
		if (answer != null && (person.getChecked() == null || answer.checked().isAfter(person.getChecked()))) {
			apply(person, answer);
			return true;
		}
		return false;
	}

	private static void apply(final RegistryPersonEntity person, final RegistryAnswer answer) {
		person.setProtection(answer.protection());
		person.setClassified(shortenFlag("classified", answer.classified()));
		person.setProtectedNr(shortenFlag("protectedNR", answer.protectedNr()));
		person.setChecked(answer.checked());
	}

	private static String shortenFlag(final String flag, final String value) {
		final var shortened = ColumnValueUtil.shorten(value, FLAG_MAX_LENGTH);
		if (!Objects.equals(shortened, value)) {
			LOG.warn("Citizen's {} has {} characters and is shortened to {}", flag, value.codePointCount(0, value.length()), FLAG_MAX_LENGTH);
		}
		return shortened;
	}
}
