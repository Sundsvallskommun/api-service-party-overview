package se.sundsvall.partyoverview.service.customer;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.partyoverview.api.model.ContactChannel;
import se.sundsvall.partyoverview.api.model.ContactPerson;
import se.sundsvall.partyoverview.api.model.Engagement;
import se.sundsvall.partyoverview.integration.db.RecordingStatementInspector;
import se.sundsvall.partyoverview.integration.db.transaction.DeadlockRetry;
import se.sundsvall.partyoverview.service.engagement.EngagementService;
import se.sundsvall.partyoverview.service.enterprise.EnterpriseProfileReader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;

/**
 * Reads customers and engagements with the services against MariaDB: which contact rows end up where, the number of
 * queries per page and the contact persons' levels.
 */
@DataJpaTest(properties = "spring.jpa.properties.hibernate.session_factory.statement_inspector=se.sundsvall.partyoverview.integration.db.RecordingStatementInspector")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("junit")
@Import({
	CustomerService.class, EngagementService.class, ContactReader.class, EnterpriseProfileReader.class
})
@Transactional(propagation = NOT_SUPPORTED)
class ReadServiceDatabaseTest {

	private static final String MUNICIPALITY_ID = "2263";
	private static final String OTHER_MUNICIPALITY_ID = "2283";
	private static final LocalDateTime MODIFIED = LocalDateTime.of(2026, 11, 3, 8, 0);

	private final List<String> customerIds = new ArrayList<>();
	private final List<String> registryPartyIds = new ArrayList<>();

	/** Deletes customers, which the reads do not use */
	@MockitoBean
	private CustomerDeletion customerDeletion;

	/** Runs the deletions, which the reads do not use */
	@MockitoBean
	private DeadlockRetry deadlockRetry;

	@Autowired
	private CustomerService customerService;

	@Autowired
	private EngagementService engagementService;

	@Autowired
	private ContactReader contactReader;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@AfterEach
	void deleteData() {
		customerIds.forEach(id -> {
			jdbcTemplate.update("delete from contact_channel where contact_id in (select id from contact where customer_id = ?)", id);
			jdbcTemplate.update("delete from contact where customer_id = ?", id);
			jdbcTemplate.update("delete from engagement_role where engagement_id in (select id from engagement where customer_id = ?)", id);
			jdbcTemplate.update("delete from engagement where customer_id = ?", id);
			jdbcTemplate.update("delete from customer where id = ?", id);
		});
		registryPartyIds.forEach(partyId -> jdbcTemplate.update("delete from registry_person where party_id = ?", partyId));
	}

	@Test
	void engagementsShowTheirOwnContactDetailsReadWithOneQueryPerPage() {
		final var partyId = uuid();
		final var customerId = customer(MUNICIPALITY_ID, partyId, "ENTERPRISE", "NONE");
		final var first = engagement(customerId, null, "ERRAND", MODIFIED);
		final var second = engagement(customerId, null, "ERRAND", MODIFIED.minusDays(1));
		engagement(customerId, null, "ERRAND", MODIFIED.minusDays(2));
		contact(customerId, null, null, "CUSTOMER", null, null, null, "EMAIL", "own@example.com");
		contact(customerId, first, null, "CUSTOMER", null, null, null, "EMAIL", "first@example.com");
		final var contactPerson = contact(customerId, first, null, "CONTACT_PERSON", null, null, "UNVERIFIED", "PHONE", "0701111111");
		addChannel(contactPerson, "EMAIL", "contact@example.com");
		contact(customerId, second, null, "CUSTOMER", null, null, null, "EMAIL", "second@example.com");
		RecordingStatementInspector.clear();

		final var page = engagementService.getEngagements(MUNICIPALITY_ID, partyId, List.of(), null, sortedBySourceModified(0, 2));

		assertThat(page.getTotalElements()).isEqualTo(3);
		assertThat(page.getContent()).extracting(Engagement::getId).containsExactly(first, second);
		assertThat(page.getContent().getFirst().getContactChannels()).containsExactly(channel("EMAIL", "first@example.com"));
		assertThat(page.getContent().getFirst().getContactPersons()).extracting(ContactPerson::getProtectionLevel).containsExactly("UNVERIFIED");
		assertThat(page.getContent().getFirst().getContactPersons().getFirst().getContactChannels())
			.containsExactly(channel("EMAIL", "contact@example.com"), channel("PHONE", "0701111111"));
		assertThat(page.getContent().getLast().getContactChannels()).containsExactly(channel("EMAIL", "second@example.com"));
		assertThat(page.getContent().getLast().getContactPersons()).isEmpty();
		assertThat(RecordingStatementInspector.selectsFrom("contact")).hasSize(1);
		assertThat(customerService.getCustomer(MUNICIPALITY_ID, partyId, List.of()).getContactChannels()).containsExactly(channel("EMAIL", "own@example.com"));
	}

	@Test
	void contactPersonsLevelUsesTheCustomerInTheRowsMunicipality() {
		final var partyId = uuid();
		final var personPartyId = uuid();
		final var customerId = customer(MUNICIPALITY_ID, partyId, "PRIVATE", "NONE");
		final var otherCustomerId = customer(OTHER_MUNICIPALITY_ID, partyId, "PRIVATE", "NONE");
		// The person has no protection in the population register, but is a customer with a source's secrecy marking only
		// in the other municipality
		person(personPartyId, "NONE", null, null);
		customer(OTHER_MUNICIPALITY_ID, personPartyId, "PRIVATE", "SECRECY_MARKING");
		contact(customerId, null, null, "CONTACT_PERSON", personPartyId, personPartyId, null, "EMAIL", "person@example.com");
		contact(otherCustomerId, null, null, "CONTACT_PERSON", personPartyId, personPartyId, null, "EMAIL", "person@example.com");

		final var here = customerService.getCustomer(MUNICIPALITY_ID, partyId, List.of());
		final var there = customerService.getCustomer(OTHER_MUNICIPALITY_ID, partyId, List.of());

		assertThat(here.getContactPersons()).extracting(ContactPerson::getProtectionLevel).containsExactly("NONE");
		assertThat(there.getContactPersons()).extracting(ContactPerson::getProtectionLevel).containsExactly("SECRECY_MARKING");
	}

	@Test
	void aNewLevelInRegistryPersonShowsOnAllRowsWithoutRewritingThem() {
		final var partyId = uuid();
		final var registryPartyId = uuid();
		final var customerId = customer(MUNICIPALITY_ID, partyId, "PRIVATE", "NONE");
		final var otherCustomerId = customer(OTHER_MUNICIPALITY_ID, partyId, "PRIVATE", "NONE");
		person(registryPartyId, "NONE", null, null);
		final var row = contact(customerId, null, null, "CONTACT_PERSON", registryPartyId, registryPartyId, null, "EMAIL", "person@example.com");
		final var otherRow = contact(otherCustomerId, null, null, "CONTACT_PERSON", registryPartyId, registryPartyId, null, "EMAIL", "person@example.com");
		final var engagementId = engagement(customerId, null, "ERRAND", MODIFIED);
		final var engagementRow = contact(customerId, engagementId, null, "CONTACT_PERSON", registryPartyId, registryPartyId, null, "EMAIL", "person@example.com");

		assertThat(levels(MUNICIPALITY_ID, partyId)).containsExactly("NONE");
		jdbcTemplate.update("update registry_person set protection = 'PROTECTED_REGISTRATION', protected_nr = 'J' where party_id = ?", registryPartyId);

		assertThat(levels(MUNICIPALITY_ID, partyId)).containsExactly("PROTECTED_REGISTRATION");
		assertThat(levels(OTHER_MUNICIPALITY_ID, partyId)).containsExactly("PROTECTED_REGISTRATION");
		assertThat(engagementService.getEngagement(MUNICIPALITY_ID, partyId, engagementId).getContactPersons())
			.extracting(ContactPerson::getProtectionLevel, ContactPerson::getProtectedNr)
			.containsExactly(tuple("PROTECTED_REGISTRATION", "J"));
		assertThat(jdbcTemplate.queryForList("select version, modified from contact where id in (?, ?, ?)", row, otherRow, engagementRow))
			.hasSize(3)
			.allSatisfy(contact -> assertThat(contact).containsEntry("version", 0L).containsEntry("modified", null));
	}

	@Test
	void customersWithProtectedContactPersonsAreFoundWithOneQuery() {
		final var protectedPerson = uuid();
		person(protectedPerson, "PROTECTED_REGISTRATION", null, "J");
		final var unprotectedPerson = uuid();
		person(unprotectedPerson, "NONE", null, null);
		final var customerElsewhere = uuid();
		customer(OTHER_MUNICIPALITY_ID, customerElsewhere, "PRIVATE", "SECRECY_MARKING");
		final var customerHere = uuid();
		customer(MUNICIPALITY_ID, customerHere, "PRIVATE", "SECRECY_MARKING");

		final var inRegistry = customer(MUNICIPALITY_ID, uuid(), "ENTERPRISE", "NONE");
		contact(inRegistry, engagement(inRegistry, "BYGGR", "ERRAND", MODIFIED), "BYGGR", "CONTACT_PERSON", protectedPerson, protectedPerson, null, "EMAIL", "a@example.com");
		final var notInRegistry = customer(MUNICIPALITY_ID, uuid(), "ENTERPRISE", "NONE");
		contact(notInRegistry, null, "CONTACTCENTER", "CONTACT_PERSON", null, uuid(), null, "EMAIL", "b@example.com");
		final var fromTheSource = customer(MUNICIPALITY_ID, uuid(), "ENTERPRISE", "NONE");
		final var sourceRow = contact(fromTheSource, null, null, "CONTACT_PERSON", null, null, null, "EMAIL", "c@example.com");
		jdbcTemplate.update("update contact set party_protection = 'UNKNOWN' where id = ?", sourceRow);
		final var aCustomerHere = customer(MUNICIPALITY_ID, uuid(), "ENTERPRISE", "NONE");
		contact(aCustomerHere, null, "BYGGR", "CONTACT_PERSON", customerHere, null, "UNVERIFIED", "EMAIL", "d@example.com");
		final var unverified = customer(MUNICIPALITY_ID, uuid(), "ENTERPRISE", "NONE");
		contact(unverified, null, null, "CONTACT_PERSON", null, null, "UNVERIFIED", "EMAIL", "e@example.com");
		final var fallbackOverruled = customer(MUNICIPALITY_ID, uuid(), "ENTERPRISE", "NONE");
		contact(fallbackOverruled, null, null, "CONTACT_PERSON", unprotectedPerson, unprotectedPerson, "PROTECTED_REGISTRATION", "EMAIL", "f@example.com");
		final var aCustomerElsewhere = customer(MUNICIPALITY_ID, uuid(), "ENTERPRISE", "NONE");
		contact(aCustomerElsewhere, null, null, "CONTACT_PERSON", customerElsewhere, null, "UNVERIFIED", "EMAIL", "g@example.com");
		final var ownRow = customer(MUNICIPALITY_ID, uuid(), "ENTERPRISE", "NONE");
		final var customerRow = contact(ownRow, null, null, "CUSTOMER", null, null, "PROTECTED_REGISTRATION", "EMAIL", "h@example.com");
		jdbcTemplate.update("update contact set party_protection = 'PROTECTED_REGISTRATION' where id = ?", customerRow);
		final var all = List.of(inRegistry, notInRegistry, fromTheSource, aCustomerHere, unverified, fallbackOverruled, aCustomerElsewhere, ownRow);
		RecordingStatementInspector.clear();

		assertThat(contactReader.findCustomersWithProtectedContacts(MUNICIPALITY_ID, all, List.of()))
			.containsExactlyInAnyOrder(inRegistry, notInRegistry, fromTheSource, aCustomerHere);
		assertThat(RecordingStatementInspector.selectsFrom("contact")).hasSize(1);
		assertThat(RecordingStatementInspector.selectsFrom("customer")).isEmpty();
		assertThat(RecordingStatementInspector.selectsFrom("registry_person")).isEmpty();
		RecordingStatementInspector.clear();
		assertThat(contactReader.findCustomersWithProtectedContacts(MUNICIPALITY_ID, all, List.of("BYGGR")))
			.containsExactlyInAnyOrder(inRegistry, fromTheSource, aCustomerHere);
		assertThat(RecordingStatementInspector.selectsFrom("contact")).hasSize(1);
		assertThat(RecordingStatementInspector.selectsFrom("customer")).isEmpty();
		assertThat(RecordingStatementInspector.selectsFrom("registry_person")).isEmpty();
		assertThat(contactReader.findCustomersWithProtectedContacts(MUNICIPALITY_ID, all, List.of("SOCIAL")))
			.containsExactly(fromTheSource);
	}

	private List<String> levels(final String municipalityId, final String partyId) {
		return customerService.getCustomer(municipalityId, partyId, List.of()).getContactPersons().stream()
			.map(ContactPerson::getProtectionLevel)
			.toList();
	}

	private static PageRequest sortedBySourceModified(final int page, final int size) {
		return PageRequest.of(page, size, Sort.by(Order.desc("sourceModified"), Order.desc("id")));
	}

	private static ContactChannel channel(final String type, final String value) {
		return ContactChannel.create().withType(type).withValue(value);
	}

	private static String uuid() {
		return UUID.randomUUID().toString();
	}

	private String customer(final String municipalityId, final String partyId, final String partyType, final String protectionLevel) {
		final var id = uuid();
		jdbcTemplate.update("""
			insert into customer (id, municipality_id, party_id, party_type, protection_level, registry_party_unknown, created)
			values (?, ?, ?, ?, ?, false, now(6))""", id, municipalityId, partyId, partyType, protectionLevel);
		customerIds.add(id);
		return id;
	}

	private String engagement(final String customerId, final String namespace, final String objectType, final LocalDateTime sourceModified) {
		final var id = uuid();
		jdbcTemplate.update("""
			insert into engagement (id, customer_id, municipality_id, namespace, object_type, source, object_id, source_modified, created)
			select ?, id, municipality_id, ?, ?, 'SUPPORT_MANAGEMENT', ?, ?, now(6) from customer where id = ?""",
			id, namespace, objectType, id, Timestamp.valueOf(sourceModified), customerId);
		return id;
	}

	private String contact(final String customerId, final String engagementId, final String namespace, final String contactType, final String partyId, final String registryPartyId,
		final String fallbackProtection, final String channelType, final String channelValue) {
		final var id = uuid();
		jdbcTemplate.update("""
			insert into contact (id, customer_id, engagement_id, namespace, source, contact_type, party_id, registry_party_id, fallback_protection, version, created)
			values (?, ?, ?, ?, 'SUPPORT_MANAGEMENT', ?, ?, ?, ?, 0, now(6))""", id, customerId, engagementId, namespace, contactType, partyId, registryPartyId, fallbackProtection);
		jdbcTemplate.update("insert into contact_channel (contact_id, type, value) values (?, ?, ?)", id, channelType, channelValue);
		return id;
	}

	private void addChannel(final String contactId, final String type, final String value) {
		jdbcTemplate.update("insert into contact_channel (contact_id, type, value) values (?, ?, ?)", contactId, type, value);
	}

	private void person(final String partyId, final String protection, final String classified, final String protectedNr) {
		jdbcTemplate.update("""
			insert into registry_person (id, party_id, municipality_id, protection, classified, protected_nr, created)
			values (?, ?, ?, ?, ?, ?, now(6))""", uuid(), partyId, MUNICIPALITY_ID, protection, classified, protectedNr);
		registryPartyIds.add(partyId);
	}
}
