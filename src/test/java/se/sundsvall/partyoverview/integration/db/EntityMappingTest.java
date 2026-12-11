package se.sundsvall.partyoverview.integration.db;

import jakarta.persistence.EntityManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import javax.sql.rowset.serial.SerialBlob;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;
import org.springframework.test.context.ActiveProfiles;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.AddressType;
import se.sundsvall.partyoverview.integration.db.model.ChannelEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ContactEntity;
import se.sundsvall.partyoverview.integration.db.model.ContactSettingEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerAssertedProtectionEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerLabelEntity;
import se.sundsvall.partyoverview.integration.db.model.CustomerLabelId;
import se.sundsvall.partyoverview.integration.db.model.EngagementEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementHistoryEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementRoleEntity;
import se.sundsvall.partyoverview.integration.db.model.EngagementRoleId;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseProceedingEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseProfileEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceAddressEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceSniCodeEntity;
import se.sundsvall.partyoverview.integration.db.model.LabelEntity;
import se.sundsvall.partyoverview.integration.db.model.NoteAttachmentDataEntity;
import se.sundsvall.partyoverview.integration.db.model.NoteAttachmentEntity;
import se.sundsvall.partyoverview.integration.db.model.NoteEntity;
import se.sundsvall.partyoverview.integration.db.model.NoteHistoryEntity;
import se.sundsvall.partyoverview.integration.db.model.ParticipantEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.PartyRoleEntity;
import se.sundsvall.partyoverview.integration.db.model.ProtectionLevel;
import se.sundsvall.partyoverview.integration.db.model.RegistryPersonEntity;
import se.sundsvall.partyoverview.integration.db.model.RoleClassification;
import se.sundsvall.partyoverview.integration.db.model.SearchIndexQueueEntity;
import se.sundsvall.partyoverview.integration.db.model.SniClassificationEntity;
import se.sundsvall.partyoverview.integration.db.model.SourceObjectEntity;
import se.sundsvall.partyoverview.integration.db.model.TechnicalLogEntity;

import static java.time.temporal.ChronoUnit.MILLIS;
import static java.util.UUID.randomUUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hibernate.exception.ConstraintViolationException.ConstraintKind.UNIQUE;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.VISITING_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.ChannelType.EMAIL;
import static se.sundsvall.partyoverview.integration.db.model.ChannelType.PHONE;
import static se.sundsvall.partyoverview.integration.db.model.ContactType.CONTACT_PERSON;
import static se.sundsvall.partyoverview.integration.db.model.ContactType.CUSTOMER;
import static se.sundsvall.partyoverview.integration.db.model.LogChannel.MESSAGE;
import static se.sundsvall.partyoverview.integration.db.model.ObjectType.CONTRACT;
import static se.sundsvall.partyoverview.integration.db.model.ObjectType.ERRAND;
import static se.sundsvall.partyoverview.integration.db.model.Operation.UPDATE;
import static se.sundsvall.partyoverview.integration.db.model.Outcome.ENGAGEMENT_CREATED;
import static se.sundsvall.partyoverview.integration.db.model.ParticipantType.AD_ACCOUNT;
import static se.sundsvall.partyoverview.integration.db.model.PartyType.ENTERPRISE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.PROTECTED_REGISTRATION;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.integration.db.model.SniLevel.DIVISION;
import static se.sundsvall.partyoverview.integration.db.model.SniLevel.SECTION;

@DataJpaTest
@AutoConfigureTestDatabase(replace = NONE)
@ActiveProfiles("junit")
class EntityMappingTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String SOURCE = "CASE_DATA";
	private static final String USER = "joe01doe";

	@Autowired
	private TestEntityManager entityManager;

	@Autowired
	private EntityManager jpaEntityManager;

	@Test
	void customerAndItsRowsAreWrittenAndRead() throws SQLException {
		final var now = OffsetDateTime.now().truncatedTo(MILLIS);
		final var customer = entityManager.persist(customer());
		final var customerAddress = entityManager.persist(CustomerAddressEntity.create().withCustomer(customer).withAddress(address(POSTAL_ADDRESS)));
		final var protection = entityManager.persist(CustomerAssertedProtectionEntity.create().withCustomer(customer).withSource(SOURCE).withProtection(SECRECY_MARKING));
		final var profile = entityManager.persist(EnterpriseProfileEntity.create()
			.withCustomer(customer)
			.withLegalFormCode("49")
			.withLegalFormName("Övriga aktiebolag")
			.withRegistered(LocalDate.of(2001, 2, 3))
			.withRevenueYear(2025)
			.withWorkplaceCount(1)
			.withBusinessDescription("Restaurang ".repeat(100))
			.withFetched(now)
			.withContentHash("a".repeat(64)));
		final var workplace = entityManager.persist(EnterpriseWorkplaceEntity.create().withProfile(profile).withCfarNumber("12345678").withOrdinal(1).withMainWorkplace(true));
		final var workplaceAddress = entityManager.persist(EnterpriseWorkplaceAddressEntity.create().withWorkplace(workplace).withAddress(address(VISITING_ADDRESS)));
		final var sniCode = entityManager.persist(EnterpriseWorkplaceSniCodeEntity.create().withWorkplace(workplace).withOrdinal(1).withSniCode("56100").withName("Restauranger"));
		final var proceeding = entityManager.persist(EnterpriseProceedingEntity.create().withProfile(profile).withCode("KK").withName("Konkurs").withStarted(LocalDate.of(2026, 3, 1)));
		final var engagement = entityManager.persist(EngagementEntity.create()
			.withCustomer(customer)
			.withMunicipalityId(MUNICIPALITY_ID)
			.withObjectType(ERRAND)
			.withSource(SOURCE)
			.withObjectId("errand-1")
			.withPartyProtection(PROTECTED_REGISTRATION)
			.withValidFrom(LocalDate.of(2026, 1, 1))
			.withSourceModified(now));
		final var role = entityManager.persist(EngagementRoleEntity.create().withEngagement(engagement).withId(EngagementRoleId.create().withRole("APPLICANT")));
		final var engagementHistory = entityManager.persist(EngagementHistoryEntity.create().withEngagement(engagement).withType("STATUS_CHANGED").withOccurred(now));
		final var contact = entityManager.persist(ContactEntity.create()
			.withCustomer(customer)
			.withEngagement(engagement)
			.withSource(SOURCE)
			.withContactType(CONTACT_PERSON)
			.withName("Kalle Kontakt")
			.withAddress(AddressEmbeddable.create().withStreet("Storgatan 1"))
			.withChannels(Set.of(ChannelEmbeddable.create().withType(PHONE).withValue("0701234567"))));
		final var note = entityManager.persist(NoteEntity.create()
			.withCustomer(customer)
			.withBody("Anteckning")
			.withCreatedBy(USER)
			.withParticipants(Set.of(ParticipantEmbeddable.create().withType(AD_ACCOUNT).withValue(USER))));
		final var noteHistory = entityManager.persist(NoteHistoryEntity.create().withNote(note).withType("CREATED").withPerformedBy(USER).withOccurred(now));
		final var attachment = entityManager.persist(NoteAttachmentEntity.create().withNote(note).withFileName("a.pdf").withMimeType("application/pdf").withFileSize(3).withCreatedBy(USER));
		final var attachmentData = entityManager.persist(NoteAttachmentDataEntity.create().withNoteAttachment(attachment).withData(new SerialBlob(new byte[] {
			1, 2, 3
		})));
		final var label = entityManager.persist(label(null, "VIP"));
		final var customerLabel = entityManager.persist(CustomerLabelEntity.create().withCustomer(customer).withLabel(label).withCreatedBy(USER));
		entityManager.flush();
		entityManager.clear();

		assertThat(entityManager.find(CustomerEntity.class, customer.getId())).isEqualTo(customer);
		assertThat(entityManager.find(CustomerAddressEntity.class, customerAddress.getId())).isEqualTo(customerAddress);
		assertThat(entityManager.find(CustomerAssertedProtectionEntity.class, protection.getId())).isEqualTo(protection);
		assertThat(entityManager.find(EnterpriseProfileEntity.class, customer.getId())).isEqualTo(profile);
		assertThat(entityManager.find(EnterpriseWorkplaceEntity.class, workplace.getId())).isEqualTo(workplace);
		assertThat(entityManager.find(EnterpriseWorkplaceAddressEntity.class, workplaceAddress.getId())).isEqualTo(workplaceAddress);
		assertThat(entityManager.find(EnterpriseWorkplaceSniCodeEntity.class, sniCode.getId())).isEqualTo(sniCode);
		assertThat(entityManager.find(EnterpriseProceedingEntity.class, proceeding.getId())).isEqualTo(proceeding);
		assertThat(entityManager.find(EngagementEntity.class, engagement.getId())).isEqualTo(engagement);
		assertThat(entityManager.find(EngagementRoleEntity.class, EngagementRoleId.create().withEngagementId(engagement.getId()).withRole("APPLICANT"))).isEqualTo(role);
		assertThat(entityManager.find(EngagementHistoryEntity.class, engagementHistory.getId())).isEqualTo(engagementHistory);
		assertThat(entityManager.find(ContactEntity.class, contact.getId())).isEqualTo(contact).extracting(ContactEntity::getChannels).isEqualTo(contact.getChannels());
		assertThat(entityManager.find(NoteEntity.class, note.getId())).isEqualTo(note).extracting(NoteEntity::getParticipants).isEqualTo(note.getParticipants());
		assertThat(entityManager.find(NoteHistoryEntity.class, noteHistory.getId())).isEqualTo(noteHistory);
		assertThat(entityManager.find(NoteAttachmentEntity.class, attachment.getId())).isEqualTo(attachment);
		final var storedData = entityManager.find(NoteAttachmentDataEntity.class, attachment.getId());
		assertThat(storedData.getData().getBytes(1, 3)).containsExactly(1, 2, 3);
		assertThat(storedData.getCreated()).isEqualTo(attachmentData.getCreated());
		assertThat(entityManager.find(LabelEntity.class, label.getId())).isEqualTo(label);
		assertThat(entityManager.find(CustomerLabelEntity.class, CustomerLabelId.create().withCustomerId(customer.getId()).withLabelId(label.getId()))).isEqualTo(customerLabel);
	}

	@Test
	void rowsWithoutCustomerAreWrittenAndRead() {
		final var now = OffsetDateTime.now().truncatedTo(MILLIS);
		final var sniParent = entityManager.persist(SniClassificationEntity.create().withCode("I").withLevel(SECTION).withName("Hotell- och restaurangverksamhet"));
		final var sniChild = entityManager.persist(SniClassificationEntity.create().withCode("56").withLevel(DIVISION).withParent(sniParent));
		final var registryPerson = entityManager.persist(RegistryPersonEntity.create()
			.withPartyId(randomUUID().toString())
			.withMunicipalityId(MUNICIPALITY_ID)
			.withProtection(SECRECY_MARKING)
			.withClassified("J")
			.withChecked(now));
		final var contactSetting = entityManager.persist(ContactSettingEntity.create()
			.withMunicipalityId(MUNICIPALITY_ID)
			.withPartyId(randomUUID().toString())
			.withSettingId(randomUUID().toString())
			.withSourceModified(now)
			.withChannels(Set.of(ChannelEmbeddable.create().withType(EMAIL).withValue("anna@x.se"))));
		final var sourceObject = entityManager.persist(SourceObjectEntity.create()
			.withMunicipalityId(MUNICIPALITY_ID)
			.withObjectType(CONTRACT)
			.withSource(SOURCE)
			.withObjectId("contract-1")
			.withVersion(1_700_000_000_000L));
		final var technicalLog = entityManager.persist(TechnicalLogEntity.create()
			.withMunicipalityId(MUNICIPALITY_ID)
			.withPartyId(randomUUID().toString())
			.withChannel(MESSAGE)
			.withMessageId(randomUUID().toString())
			.withSource(SOURCE)
			.withObjectType(ERRAND)
			.withObjectId("errand-1")
			.withOperation(UPDATE)
			.withSourceVersion(1L)
			.withOutcome(ENGAGEMENT_CREATED)
			.withProtectionLevel(ProtectionLevel.NONE));
		final var partyRole = entityManager.persist(partyRole("NS1", "Applicant"));
		final var queued = entityManager.persist(SearchIndexQueueEntity.create().withCustomerId(randomUUID().toString()).withPrioritized(true));
		entityManager.flush();
		entityManager.clear();

		assertThat(entityManager.find(SniClassificationEntity.class, "I")).isEqualTo(sniParent);
		assertThat(entityManager.find(SniClassificationEntity.class, "56")).isEqualTo(sniChild);
		assertThat(entityManager.find(RegistryPersonEntity.class, registryPerson.getId())).isEqualTo(registryPerson);
		assertThat(entityManager.find(ContactSettingEntity.class, contactSetting.getId())).isEqualTo(contactSetting).extracting(ContactSettingEntity::getChannels).isEqualTo(contactSetting.getChannels());
		assertThat(entityManager.find(SourceObjectEntity.class, sourceObject.getId())).isEqualTo(sourceObject);
		assertThat(entityManager.find(TechnicalLogEntity.class, technicalLog.getId())).isEqualTo(technicalLog);
		assertThat(entityManager.find(PartyRoleEntity.class, partyRole.getId())).isEqualTo(partyRole);
		assertThat(entityManager.find(SearchIndexQueueEntity.class, queued.getCustomerId())).isEqualTo(queued);
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("modifiableEntities")
	void persistSetsCreatedAndUpdateSetsModified(final Modifiable<?> modifiable) {
		assertPersistSetsCreatedAndUpdateSetsModified(modifiable);
	}

	@Test
	void updateRaisesVersion() {
		final var customer = entityManager.persist(customer());
		final var contact = entityManager.persistFlushFind(ContactEntity.create().withCustomer(customer).withSource(SOURCE).withContactType(CONTACT_PERSON));
		final var note = entityManager.persistFlushFind(NoteEntity.create().withCustomer(customer).withBody("Anteckning").withCreatedBy(USER));
		assertThat(contact.getVersion()).isZero();
		assertThat(note.getVersion()).isZero();

		contact.setName("Nytt namn");
		note.setBody("Ny text");
		entityManager.flush();
		entityManager.clear();

		assertThat(entityManager.find(ContactEntity.class, contact.getId()).getVersion()).isOne();
		assertThat(entityManager.find(NoteEntity.class, note.getId()).getVersion()).isOne();
	}

	@Test
	void creatingSniNodeThatExistsGivesDuplicateKey() {
		entityManager.persistAndFlush(SniClassificationEntity.create().withCode("I").withLevel(SECTION).withName("Hotell"));
		entityManager.clear();
		final var repository = new SimpleJpaRepository<SniClassificationEntity, String>(SniClassificationEntity.class, jpaEntityManager);
		final var duplicate = SniClassificationEntity.create().withCode("I").withLevel(SECTION);

		assertThatThrownBy(() -> repository.saveAndFlush(duplicate))
			.isInstanceOfSatisfying(ConstraintViolationException.class, violation -> assertThat(violation.getKind()).isEqualTo(UNIQUE));
	}

	@Test
	void generatedKeysAreRead() {
		final var global = entityManager.persistFlushFind(label(null, "VIP"));
		final var inNamespace = entityManager.persistFlushFind(label("NS1", "Hög"));
		final var role = entityManager.persistFlushFind(partyRole(null, "Applicant"));

		assertThat(global.getNamespaceKey()).isEmpty();
		assertThat(global.getNameKey()).isEqualTo("vip");
		assertThat(inNamespace.getNamespaceKey()).isEqualTo("ns1");
		assertThat(inNamespace.getNameKey()).isEqualTo("hög");
		assertThat(role.getNamespaceKey()).isEmpty();
		assertThat(role.getRoleKey()).isEqualTo("applicant");
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = "NS1")
	void labelNameIsUniqueRegardlessOfCase(final String namespace) {
		entityManager.persist(label(namespace, "VIP"));
		entityManager.persist(label(namespace, "vip"));

		assertThatThrownBy(entityManager::flush).isInstanceOf(ConstraintViolationException.class);
	}

	@Test
	void labelsWithOtherLettersOrInOtherNamespacesAreDifferent() {
		entityManager.persist(label(null, "Hög"));
		entityManager.persist(label(null, "Hog"));
		entityManager.persist(label("NS1", "Hög"));
		entityManager.persist(label("NS2", "Hög"));

		assertThatNoException().isThrownBy(entityManager::flush);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = "NS1")
	void partyRoleIsUniqueRegardlessOfCase(final String namespace) {
		entityManager.persist(partyRole(namespace, "Applicant"));
		entityManager.persist(partyRole(namespace, "APPLICANT"));

		assertThatThrownBy(entityManager::flush).isInstanceOf(ConstraintViolationException.class);
	}

	@Test
	void labelIsUniqueRegardlessOfCaseInNamespace() {
		entityManager.persist(label("NS1", "VIP"));
		entityManager.persist(label("ns1", "VIP"));

		assertThatThrownBy(entityManager::flush).isInstanceOf(ConstraintViolationException.class);
	}

	@Test
	void partyRoleIsUniqueRegardlessOfCaseInNamespace() {
		entityManager.persist(partyRole("NS1", "APPLICANT"));
		entityManager.persist(partyRole("ns1", "APPLICANT"));

		assertThatThrownBy(entityManager::flush).isInstanceOf(ConstraintViolationException.class);
	}

	@Test
	void channelsThatDifferOnlyInCaseAreTwoChannels() {
		final var channels = Set.of(
			ChannelEmbeddable.create().withType(EMAIL).withValue("Anna@x.se"),
			ChannelEmbeddable.create().withType(EMAIL).withValue("anna@x.se"));
		final var customer = entityManager.persist(customer());
		final var contact = entityManager.persist(ContactEntity.create().withCustomer(customer).withSource(SOURCE).withContactType(CUSTOMER).withChannels(channels));
		entityManager.flush();
		entityManager.clear();

		assertThat(entityManager.find(ContactEntity.class, contact.getId()).getChannels()).containsExactlyInAnyOrderElementsOf(channels);
	}

	@Test
	void rolesThatDifferOnlyInCaseAreTwoRoles() {
		final var engagement = entityManager.persist(EngagementEntity.create()
			.withCustomer(entityManager.persist(customer()))
			.withMunicipalityId(MUNICIPALITY_ID)
			.withObjectType(ERRAND)
			.withSource(SOURCE)
			.withObjectId("errand-1")
			.withSourceModified(OffsetDateTime.now()));
		final var applicant = entityManager.persist(EngagementRoleEntity.create().withEngagement(engagement).withId(EngagementRoleId.create().withRole("Applicant")));
		final var upperCase = entityManager.persist(EngagementRoleEntity.create().withEngagement(engagement).withId(EngagementRoleId.create().withRole("APPLICANT")));
		entityManager.flush();
		entityManager.clear();

		assertThat(entityManager.find(EngagementRoleEntity.class, applicant.getId())).isEqualTo(applicant);
		assertThat(entityManager.find(EngagementRoleEntity.class, upperCase.getId())).isEqualTo(upperCase);
	}

	private <T> void assertPersistSetsCreatedAndUpdateSetsModified(final Modifiable<T> modifiable) {
		final var entity = entityManager.persistFlushFind(modifiable.create().apply(entityManager));
		final var created = modifiable.created().apply(entity);
		assertThat(created).isNotNull();
		assertThat(modifiable.modified().apply(entity)).isNull();

		modifiable.change().accept(entity);
		entityManager.flush();
		entityManager.clear();

		final var stored = entityManager.find(modifiable.type(), entityManager.getId(entity));
		assertThat(modifiable.created().apply(stored)).isEqualTo(created);
		assertThat(modifiable.modified().apply(stored)).isAfterOrEqualTo(created);
	}

	private static Stream<Modifiable<?>> modifiableEntities() {
		final var now = OffsetDateTime.now().truncatedTo(MILLIS);
		return Stream.of(
			new Modifiable<>(CustomerEntity.class, _ -> customer(), customer -> customer.setName("Nytt namn"),
				CustomerEntity::getCreated, CustomerEntity::getModified),
			new Modifiable<>(ContactEntity.class,
				em -> ContactEntity.create().withCustomer(em.persist(customer())).withSource(SOURCE).withContactType(CONTACT_PERSON),
				contact -> contact.setName("Nytt namn"), ContactEntity::getCreated, ContactEntity::getModified),
			new Modifiable<>(NoteEntity.class, em -> NoteEntity.create().withCustomer(em.persist(customer())).withBody("Anteckning").withCreatedBy(USER),
				note -> note.setBody("Ny text"), NoteEntity::getCreated, NoteEntity::getModified),
			new Modifiable<>(EngagementEntity.class, em -> EngagementEntity.create()
				.withCustomer(em.persist(customer()))
				.withMunicipalityId(MUNICIPALITY_ID)
				.withObjectType(ERRAND)
				.withSource(SOURCE)
				.withObjectId("errand-1")
				.withSourceModified(now),
				engagement -> engagement.setTitle("Ny titel"), EngagementEntity::getCreated, EngagementEntity::getModified),
			new Modifiable<>(SourceObjectEntity.class, _ -> SourceObjectEntity.create()
				.withMunicipalityId(MUNICIPALITY_ID)
				.withObjectType(CONTRACT)
				.withSource(SOURCE)
				.withObjectId("contract-1")
				.withVersion(1L),
				sourceObject -> sourceObject.setVersion(2L), SourceObjectEntity::getCreated, SourceObjectEntity::getModified),
			new Modifiable<>(RegistryPersonEntity.class, _ -> RegistryPersonEntity.create()
				.withPartyId(randomUUID().toString())
				.withMunicipalityId(MUNICIPALITY_ID)
				.withProtection(ProtectionLevel.NONE)
				.withChecked(now),
				person -> person.setProtection(SECRECY_MARKING), RegistryPersonEntity::getCreated, RegistryPersonEntity::getModified),
			new Modifiable<>(ContactSettingEntity.class, _ -> ContactSettingEntity.create()
				.withMunicipalityId(MUNICIPALITY_ID)
				.withPartyId(randomUUID().toString())
				.withSettingId(randomUUID().toString())
				.withSourceModified(now),
				setting -> setting.setSettingId(randomUUID().toString()), ContactSettingEntity::getCreated, ContactSettingEntity::getModified),
			new Modifiable<>(EnterpriseProfileEntity.class,
				em -> EnterpriseProfileEntity.create().withCustomer(em.persist(customer())).withFetched(now).withContentHash("a".repeat(64)),
				profile -> profile.setLegalFormName("Övriga aktiebolag"), EnterpriseProfileEntity::getCreated, EnterpriseProfileEntity::getModified),
			new Modifiable<>(SniClassificationEntity.class, _ -> SniClassificationEntity.create().withCode("I").withLevel(SECTION).withName("Hotell"),
				classification -> classification.setName("Hotell- och restaurangverksamhet"), SniClassificationEntity::getCreated,
				SniClassificationEntity::getModified),
			new Modifiable<>(CustomerAssertedProtectionEntity.class,
				em -> CustomerAssertedProtectionEntity.create().withCustomer(em.persist(customer())).withSource(SOURCE).withProtection(SECRECY_MARKING),
				protection -> protection.setProtection(PROTECTED_REGISTRATION), CustomerAssertedProtectionEntity::getCreated,
				CustomerAssertedProtectionEntity::getModified));
	}

	private static CustomerEntity customer() {
		return CustomerEntity.create()
			.withMunicipalityId(MUNICIPALITY_ID)
			.withPartyId(randomUUID().toString())
			.withPartyType(ENTERPRISE)
			.withName("Företaget AB")
			.withProtectionLevel(ProtectionLevel.NONE);
	}

	private static AddressEmbeddable address(final AddressType type) {
		return AddressEmbeddable.create()
			.withAddressType(type)
			.withCareOf("c/o Anna")
			.withStreet("Storgatan 1")
			.withPostalCode("85230")
			.withCity("Sundsvall")
			.withCountry("Sverige");
	}

	private static LabelEntity label(final String namespace, final String name) {
		return LabelEntity.create().withMunicipalityId(MUNICIPALITY_ID).withNamespace(namespace).withName(name).withCreatedBy(USER);
	}

	private static PartyRoleEntity partyRole(final String namespace, final String role) {
		return PartyRoleEntity.create()
			.withMunicipalityId(MUNICIPALITY_ID)
			.withSource(SOURCE)
			.withNamespace(namespace)
			.withRole(role)
			.withClassification(RoleClassification.CONTACT_PERSON);
	}

	/**
	 * An entity with {@code created} and {@code modified}, how to create it with the rows it needs, and how to change it.
	 */
	private record Modifiable<T>(Class<T> type, Function<TestEntityManager, T> create, Consumer<T> change,
		Function<T, OffsetDateTime> created, Function<T, OffsetDateTime> modified) {

		@Override
		public String toString() {
			return type.getSimpleName();
		}
	}
}
