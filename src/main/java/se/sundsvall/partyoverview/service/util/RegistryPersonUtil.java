package se.sundsvall.partyoverview.service.util;

import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;
import se.sundsvall.partyoverview.integration.db.RegistryPersonRepository;
import se.sundsvall.partyoverview.integration.db.model.RegistryPersonEntity;

import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;

/**
 * Reads the persons in {@code registry_person} that customers and contact rows point at.
 */
public final class RegistryPersonUtil {

	private RegistryPersonUtil() {}

	/**
	 * Reads the persons with one query, or none when there is no partyId.
	 *
	 * @param  registryPersonRepository the repository to read with
	 * @param  registryPartyIds         the persons' partyIds, where null is left out
	 * @return                          the persons that have a row, by partyId
	 */
	public static Map<String, RegistryPersonEntity> readByPartyId(final RegistryPersonRepository registryPersonRepository, final Stream<String> registryPartyIds) {
		final var partyIds = registryPartyIds.filter(Objects::nonNull).collect(toSet());
		if (partyIds.isEmpty()) {
			return Map.of();
		}
		return registryPersonRepository.findByPartyIdIn(partyIds).stream()
			.collect(toMap(RegistryPersonEntity::getPartyId, Function.identity()));
	}
}
