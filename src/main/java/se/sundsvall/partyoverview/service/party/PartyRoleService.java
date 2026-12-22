package se.sundsvall.partyoverview.service.party;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.partyoverview.api.model.PartyRole;
import se.sundsvall.partyoverview.api.model.SourcePartyRoles;
import se.sundsvall.partyoverview.integration.db.PartyRoleRepository;
import se.sundsvall.partyoverview.integration.db.transaction.DeadlockRetry;
import se.sundsvall.partyoverview.integration.rabbitmq.configuration.SourceProperties;

import static java.util.Optional.ofNullable;
import static java.util.stream.Collectors.counting;
import static java.util.stream.Collectors.groupingBy;
import static se.sundsvall.partyoverview.service.mapper.PartyRoleMapper.toPartyRoleEntity;
import static se.sundsvall.partyoverview.service.mapper.PartyRoleMapper.toPartyRoles;
import static se.sundsvall.partyoverview.service.mapper.PartyRoleMapper.toSourcePartyRoles;

/**
 * Reads and replaces the classification of the sources' role codes.
 */
@Service
public class PartyRoleService {

	private static final String UNKNOWN_SOURCE = "Unknown source '%s'";
	private static final String DUPLICATE_ROLES = "The same role occurs more than once with the same namespace, regardless of case: %s";

	private final PartyRoleRepository partyRoleRepository;
	private final DeadlockRetry deadlockRetry;
	private final SourceProperties sourceProperties;

	public PartyRoleService(final PartyRoleRepository partyRoleRepository, final DeadlockRetry deadlockRetry, final SourceProperties sourceProperties) {
		this.partyRoleRepository = partyRoleRepository;
		this.deadlockRetry = deadlockRetry;
		this.sourceProperties = sourceProperties;
	}

	/**
	 * @param  municipalityId the municipality
	 * @return                all roles in the municipality, also the unclassified ones, grouped by source
	 */
	public List<SourcePartyRoles> getPartyRoles(final String municipalityId) {
		return toSourcePartyRoles(partyRoleRepository.findByMunicipalityIdOrderBySourceAscNamespaceKeyAscRoleKeyAsc(municipalityId));
	}

	/**
	 * Reads the roles of one source in the form that {@link #replacePartyRoles} takes. A source in
	 * {@code integration.sources} without roles gives an empty list. A removed source that left roles gives them, so
	 * that they can be read before they are removed.
	 *
	 * @param  municipalityId   the municipality
	 * @param  source           the source
	 * @return                  the source's roles, also the unclassified ones, by namespace with the roles without
	 *                          namespace first, and then by role regardless of case
	 * @throws ThrowableProblem 404 when the source is not in {@code integration.sources} and has no roles
	 */
	public List<PartyRole> getPartyRoles(final String municipalityId, final String source) {
		final var roles = partyRoleRepository.findByMunicipalityIdAndSourceOrderByNamespaceKeyAscRoleKeyAsc(municipalityId, source);
		if (roles.isEmpty() && !sourceProperties.sources().contains(source)) {
			throw Problem.notFound(UNKNOWN_SOURCE.formatted(source));
		}
		return toPartyRoles(roles);
	}

	/**
	 * Replaces all roles of the source in the municipality, also the unclassified ones. An empty list removes them all.
	 * <p>
	 * The roles are deleted and created in one transaction, which is run again if it fails on a deadlock. Must therefore be
	 * called outside a transaction. A source that is missing from {@code integration.sources} gives 400 Bad Request,
	 * unless the list is empty: that only deletes, so it removes the roles that a source left when it was removed from the
	 * configuration. A role that occurs twice with the same namespace also gives 400 Bad Request. Nothing is changed on
	 * 400.
	 *
	 * @param municipalityId the municipality
	 * @param source         the source
	 * @param partyRoles     the new roles, which are valid according to the constraints of {@link PartyRole}
	 * @param sentBy         the caller, saved on every role
	 */
	public void replacePartyRoles(final String municipalityId, final String source, final List<PartyRole> partyRoles, final String sentBy) {
		if (!partyRoles.isEmpty()) {
			verifyKnownSource(source);
		}
		verifyNoDuplicates(partyRoles);

		deadlockRetry.execute(() -> {
			partyRoleRepository.deleteAllByMunicipalityIdAndSource(municipalityId, source);
			// Mapped in every attempt, since the entities of a failed attempt already have ids and would be merged
			return partyRoleRepository.saveAllAndFlush(partyRoles.stream()
				.map(partyRole -> toPartyRoleEntity(municipalityId, source, partyRole, sentBy))
				.toList());
		});
	}

	private void verifyKnownSource(final String source) {
		if (!sourceProperties.sources().contains(source)) {
			throw Problem.badRequest(UNKNOWN_SOURCE.formatted(source));
		}
	}

	private static void verifyNoDuplicates(final List<PartyRole> partyRoles) {
		final var duplicates = partyRoles.stream()
			.collect(groupingBy(RoleKey::of, LinkedHashMap::new, counting()))
			.entrySet().stream()
			.filter(entry -> entry.getValue() > 1)
			.map(entry -> entry.getKey().describe())
			.toList();
		if (!duplicates.isEmpty()) {
			throw Problem.badRequest(DUPLICATE_ROLES.formatted(duplicates));
		}
	}

	/**
	 * What makes a role unique within a source: the namespace and the trimmed role, both regardless of case, as in the
	 * unique key of {@code party_role}.
	 */
	private record RoleKey(String namespace, String role) {

		private static RoleKey of(final PartyRole partyRole) {
			return new RoleKey(
				ofNullable(partyRole.getNamespace()).orElse("").toLowerCase(Locale.ROOT),
				partyRole.getRole().strip().toLowerCase(Locale.ROOT));
		}

		private String describe() {
			if (namespace.isEmpty()) {
				return "'%s'".formatted(role);
			}
			return "'%s' (namespace '%s')".formatted(role, namespace);
		}
	}
}
