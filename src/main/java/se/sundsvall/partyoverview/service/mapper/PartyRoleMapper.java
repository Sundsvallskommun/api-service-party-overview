package se.sundsvall.partyoverview.service.mapper;

import java.util.LinkedHashMap;
import java.util.List;
import se.sundsvall.partyoverview.api.model.PartyRole;
import se.sundsvall.partyoverview.api.model.SourcePartyRoles;
import se.sundsvall.partyoverview.integration.db.model.PartyRoleEntity;
import se.sundsvall.partyoverview.integration.db.model.RoleClassification;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;

public final class PartyRoleMapper {

	private PartyRoleMapper() {}

	/**
	 * Maps a role to a new row. The role is trimmed, so a blank role becomes the empty role, which classifies parties
	 * without roles.
	 */
	public static PartyRoleEntity toPartyRoleEntity(final String municipalityId, final String source, final PartyRole partyRole, final String createdBy) {
		return PartyRoleEntity.create()
			.withMunicipalityId(municipalityId)
			.withSource(source)
			.withNamespace(partyRole.getNamespace())
			.withRole(partyRole.getRole().strip())
			.withClassification(RoleClassification.valueOf(partyRole.getClassification()))
			.withCreatedBy(createdBy);
	}

	/**
	 * Groups the rows by source. The sources, and the roles of each source, keep the order of the rows.
	 */
	public static List<SourcePartyRoles> toSourcePartyRoles(final List<PartyRoleEntity> entities) {
		return entities.stream()
			.collect(groupingBy(PartyRoleEntity::getSource, LinkedHashMap::new, mapping(PartyRoleMapper::toPartyRole, toList())))
			.entrySet().stream()
			.map(entry -> SourcePartyRoles.create().withSource(entry.getKey()).withRoles(entry.getValue()))
			.toList();
	}

	/**
	 * Maps the rows of one source, in the order of the rows.
	 */
	public static List<PartyRole> toPartyRoles(final List<PartyRoleEntity> entities) {
		return entities.stream()
			.map(PartyRoleMapper::toPartyRole)
			.toList();
	}

	private static PartyRole toPartyRole(final PartyRoleEntity entity) {
		return PartyRole.create()
			.withNamespace(entity.getNamespace())
			.withRole(entity.getRole())
			.withClassification(entity.getClassification().name());
	}
}
