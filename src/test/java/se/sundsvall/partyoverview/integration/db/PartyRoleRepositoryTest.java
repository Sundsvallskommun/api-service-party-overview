package se.sundsvall.partyoverview.integration.db;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;
import se.sundsvall.partyoverview.integration.db.PartyRoleRepository.SourceRoleCount;
import se.sundsvall.partyoverview.integration.db.model.PartyRoleEntity;
import se.sundsvall.partyoverview.integration.db.model.RoleClassification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.CUSTOMER;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.IGNORED;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.UNCLASSIFIED;

@DataJpaTest
@AutoConfigureTestDatabase(replace = NONE)
@ActiveProfiles("junit")
class PartyRoleRepositoryTest {

	private static final String MUNICIPALITY_ID = "1440";
	private static final String OTHER_MUNICIPALITY_ID = "1441";
	private static final String CASE_DATA = "CASE_DATA";
	private static final String SUPPORT_MANAGEMENT = "SUPPORT_MANAGEMENT";

	@Autowired
	private PartyRoleRepository partyRoleRepository;

	@Test
	void findSortsBySourceNamespaceAndRole() {
		partyRoleRepository.saveAllAndFlush(List.of(
			partyRole(MUNICIPALITY_ID, SUPPORT_MANAGEMENT, "NS_A", "B", CUSTOMER),
			partyRole(MUNICIPALITY_ID, SUPPORT_MANAGEMENT, null, "C", CUSTOMER),
			partyRole(MUNICIPALITY_ID, SUPPORT_MANAGEMENT, "NS_A", "a", CUSTOMER),
			partyRole(MUNICIPALITY_ID, CASE_DATA, null, "Z", CUSTOMER),
			partyRole(OTHER_MUNICIPALITY_ID, CASE_DATA, null, "A", CUSTOMER)));

		assertThat(partyRoleRepository.findByMunicipalityIdOrderBySourceAscNamespaceKeyAscRoleKeyAsc(MUNICIPALITY_ID))
			.extracting(PartyRoleEntity::getSource, PartyRoleEntity::getNamespace, PartyRoleEntity::getRole)
			.containsExactly(
				tuple(CASE_DATA, null, "Z"),
				tuple(SUPPORT_MANAGEMENT, null, "C"),
				tuple(SUPPORT_MANAGEMENT, "NS_A", "a"),
				tuple(SUPPORT_MANAGEMENT, "NS_A", "B"));
	}

	@Test
	void deleteRemovesOnlyTheSourceInTheMunicipality() {
		partyRoleRepository.saveAllAndFlush(List.of(
			partyRole(MUNICIPALITY_ID, CASE_DATA, null, "A", CUSTOMER),
			partyRole(MUNICIPALITY_ID, CASE_DATA, "NS_A", "B", UNCLASSIFIED),
			partyRole(MUNICIPALITY_ID, SUPPORT_MANAGEMENT, null, "C", CUSTOMER),
			partyRole(OTHER_MUNICIPALITY_ID, CASE_DATA, null, "D", CUSTOMER)));

		partyRoleRepository.deleteAllByMunicipalityIdAndSource(MUNICIPALITY_ID, CASE_DATA);

		assertThat(rolesIn(MUNICIPALITY_ID)).containsExactly("C");
		assertThat(rolesIn(OTHER_MUNICIPALITY_ID)).containsExactly("D");
	}

	/**
	 * Hibernate flushes inserts before the deletes of entities, so a delete that is not run at once would make the insert
	 * fail on the unique key.
	 */
	@Test
	void deletedRoleCanBeCreatedAgainInTheSameTransaction() {
		partyRoleRepository.saveAndFlush(partyRole(MUNICIPALITY_ID, CASE_DATA, null, "APPLICANT", UNCLASSIFIED));

		partyRoleRepository.deleteAllByMunicipalityIdAndSource(MUNICIPALITY_ID, CASE_DATA);
		partyRoleRepository.saveAllAndFlush(List.of(partyRole(MUNICIPALITY_ID, CASE_DATA, null, "applicant", CUSTOMER)));

		assertThat(rolesIn(MUNICIPALITY_ID)).containsExactly("applicant");
	}

	@Test
	void countsPerMunicipalityAndSource() {
		partyRoleRepository.saveAllAndFlush(List.of(
			partyRole(MUNICIPALITY_ID, SUPPORT_MANAGEMENT, null, "A", UNCLASSIFIED),
			partyRole(MUNICIPALITY_ID, SUPPORT_MANAGEMENT, "NS_A", "A", UNCLASSIFIED),
			partyRole(MUNICIPALITY_ID, SUPPORT_MANAGEMENT, null, "B", IGNORED),
			partyRole(MUNICIPALITY_ID, CASE_DATA, null, "A", CUSTOMER),
			partyRole(OTHER_MUNICIPALITY_ID, CASE_DATA, null, "A", UNCLASSIFIED)));

		assertThat(partyRoleRepository.countPerMunicipalityAndSource(UNCLASSIFIED))
			.filteredOn(count -> List.of(MUNICIPALITY_ID, OTHER_MUNICIPALITY_ID).contains(count.getMunicipalityId()))
			.extracting(SourceRoleCount::getMunicipalityId, SourceRoleCount::getSource, SourceRoleCount::getRoleCount)
			.containsExactly(
				tuple(MUNICIPALITY_ID, SUPPORT_MANAGEMENT, 2L),
				tuple(OTHER_MUNICIPALITY_ID, CASE_DATA, 1L));
	}

	private List<String> rolesIn(final String municipalityId) {
		return partyRoleRepository.findByMunicipalityIdOrderBySourceAscNamespaceKeyAscRoleKeyAsc(municipalityId).stream()
			.map(PartyRoleEntity::getRole)
			.toList();
	}

	private static PartyRoleEntity partyRole(final String municipalityId, final String source, final String namespace, final String role,
		final RoleClassification classification) {
		return PartyRoleEntity.create()
			.withMunicipalityId(municipalityId)
			.withSource(source)
			.withNamespace(namespace)
			.withRole(role)
			.withClassification(classification);
	}
}
