package se.sundsvall.partyoverview.service.mapper;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import se.sundsvall.partyoverview.api.model.PartyRole;
import se.sundsvall.partyoverview.api.model.SourcePartyRoles;
import se.sundsvall.partyoverview.integration.db.model.PartyRoleEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.CONTACT_PERSON;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.CUSTOMER;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.IGNORED;
import static se.sundsvall.partyoverview.integration.db.model.RoleClassification.UNCLASSIFIED;

class PartyRoleMapperTest {

	@Test
	void toPartyRoleEntity() {
		final var partyRole = PartyRole.create().withNamespace("CONTACTCENTER").withRole("APPLICANT").withClassification("CONTACT_PERSON");

		final var entity = PartyRoleMapper.toPartyRoleEntity("2281", "CASE_DATA", partyRole, "joe01doe");

		assertThat(entity).isEqualTo(PartyRoleEntity.create()
			.withMunicipalityId("2281")
			.withSource("CASE_DATA")
			.withNamespace("CONTACTCENTER")
			.withRole("APPLICANT")
			.withClassification(CONTACT_PERSON)
			.withCreatedBy("joe01doe"));
	}

	@ParameterizedTest
	@CsvSource({
		"'  Applicant ', 'Applicant'", "'   ', ''", "'', ''"
	})
	void toPartyRoleEntityTrimsRole(final String role, final String expected) {
		final var partyRole = PartyRole.create().withRole(role).withClassification("CUSTOMER");

		assertThat(PartyRoleMapper.toPartyRoleEntity("2281", "CASE_DATA", partyRole, "joe01doe").getRole()).isEqualTo(expected);
	}

	@Test
	void toSourcePartyRolesGroupsBySource() {
		final var entities = List.of(
			PartyRoleEntity.create().withSource("SUPPORT_MANAGEMENT").withRole("").withClassification(CUSTOMER),
			PartyRoleEntity.create().withSource("SUPPORT_MANAGEMENT").withNamespace("CONTACTCENTER").withRole("NEW").withClassification(UNCLASSIFIED),
			PartyRoleEntity.create().withSource("CASE_DATA").withRole("APPLICANT").withClassification(CUSTOMER));

		assertThat(PartyRoleMapper.toSourcePartyRoles(entities)).containsExactly(
			SourcePartyRoles.create().withSource("SUPPORT_MANAGEMENT").withRoles(List.of(
				PartyRole.create().withRole("").withClassification("CUSTOMER"),
				PartyRole.create().withNamespace("CONTACTCENTER").withRole("NEW").withClassification("UNCLASSIFIED"))),
			SourcePartyRoles.create().withSource("CASE_DATA").withRoles(List.of(
				PartyRole.create().withRole("APPLICANT").withClassification("CUSTOMER"))));
	}

	@Test
	void toPartyRolesKeepsTheOrder() {
		final var entities = List.of(
			PartyRoleEntity.create().withSource("CASE_DATA").withRole("").withClassification(IGNORED),
			PartyRoleEntity.create().withSource("CASE_DATA").withNamespace("CONTACTCENTER").withRole("NEW").withClassification(UNCLASSIFIED));

		assertThat(PartyRoleMapper.toPartyRoles(entities)).containsExactly(
			PartyRole.create().withRole("").withClassification("IGNORED"),
			PartyRole.create().withNamespace("CONTACTCENTER").withRole("NEW").withClassification("UNCLASSIFIED"));
	}

	@Test
	void toSourcePartyRolesWithoutRows() {
		assertThat(PartyRoleMapper.toSourcePartyRoles(List.of())).isEmpty();
	}
}
