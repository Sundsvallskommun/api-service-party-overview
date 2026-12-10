package se.sundsvall.partyoverview.service.enterprise;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceSniCodeEntity;
import se.sundsvall.partyoverview.integration.legalentity.model.SniCode;

import static java.util.Comparator.comparing;
import static java.util.Comparator.comparingInt;
import static java.util.Comparator.naturalOrder;
import static java.util.Comparator.reverseOrder;
import static org.apache.commons.lang3.StringUtils.isBlank;

/**
 * Works out a company's SNI codes from its workplaces' codes, since LegalEntity only gives the workplaces' codes.
 */
public final class EnterpriseSniCodes {

	private static final int UNKNOWN_SIZE = Integer.MIN_VALUE;
	private static final Comparator<EnterpriseWorkplaceSniCodeEntity> SAVED_ORDER = comparingInt((final EnterpriseWorkplaceSniCodeEntity row) -> row.getWorkplace().getOrdinal())
		.thenComparingInt(EnterpriseWorkplaceSniCodeEntity::getOrdinal);

	private EnterpriseSniCodes() {}

	/**
	 * Each code comes once. The codes of the main workplace come first, in LegalEntity's order, and when there are
	 * several main workplaces, in their order. The other codes come after, ordered by the size class of the largest
	 * workplace that has the code, the largest first, and then by code. A size class that is missing or not a number is
	 * the smallest. A code's name is the first one in LegalEntity's order that is not null.
	 *
	 * @param  rows a company's saved SNI codes, with their workplaces
	 * @return      the company's codes, its main business first
	 */
	public static List<SniCode> of(final Collection<EnterpriseWorkplaceSniCodeEntity> rows) {
		final var ordered = rows.stream()
			.filter(Objects::nonNull)
			.filter(row -> row.getWorkplace() != null && !isBlank(row.getSniCode()))
			.sorted(SAVED_ORDER)
			.toList();

		final var names = new LinkedHashMap<String, String>();
		final var largestSize = new HashMap<String, Integer>();
		ordered.forEach(row -> {
			names.putIfAbsent(row.getSniCode(), row.getName());
			largestSize.merge(row.getSniCode(), sizeOf(row.getWorkplace()), Math::max);
		});

		final var mainCodes = ordered.stream()
			.filter(row -> row.getWorkplace().isMainWorkplace())
			.map(EnterpriseWorkplaceSniCodeEntity::getSniCode)
			.distinct()
			.toList();
		final Comparator<String> largestSizeFirst = comparing(largestSize::get, reverseOrder());
		final var otherCodes = names.keySet().stream()
			.filter(code -> !mainCodes.contains(code))
			.sorted(largestSizeFirst.thenComparing(naturalOrder()))
			.toList();

		return Stream.concat(mainCodes.stream(), otherCodes.stream())
			.map(code -> new SniCode(code, names.get(code)))
			.toList();
	}

	private static int sizeOf(final EnterpriseWorkplaceEntity workplace) {
		final var code = workplace.getEmployeeSizeCode();
		if (isBlank(code)) {
			return UNKNOWN_SIZE;
		}
		try {
			return Integer.parseInt(code.strip());
		} catch (final NumberFormatException _) {
			return UNKNOWN_SIZE;
		}
	}
}
