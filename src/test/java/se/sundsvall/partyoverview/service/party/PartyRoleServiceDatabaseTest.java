package se.sundsvall.partyoverview.service.party;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.partyoverview.api.model.PartyRole;
import se.sundsvall.partyoverview.integration.db.PartyRoleRepository;
import se.sundsvall.partyoverview.integration.db.model.PartyRoleEntity;
import se.sundsvall.partyoverview.integration.db.model.RoleClassification;
import se.sundsvall.partyoverview.integration.db.transaction.DeadlockRetry;
import se.sundsvall.partyoverview.integration.rabbitmq.configuration.SourceProperties;

import static java.time.OffsetDateTime.now;
import static java.time.temporal.ChronoUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.CUSTOMER;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.IGNORED;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.UNCLASSIFIED;

@DataJpaTest
@AutoConfigureTestDatabase(replace = NONE)
@ActiveProfiles("junit")
@Import(DeadlockRetry.class)
@Transactional(propagation = NOT_SUPPORTED)
class PartyRoleServiceDatabaseTest {

	private static final String MUNICIPALITY_ID = "1442";
	private static final String CASE_DATA = "CASE_DATA";
	private static final String SUPPORT_MANAGEMENT = "SUPPORT_MANAGEMENT";

	@Autowired
	private PartyRoleRepository partyRoleRepository;

	@Autowired
	private DeadlockRetry deadlockRetry;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private PartyRoleService service;

	@BeforeEach
	void setup() {
		service = new PartyRoleService(partyRoleRepository, deadlockRetry, new SourceProperties("queue", Set.of(CASE_DATA), ".dlq"));
	}

	@AfterEach
	void tearDown() {
		jdbcTemplate.update("delete from party_role where municipality_id = ?", MUNICIPALITY_ID);
	}

	@Test
	void replaceOverwritesExistingRoles() {
		final var unclassified = partyRoleRepository.saveAndFlush(partyRole(CASE_DATA, "Applicant", UNCLASSIFIED));
		partyRoleRepository.saveAndFlush(partyRole(CASE_DATA, "OLD", IGNORED));
		jdbcTemplate.update("update party_role set created = '2020-01-01' where municipality_id = ?", MUNICIPALITY_ID);

		service.replacePartyRoles(MUNICIPALITY_ID, CASE_DATA, List.of(PartyRole.create().withRole("APPLICANT").withClassification("CUSTOMER")), "joe01doe");

		assertThat(findAll()).singleElement().satisfies(stored -> {
			assertThat(stored.getId()).isNotEqualTo(unclassified.getId());
			assertThat(stored.getRole()).isEqualTo("APPLICANT");
			assertThat(stored.getClassification()).isEqualTo(CUSTOMER);
			assertThat(stored.getCreated()).isCloseTo(now(), within(30, SECONDS));
			assertThat(stored.getCreatedBy()).isEqualTo("joe01doe");
		});
	}

	@Test
	void replaceWithEmptyListRemovesOnlyTheSourcesRoles() {
		partyRoleRepository.saveAndFlush(partyRole(CASE_DATA, "APPLICANT", CUSTOMER));
		partyRoleRepository.saveAndFlush(partyRole(CASE_DATA, "NEW", UNCLASSIFIED));
		partyRoleRepository.saveAndFlush(partyRole(SUPPORT_MANAGEMENT, "APPLICANT", CUSTOMER));

		service.replacePartyRoles(MUNICIPALITY_ID, CASE_DATA, List.of(), "joe01doe");

		assertThat(findAll()).extracting(PartyRoleEntity::getSource).containsExactly(SUPPORT_MANAGEMENT);
	}

	@Test
	void getPartyRolesOfSourceInTheOrderOfTheUniqueKey() {
		partyRoleRepository.saveAndFlush(partyRole(CASE_DATA, "b_role", CUSTOMER).withNamespace("NS_B"));
		partyRoleRepository.saveAndFlush(partyRole(CASE_DATA, "A_ROLE", CUSTOMER).withNamespace("ns_b"));
		partyRoleRepository.saveAndFlush(partyRole(CASE_DATA, "Z_ROLE", IGNORED).withNamespace("NS_A"));
		partyRoleRepository.saveAndFlush(partyRole(CASE_DATA, "Y_ROLE", UNCLASSIFIED));
		partyRoleRepository.saveAndFlush(partyRole(CASE_DATA, "", IGNORED));
		partyRoleRepository.saveAndFlush(partyRole(SUPPORT_MANAGEMENT, "APPLICANT", CUSTOMER));

		assertThat(service.getPartyRoles(MUNICIPALITY_ID, CASE_DATA))
			.extracting(PartyRole::getNamespace, PartyRole::getRole)
			.containsExactly(
				tuple(null, ""),
				tuple(null, "Y_ROLE"),
				tuple("NS_A", "Z_ROLE"),
				tuple("ns_b", "A_ROLE"),
				tuple("NS_B", "b_role"));
	}

	private List<PartyRoleEntity> findAll() {
		return partyRoleRepository.findByMunicipalityIdOrderBySourceAscNamespaceKeyAscRoleKeyAsc(MUNICIPALITY_ID);
	}

	private static PartyRoleEntity partyRole(final String source, final String role, final RoleClassification classification) {
		return PartyRoleEntity.create()
			.withMunicipalityId(MUNICIPALITY_ID)
			.withSource(source)
			.withRole(role)
			.withClassification(classification);
	}
}
