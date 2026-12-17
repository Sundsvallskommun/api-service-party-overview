package se.sundsvall.partyoverview.service.enterprise;

import jakarta.persistence.EntityManagerFactory;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.partyoverview.Application;
import se.sundsvall.partyoverview.integration.citizen.CitizenIntegration;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.AddressType;
import se.sundsvall.partyoverview.integration.legalentity.LegalEntityIntegration;
import se.sundsvall.partyoverview.integration.legalentity.model.EnterpriseProfile;
import se.sundsvall.partyoverview.integration.legalentity.model.Proceeding;
import se.sundsvall.partyoverview.integration.legalentity.model.SniCode;
import se.sundsvall.partyoverview.integration.legalentity.model.Workplace;
import se.sundsvall.partyoverview.service.model.ContactProtection;
import se.sundsvall.partyoverview.service.model.FetchedProfile;
import se.sundsvall.partyoverview.service.model.OfficerContact;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.POSTAL_ADDRESS;
import static se.sundsvall.partyoverview.integration.db.model.AddressType.VISITING_ADDRESS;

/**
 * Writes company profiles to the database under the customer's lock, as the message flow does.
 */
@SpringBootTest(classes = Application.class)
@ActiveProfiles("junit")
class EnterpriseProfileServiceTest {

	private static final String MUNICIPALITY_ID = "2262";
	private static final String PARTY_ID = "3f2b1c4d-0000-4000-8000-0000000000e1";
	private static final String OFFICER_PARTY_ID = "3f2b1c4d-0000-4000-8000-0000000000e2";
	private static final OffsetDateTime FETCHED = OffsetDateTime.parse("2026-12-01T10:00:00.123Z");
	private static final String LONG_FUNCTION = "Ledamot och verkställande direktör samt extern firmatecknare i bolaget";

	@MockitoBean
	CitizenIntegration citizenIntegration;

	@MockitoBean
	LegalEntityIntegration legalEntityIntegration;

	@Autowired
	private EnterpriseProfileService enterpriseProfileService;

	@Autowired
	private CustomerRepository customerRepository;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private EntityManagerFactory entityManagerFactory;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private String customerId;

	@BeforeEach
	void createCustomer() {
		deleteCustomer();
		customerId = UUID.randomUUID().toString();
		jdbcTemplate.update("""
			insert into customer (id, municipality_id, party_id, party_type, protection_level, registry_party_unknown, created)
			values (?, ?, ?, 'ENTERPRISE', 'NONE', false, now(6))
			""", customerId, MUNICIPALITY_ID, PARTY_ID);
	}

	@AfterEach
	void deleteCustomer() {
		jdbcTemplate.update("delete from customer where party_id = ?", PARTY_ID);
	}

	@Test
	void anOlderProfileDoesNotReplaceTheStoredOne() {
		assertThat(write(profile("Newer AB"), FETCHED.plusMinutes(1), List.of(officer("Anna", "Ledamot")))).isTrue();
		final var before = storedProfile();

		assertThat(write(profile("Older AB"), FETCHED, List.of(officer("Bo", "Revisor")))).isFalse();
		assertThat(write(profile("Older AB"), FETCHED.plusMinutes(1), List.of(officer("Bo", "Revisor")))).isFalse();

		assertThat(storedProfile()).isEqualTo(before);
		assertThat(officerNames()).containsExactly("Anna");
	}

	/**
	 * The clock can give a time with more precision than the column keeps, as the JVM does on Windows, and two calls can
	 * start at the same time on a clock that only moves once per millisecond.
	 */
	@Test
	void aProfileFetchedAtTheSameTimeAsTheStoredOneDoesNotReplaceIt() {
		final var sameTime = FETCHED.plusNanos(500);
		write(profile("Stored AB"), sameTime, List.of(officer("Anna", "Ledamot")));
		final var before = storedProfile();

		assertThat(write(profile("Same time AB"), sameTime, List.of(officer("Bo", "Revisor")))).isFalse();

		assertThat(storedProfile()).isEqualTo(before);
		assertThat(officerNames()).containsExactly("Anna");
	}

	@Test
	void anUnchangedProfileOnlyMovesFetched() {
		final var profile = profile("Företaget AB");
		final var officers = List.of(officer("Anna", "Ledamot"));
		write(profile, FETCHED, officers);
		final var before = storedProfile();
		final var workplaceIds = workplaceIds();
		final var contactIds = contactIds();

		assertThat(write(profile, FETCHED.plusDays(1), officers)).isFalse();

		final var after = storedProfile();
		assertThat(after)
			.containsEntry("content_hash", before.get("content_hash"))
			.doesNotContainEntry("fetched", before.get("fetched"));
		assertThat(workplaceIds()).isEqualTo(workplaceIds);
		assertThat(contactIds()).isEqualTo(contactIds);
	}

	@Test
	void aChangedOfficerGivesANewHashAndReplacesTheOfficers() {
		write(profile("Företaget AB"), FETCHED, List.of(officer("Anna", "Ledamot"), officer("Bo", "Revisor")));
		final var before = storedProfile();
		final var workplaceIds = workplaceIds();
		jdbcTemplate.update("""
			insert into contact (id, customer_id, source, contact_type, name, version, created)
			values (uuid(), ?, 'REST', 'CONTACT_PERSON', 'Kept', 0, now(6))
			""", customerId);

		assertThat(write(profile("Företaget AB"), FETCHED.plusDays(1), List.of(officer("Anna", "Ordförande")))).isTrue();

		assertThat(storedProfile()).doesNotContainEntry("content_hash", before.get("content_hash"));
		assertThat(jdbcTemplate.queryForList("select concat(source, ':', name, ':', coalesce(role, '')) from contact where customer_id = ? order by source, name",
			String.class, customerId)).containsExactly("LEGAL_ENTITY:Anna:Ordförande", "REST:Kept:");
		assertThat(workplaceIds()).hasSize(1).doesNotContainAnyElementsOf(workplaceIds);
		assertThat(jdbcTemplate.queryForObject("select count(*) from enterprise_proceeding where customer_id = ?", Integer.class, customerId)).isOne();
	}

	@Test
	void valuesLongerThanTheirColumnsAreShortened() {
		final var profile = new EnterpriseProfile("123456789", "x".repeat(300), "y".repeat(70), "2262", "Sundsvall", null, null, "c".repeat(40), null, "123456789",
			"e".repeat(70), null, null, null, 1, "å".repeat(40_000), "info@x.se", null, List.of(new Proceeding("p".repeat(40), "Konkurs", null)),
			List.of(new Workplace("1".repeat(20), "Arbetsstället", true, List.of(address(POSTAL_ADDRESS, "Gatan 1").withPostalCode("8".repeat(20))), null, "1",
				"1–4 anställda", List.of(new SniCode("9".repeat(20), "Kod")))));

		write(profile, FETCHED, List.of(new OfficerContact("n".repeat(300), LONG_FUNCTION, null, ContactProtection.unverified())));

		final var stored = storedProfile();
		assertThat(stored).containsEntry("legal_form_code", "12345678");
		assertThat((String) stored.get("legal_form_name")).hasSize(255);
		assertThat((String) stored.get("company_form")).hasSize(64);
		assertThat((String) stored.get("deregistration_reason_code")).hasSize(32);
		assertThat((String) stored.get("employee_size_code")).hasSize(8);
		assertThat((String) stored.get("employee_size_name")).hasSize(64);
		assertThat((String) stored.get("business_description")).hasSize(32_767);
		assertThat(((String) stored.get("business_description")).getBytes(StandardCharsets.UTF_8)).hasSizeLessThanOrEqualTo(65_535);
		assertThat(jdbcTemplate.queryForObject("select cfar_number from enterprise_workplace where customer_id = ?", String.class, customerId)).hasSize(16);
		assertThat(jdbcTemplate.queryForObject("select code from enterprise_proceeding where customer_id = ?", String.class, customerId)).hasSize(32);
		assertThat(jdbcTemplate.queryForObject("""
			select s.sni_code from enterprise_workplace_sni_code s join enterprise_workplace w on w.id = s.workplace_id where w.customer_id = ?
			""", String.class, customerId)).hasSize(16);
		assertThat(jdbcTemplate.queryForObject("""
			select a.postal_code from enterprise_workplace_address a join enterprise_workplace w on w.id = a.workplace_id where w.customer_id = ?
			""", String.class, customerId)).hasSize(16);
		assertThat(jdbcTemplate.queryForMap("select name, role from contact where customer_id = ?", customerId)).satisfies(row -> {
			assertThat((String) row.get("name")).hasSize(255);
			assertThat(row).containsEntry("role", LONG_FUNCTION.substring(0, 64));
		});
	}

	/**
	 * Writes 2 000 workplaces with two addresses and three SNI codes each. Without JDBC batches every row would be a
	 * statement of its own.
	 */
	@Test
	void aLargeProfileIsWrittenInBatches() {
		final var workplaces = IntStream.rangeClosed(1, 2_000)
			.mapToObj(index -> new Workplace(String.valueOf(10_000_000 + index), "Arbetsställe " + index, index == 1,
				List.of(address(POSTAL_ADDRESS, "Box " + index), address(VISITING_ADDRESS, "Gatan " + index)), null, "1", "1–4 anställda",
				List.of(new SniCode("62010", "Dataprogrammering"), new SniCode("62020", "Datakonsultverksamhet"), new SniCode("70220", "Konsultverksamhet"))))
			.toList();
		final var profile = new EnterpriseProfile("49", "Övriga aktiebolag", null, null, null, null, null, null, null, null, null, null, null, null, 2_000, null,
			null, null, List.of(), workplaces);
		final var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.clear();
		statistics.setStatisticsEnabled(true);
		try {
			write(profile, FETCHED, List.of());
		} finally {
			statistics.setStatisticsEnabled(false);
		}

		final var rows = 2_000 + 2_000 * 2 + 2_000 * 3;
		assertThat(statistics.getPrepareStatementCount()).isLessThan(rows / 20);
		assertThat(jdbcTemplate.queryForList("select ordinal from enterprise_workplace where customer_id = ? order by ordinal", Integer.class, customerId))
			.containsExactlyElementsOf(IntStream.rangeClosed(1, 2_000).boxed().toList());
		assertThat(jdbcTemplate.queryForObject("""
			select count(*) from enterprise_workplace_address a join enterprise_workplace w on w.id = a.workplace_id where w.customer_id = ?
			""", Integer.class, customerId)).isEqualTo(4_000);
		assertThat(jdbcTemplate.queryForObject("""
			select count(*) from enterprise_workplace_sni_code s join enterprise_workplace w on w.id = s.workplace_id where w.customer_id = ?
			""", Integer.class, customerId)).isEqualTo(6_000);
		assertThat(jdbcTemplate.queryForList("""
			select concat(a.address_type, ':', a.street) from enterprise_workplace_address a join enterprise_workplace w on w.id = a.workplace_id
			where w.customer_id = ? and w.ordinal = 2000 order by a.address_type
			""", String.class, customerId)).containsExactly("POSTAL_ADDRESS:Box 2000", "VISITING_ADDRESS:Gatan 2000");
		assertThat(jdbcTemplate.queryForList("""
			select concat(s.ordinal, ':', s.sni_code) from enterprise_workplace_sni_code s join enterprise_workplace w on w.id = s.workplace_id
			where w.customer_id = ? and w.ordinal = 2000 order by s.ordinal
			""", String.class, customerId)).containsExactly("1:62010", "2:62020", "3:70220");
	}

	/**
	 * @return true if the profile was written or replaced
	 */
	private boolean write(final EnterpriseProfile profile, final OffsetDateTime fetched, final List<OfficerContact> officers) {
		return Boolean.TRUE.equals(new TransactionTemplate(transactionManager).execute(_ -> {
			final var customer = customerRepository.findForUpdateByMunicipalityIdAndPartyId(MUNICIPALITY_ID, PARTY_ID).orElseThrow();
			return enterpriseProfileService.write(customer, new FetchedProfile(profile, officers, fetched));
		}));
	}

	/**
	 * A stored hash only matches a profile serialized the same way. A new format makes every company's profile be written
	 * again at its next fetch, so it has to be changed on purpose.
	 */
	@Test
	void theHashOfAKnownProfileIsUnchanged() {
		assertThat(EnterpriseProfileService.contentHash(profile("Övriga aktiebolag"), List.of(officer("Anna Andersson", "Styrelseledamot"))))
			.isEqualTo("ec0cf2e015a3de6f02b9bd50f4133b3a13d58d77d1cbb4dcf9676477f5cf0d78");
	}

	private static EnterpriseProfile profile(final String legalFormName) {
		return new EnterpriseProfile("49", legalFormName, null, null, null, null, null, null, null, null, null, null, null, null, 1, null, null, null,
			List.of(new Proceeding("KK", "Konkurs", null)), List.of(new Workplace("12345678", "Kontoret", true, List.of(address(POSTAL_ADDRESS, "Box 1")), null,
				"1", "1–4 anställda", List.of(new SniCode("62010", "Dataprogrammering")))));
	}

	private static OfficerContact officer(final String name, final String function) {
		return new OfficerContact(name, function, OFFICER_PARTY_ID, ContactProtection.registry(OFFICER_PARTY_ID));
	}

	private static AddressEmbeddable address(final AddressType type, final String street) {
		return AddressEmbeddable.create().withAddressType(type).withStreet(street).withPostalCode("85230").withCity("Sundsvall");
	}

	private Map<String, Object> storedProfile() {
		return jdbcTemplate.queryForMap("select * from enterprise_profile where customer_id = ?", customerId);
	}

	private List<String> workplaceIds() {
		return jdbcTemplate.queryForList("select id from enterprise_workplace where customer_id = ? order by ordinal", String.class, customerId);
	}

	private List<String> contactIds() {
		return jdbcTemplate.queryForList("select id from contact where customer_id = ? order by id", String.class, customerId);
	}

	private List<String> officerNames() {
		return jdbcTemplate.queryForList("select name from contact where customer_id = ? and source = 'LEGAL_ENTITY' order by name", String.class, customerId);
	}
}
