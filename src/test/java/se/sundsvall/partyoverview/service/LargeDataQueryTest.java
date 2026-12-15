package se.sundsvall.partyoverview.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.partyoverview.integration.db.CustomerRepository;
import se.sundsvall.partyoverview.integration.db.RecordingStatementInspector;
import se.sundsvall.partyoverview.service.enterprise.EnterpriseProfileReader;
import se.sundsvall.partyoverview.service.protection.ProtectionService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;

/**
 * Counts the queries for a company with thousands of workplaces and for the recalculation of many customers' protection
 * levels, so that a query per workplace, or more than one query per table and customer, shows.
 */
@DataJpaTest(properties = "spring.jpa.properties.hibernate.session_factory.statement_inspector=se.sundsvall.partyoverview.integration.db.RecordingStatementInspector")
@AutoConfigureTestDatabase(replace = NONE)
@ActiveProfiles("junit")
@Import({
	EnterpriseProfileReader.class, ProtectionService.class
})
@Transactional(propagation = NOT_SUPPORTED)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LargeDataQueryTest {

	private static final String MUNICIPALITY_ID = "2264";
	private static final int WORKPLACES = 3_000;
	private static final int SNI_CODES_PER_WORKPLACE = 2;
	private static final int CUSTOMERS = 200;
	private static final int ENGAGEMENTS_PER_CUSTOMER = 20;

	private final String companyId = uuid();
	private final List<String> customerIds = new ArrayList<>();

	@Autowired
	private EnterpriseProfileReader enterpriseProfileReader;

	@Autowired
	private ProtectionService protectionService;

	@Autowired
	private CustomerRepository customerRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@BeforeAll
	void insertData() {
		insertCustomer(companyId, "ENTERPRISE", null);
		jdbcTemplate.update("insert into enterprise_profile (customer_id, fetched, content_hash, created) values (?, now(6), 'hash', now(6))", companyId);
		insertWorkplaces();
		IntStream.range(0, CUSTOMERS).forEach(_ -> {
			final var customerId = uuid();
			final var registryPartyId = uuid();
			jdbcTemplate.update("insert into registry_person (id, party_id, municipality_id, protection, created) values (?, ?, ?, 'NONE', now(6))", uuid(), registryPartyId,
				MUNICIPALITY_ID);
			insertCustomer(customerId, "PRIVATE", registryPartyId);
			jdbcTemplate.update("insert into customer_asserted_protection (id, customer_id, source, protection, created) values (?, ?, 'CASE_DATA', 'SECRECY_MARKING', now(6))",
				uuid(), customerId);
			insertEngagements(customerId);
			customerIds.add(customerId);
		});
		jdbcTemplate.execute("analyze table customer, engagement, customer_asserted_protection, registry_person, enterprise_workplace, enterprise_workplace_sni_code");
	}

	@AfterAll
	void deleteData() {
		customerIds.forEach(customerId -> jdbcTemplate.update("delete from customer where id = ?", customerId));
		jdbcTemplate.update("delete from customer where id = ?", companyId);
		jdbcTemplate.update("delete from registry_person where municipality_id = ?", MUNICIPALITY_ID);
	}

	@BeforeEach
	void clearStatements() {
		RecordingStatementInspector.clear();
	}

	@Test
	void theSniCodesOfACompanyWithThousandsOfWorkplacesAreReadWithOneQuery() {
		read(() -> assertThat(enterpriseProfileReader.readProfile(companyId)).hasValueSatisfying(profile -> assertThat(profile.getSniCodes()).hasSize(WORKPLACES + 1)));

		assertThat(RecordingStatementInspector.selectsFrom("enterprise_workplace_sni_code")).hasSize(1);
		assertThat(RecordingStatementInspector.selectsFrom("enterprise_workplace")).isEmpty();
	}

	@Test
	void theRecalculationReadsEachCustomersLevelsWithAtMostOneQueryPerTable() {
		read(() -> {
			final var customers = customerRepository.findAllById(customerIds);
			RecordingStatementInspector.clear();

			customers.forEach(protectionService::recalculate);

			assertThat(customers).allSatisfy(customer -> assertThat(customer.getProtectionLevel()).isEqualTo(SECRECY_MARKING));
		});

		List.of("customer_asserted_protection", "engagement", "registry_person")
			.forEach(table -> assertThat(RecordingStatementInspector.selectsFrom(table)).as(table).isNotEmpty().hasSizeLessThanOrEqualTo(CUSTOMERS));
	}

	private void read(final Runnable read) {
		final var template = new TransactionTemplate(transactionManager);
		template.setReadOnly(true);
		template.executeWithoutResult(_ -> read.run());
	}

	private void insertCustomer(final String id, final String partyType, final String registryPartyId) {
		jdbcTemplate.update("""
			insert into customer (id, municipality_id, party_id, party_type, protection_level, registry_party_id, registry_party_unknown, created)
			values (?, ?, ?, ?, 'NONE', ?, false, now(6))""", id, MUNICIPALITY_ID, uuid(), partyType, registryPartyId);
	}

	/**
	 * Each workplace has a code of its own and a code that every workplace has, so the company has one code more than it
	 * has workplaces.
	 */
	private void insertWorkplaces() {
		final var workplaceIds = IntStream.range(0, WORKPLACES).mapToObj(_ -> uuid()).toList();
		jdbcTemplate.batchUpdate("""
			insert into enterprise_workplace (id, customer_id, name, ordinal, main_workplace, employee_size_code, created)
			values (?, ?, ?, ?, ?, '3', now(6))""",
			IntStream.range(0, WORKPLACES).mapToObj(i -> new Object[] {
				workplaceIds.get(i), companyId, "Workplace " + i, i, i == 0
			}).toList());
		jdbcTemplate.batchUpdate("""
			insert into enterprise_workplace_sni_code (id, workplace_id, ordinal, sni_code, created)
			values (?, ?, ?, ?, now(6))""",
			IntStream.range(0, WORKPLACES * SNI_CODES_PER_WORKPLACE).mapToObj(i -> new Object[] {
				uuid(), workplaceIds.get(i / SNI_CODES_PER_WORKPLACE), i % SNI_CODES_PER_WORKPLACE, i % SNI_CODES_PER_WORKPLACE == 0 ? "62010" : "%05d".formatted(i / SNI_CODES_PER_WORKPLACE)
			}).toList());
	}

	private void insertEngagements(final String customerId) {
		jdbcTemplate.batchUpdate("""
			insert into engagement (id, customer_id, municipality_id, object_type, source, object_id, source_modified, party_protection, created)
			values (?, ?, ?, 'ERRAND', 'CASE_DATA', ?, now(6), ?, now(6))""",
			IntStream.range(0, ENGAGEMENTS_PER_CUSTOMER).mapToObj(i -> new Object[] {
				uuid(), customerId, MUNICIPALITY_ID, uuid(), i == 0 ? "SECRECY_MARKING" : null
			}).toList());
	}

	private static String uuid() {
		return UUID.randomUUID().toString();
	}
}
