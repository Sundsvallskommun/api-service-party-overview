package se.sundsvall.partyoverview.service.enterprise;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.partyoverview.integration.db.ContactRepository;
import se.sundsvall.partyoverview.integration.db.EnterpriseProceedingRepository;
import se.sundsvall.partyoverview.integration.db.EnterpriseProfileRepository;
import se.sundsvall.partyoverview.integration.db.EnterpriseWorkplaceAddressRepository;
import se.sundsvall.partyoverview.integration.db.EnterpriseWorkplaceRepository;
import se.sundsvall.partyoverview.integration.db.EnterpriseWorkplaceSniCodeRepository;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ContactEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseProceedingEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseProfileEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceSniCodeEntity;
import se.sundsvall.partyoverview.integration.legalentity.model.EnterpriseProfile;
import se.sundsvall.partyoverview.integration.legalentity.model.Proceeding;
import se.sundsvall.partyoverview.integration.legalentity.model.SniCode;
import se.sundsvall.partyoverview.integration.legalentity.model.Workplace;
import se.sundsvall.partyoverview.service.model.FetchedProfile;
import se.sundsvall.partyoverview.service.model.OfficerContact;
import tools.jackson.databind.json.JsonMapper;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.springframework.transaction.annotation.Propagation.MANDATORY;
import static se.sundsvall.partyoverview.integration.db.model.ContactSource.LEGAL_ENTITY;
import static se.sundsvall.partyoverview.integration.db.model.ContactType.CONTACT_PERSON;
import static se.sundsvall.partyoverview.service.util.ColumnValueUtil.fit;
import static se.sundsvall.partyoverview.service.util.ColumnValueUtil.fitBytes;

/**
 * Writes companies' profiles from LegalEntity, with their workplaces, proceedings and officers.
 * <p>
 * A profile is written under the customer's lock, and only when its call to LegalEntity started later than the call of
 * the stored profile, so that of two calls that write in reverse order, the one that started last wins. A profile whose
 * content is unchanged only moves {@code fetched} forward. Otherwise the profile is replaced as a whole: its workplaces
 * and proceedings are deleted and written again, and so are the company's officers, its contact rows with the source
 * {@code LEGAL_ENTITY}.
 * <p>
 * The values are trimmed, an empty or blank value becomes null, and a value that is longer than its column is
 * shortened, e.g. an officer's functions in {@code contact.role}. Nothing from the profile is logged.
 */
@Service
@Transactional(propagation = MANDATORY)
public class EnterpriseProfileService {

	private static final int TEXT_MAX_BYTES = 65_535;
	private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

	private final EnterpriseProfileRepository enterpriseProfileRepository;
	private final EnterpriseWorkplaceRepository enterpriseWorkplaceRepository;
	private final EnterpriseWorkplaceAddressRepository enterpriseWorkplaceAddressRepository;
	private final EnterpriseWorkplaceSniCodeRepository enterpriseWorkplaceSniCodeRepository;
	private final EnterpriseProceedingRepository enterpriseProceedingRepository;
	private final ContactRepository contactRepository;

	public EnterpriseProfileService(final EnterpriseProfileRepository enterpriseProfileRepository, final EnterpriseWorkplaceRepository enterpriseWorkplaceRepository,
		final EnterpriseWorkplaceAddressRepository enterpriseWorkplaceAddressRepository, final EnterpriseWorkplaceSniCodeRepository enterpriseWorkplaceSniCodeRepository,
		final EnterpriseProceedingRepository enterpriseProceedingRepository, final ContactRepository contactRepository) {
		this.enterpriseProfileRepository = enterpriseProfileRepository;
		this.enterpriseWorkplaceRepository = enterpriseWorkplaceRepository;
		this.enterpriseWorkplaceAddressRepository = enterpriseWorkplaceAddressRepository;
		this.enterpriseWorkplaceSniCodeRepository = enterpriseWorkplaceSniCodeRepository;
		this.enterpriseProceedingRepository = enterpriseProceedingRepository;
		this.contactRepository = contactRepository;
	}

	/**
	 * Writes the company's profile, unless the stored profile was fetched at the same time or later. Must be called in a
	 * transaction that has locked the customer.
	 *
	 * @param customer       the company, locked
	 * @param fetchedProfile the profile, with its officers and when it was fetched
	 */
	public void write(final CustomerEntity customer, final FetchedProfile fetchedProfile) {
		final var fetched = fetchedProfile.fetched();
		final var stored = enterpriseProfileRepository.findById(customer.getId());
		if (stored.isPresent() && !fetched.isAfter(stored.get().getFetched())) {
			return;
		}

		final var profile = normalize(fetchedProfile.profile());
		final var officers = fetchedProfile.officers().stream().map(EnterpriseProfileService::normalize).toList();
		final var contentHash = contentHash(profile, officers);
		if (stored.isPresent() && contentHash.equals(stored.get().getContentHash())) {
			stored.get().setFetched(fetched);
			return;
		}

		final EnterpriseProfileEntity entity;
		if (stored.isPresent()) {
			entity = stored.get();
			enterpriseWorkplaceRepository.deleteAllByCustomerId(customer.getId());
			enterpriseProceedingRepository.deleteAllByCustomerId(customer.getId());
			contactRepository.deleteAllByCustomerIdAndSourceWithoutEngagement(customer.getId(), LEGAL_ENTITY);
			fill(entity, profile, fetched, contentHash);
		} else {
			entity = enterpriseProfileRepository.save(fill(EnterpriseProfileEntity.create().withCustomer(customer), profile, fetched, contentHash));
		}
		writeChildren(entity, profile);
		contactRepository.saveAll(officers.stream().map(officer -> toContact(customer, officer)).toList());
	}

	private void writeChildren(final EnterpriseProfileEntity entity, final EnterpriseProfile profile) {
		enterpriseProceedingRepository.saveAll(profile.proceedings().stream()
			.map(proceeding -> EnterpriseProceedingEntity.create()
				.withProfile(entity)
				.withCode(proceeding.code())
				.withName(proceeding.name())
				.withStarted(proceeding.started()))
			.toList());

		final var workplaces = new ArrayList<EnterpriseWorkplaceEntity>();
		final var addresses = new ArrayList<EnterpriseWorkplaceAddressEntity>();
		final var sniCodes = new ArrayList<EnterpriseWorkplaceSniCodeEntity>();
		for (var index = 0; index < profile.workplaces().size(); index++) {
			final var workplace = profile.workplaces().get(index);
			final var workplaceEntity = EnterpriseWorkplaceEntity.create()
				.withProfile(entity)
				.withOrdinal(index + 1)
				.withCfarNumber(workplace.cfarNumber())
				.withName(workplace.name())
				.withMainWorkplace(workplace.mainWorkplace())
				.withEmployeeSizeCode(workplace.employeeSizeCode())
				.withEmployeeSizeName(workplace.employeeSizeName())
				.withPhoneNumber(workplace.phoneNumber());
			workplaces.add(workplaceEntity);
			workplace.addresses().forEach(address -> addresses.add(EnterpriseWorkplaceAddressEntity.create()
				.withWorkplace(workplaceEntity)
				.withAddress(address)));
			for (var codeIndex = 0; codeIndex < workplace.sniCodes().size(); codeIndex++) {
				final var sniCode = workplace.sniCodes().get(codeIndex);
				sniCodes.add(EnterpriseWorkplaceSniCodeEntity.create()
					.withWorkplace(workplaceEntity)
					.withOrdinal(codeIndex + 1)
					.withSniCode(sniCode.code())
					.withName(sniCode.name()));
			}
		}
		enterpriseWorkplaceRepository.saveAll(workplaces);
		enterpriseWorkplaceAddressRepository.saveAll(addresses);
		enterpriseWorkplaceSniCodeRepository.saveAll(sniCodes);
	}

	private static EnterpriseProfileEntity fill(final EnterpriseProfileEntity entity, final EnterpriseProfile profile, final OffsetDateTime fetched,
		final String contentHash) {
		return entity
			.withLegalFormCode(profile.legalFormCode())
			.withLegalFormName(profile.legalFormName())
			.withCompanyForm(profile.companyForm())
			.withRegisteredOfficeMunicipalityCode(profile.registeredOfficeMunicipalityCode())
			.withRegisteredOfficeMunicipalityName(profile.registeredOfficeMunicipalityName())
			.withRegistered(profile.registered())
			.withDeregistered(profile.deregistered())
			.withDeregistrationReasonCode(profile.deregistrationReasonCode())
			.withDeregistrationReasonName(profile.deregistrationReasonName())
			.withEmployeeSizeCode(profile.employeeSizeCode())
			.withEmployeeSizeName(profile.employeeSizeName())
			.withRevenueSizeCode(profile.revenueSizeCode())
			.withRevenueSizeName(profile.revenueSizeName())
			.withRevenueYear(profile.revenueYear())
			.withWorkplaceCount(profile.workplaceCount())
			.withBusinessDescription(profile.businessDescription())
			.withEmail(profile.email())
			.withPhoneNumber(profile.phoneNumber())
			.withFetched(fetched)
			.withContentHash(contentHash);
	}

	private static ContactEntity toContact(final CustomerEntity customer, final OfficerContact officer) {
		return ContactEntity.create()
			.withCustomer(customer)
			.withSource(LEGAL_ENTITY)
			.withContactType(CONTACT_PERSON)
			.withName(officer.name())
			.withRole(officer.function())
			.withPartyId(officer.partyId())
			.withRegistryPartyId(officer.protection().registryPartyId())
			.withFallbackProtection(officer.protection().fallbackProtection());
	}

	/**
	 * @return the profile with every value fitted to its column
	 */
	private static EnterpriseProfile normalize(final EnterpriseProfile profile) {
		return new EnterpriseProfile(
			fit(profile.legalFormCode(), 8),
			fit(profile.legalFormName(), 255),
			fit(profile.companyForm(), 64),
			fit(profile.registeredOfficeMunicipalityCode(), 8),
			fit(profile.registeredOfficeMunicipalityName(), 255),
			profile.registered(),
			profile.deregistered(),
			fit(profile.deregistrationReasonCode(), 32),
			fit(profile.deregistrationReasonName(), 255),
			fit(profile.employeeSizeCode(), 8),
			fit(profile.employeeSizeName(), 64),
			fit(profile.revenueSizeCode(), 8),
			fit(profile.revenueSizeName(), 64),
			profile.revenueYear(),
			profile.workplaceCount(),
			fitBytes(profile.businessDescription(), TEXT_MAX_BYTES),
			fit(profile.email(), 255),
			fit(profile.phoneNumber(), 255),
			profile.proceedings().stream().map(proceeding -> new Proceeding(fit(proceeding.code(), 32), fit(proceeding.name(), 255), proceeding.started())).toList(),
			profile.workplaces().stream().map(EnterpriseProfileService::normalize).toList());
	}

	private static Workplace normalize(final Workplace workplace) {
		return new Workplace(
			fit(workplace.cfarNumber(), 16),
			fit(workplace.name(), 255),
			workplace.mainWorkplace(),
			workplace.addresses().stream().map(EnterpriseProfileService::normalize).toList(),
			fit(workplace.phoneNumber(), 255),
			fit(workplace.employeeSizeCode(), 8),
			fit(workplace.employeeSizeName(), 64),
			workplace.sniCodes().stream().map(sniCode -> new SniCode(fit(sniCode.code(), 16), fit(sniCode.name(), 255))).toList());
	}

	private static AddressEmbeddable normalize(final AddressEmbeddable address) {
		return AddressEmbeddable.create()
			.withAddressType(address.getAddressType())
			.withCareOf(fit(address.getCareOf(), 255))
			.withStreet(fit(address.getStreet(), 255))
			.withPostalCode(fit(address.getPostalCode(), 16))
			.withCity(fit(address.getCity(), 255))
			.withCountry(fit(address.getCountry(), 255));
	}

	private static OfficerContact normalize(final OfficerContact officer) {
		return new OfficerContact(fit(officer.name(), 255), fit(officer.function(), 64), officer.partyId(), officer.protection());
	}

	/**
	 * @return the SHA-256 of the profile and its officers, in hex, which changes when a stored value changes
	 */
	static String contentHash(final EnterpriseProfile profile, final List<OfficerContact> officers) {
		try {
			final var digest = MessageDigest.getInstance("SHA-256");
			digest.update(JSON_MAPPER.writeValueAsString(new Content(profile, officers)).getBytes(UTF_8));
			return HexFormat.of().formatHex(digest.digest());
		} catch (final NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is not available", e);
		}
	}

	private record Content(EnterpriseProfile profile, List<OfficerContact> officers) {
	}
}
