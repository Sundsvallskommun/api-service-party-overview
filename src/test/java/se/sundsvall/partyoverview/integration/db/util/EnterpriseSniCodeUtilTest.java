package se.sundsvall.partyoverview.integration.db.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceSniCodeEntity;
import se.sundsvall.partyoverview.integration.legalentity.model.SniCode;
import se.sundsvall.partyoverview.integration.legalentity.model.Workplace;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.partyoverview.integration.legalentity.LegalEntityFixtures.scaLegalEntity;

class EnterpriseSniCodeUtilTest {

	@Test
	void givesScaForestProductsCodesWithTheMainBusinessFirst() {
		final var result = EnterpriseSniCodeUtil.of(shuffled(rowsOf(scaLegalEntity().profile().workplaces())));

		assertThat(result).extracting(SniCode::code).containsExactly("70100", "72190", "86212", "91012");
		assertThat(result.getFirst().name()).isEqualTo("Verksamheter som utövas av huvudkontor");
	}

	@Test
	void ordersByTheLargestWorkplaceWithTheCodeWhenThereIsNoMainWorkplace() {
		final var rows = new ArrayList<EnterpriseWorkplaceSniCodeEntity>();
		rows.addAll(rows(workplace(0, false, "3"), "11111", "22222"));
		rows.addAll(rows(workplace(1, false, "5"), "33333", "11111"));

		assertThat(EnterpriseSniCodeUtil.of(shuffled(rows))).extracting(SniCode::code).containsExactly("11111", "33333", "22222");
	}

	@Test
	void takesTheCodesOfSeveralMainWorkplacesInLegalEntitysOrder() {
		final var rows = new ArrayList<EnterpriseWorkplaceSniCodeEntity>();
		rows.addAll(rows(workplace(0, true, "1"), "55555"));
		rows.addAll(rows(workplace(1, false, "9"), "99999"));
		rows.addAll(rows(workplace(2, true, "1"), "44444", "55555"));

		assertThat(EnterpriseSniCodeUtil.of(shuffled(rows))).extracting(SniCode::code).containsExactly("55555", "44444", "99999");
	}

	@Test
	void countsASizeClassThatIsMissingOrNotANumberAsTheSmallest() {
		final var rows = new ArrayList<EnterpriseWorkplaceSniCodeEntity>();
		rows.addAll(rows(workplace(0, false, null), "10000"));
		rows.addAll(rows(workplace(1, false, "abc"), "20000"));
		rows.addAll(rows(workplace(2, false, "1"), "30000"));
		rows.addAll(rows(workplace(3, false, " 2 "), "40000"));
		rows.addAll(rows(workplace(4, false, " "), "05000"));

		assertThat(EnterpriseSniCodeUtil.of(shuffled(rows))).extracting(SniCode::code).containsExactly("40000", "30000", "05000", "10000", "20000");
	}

	@Test
	void takesEachCodeOnceWithTheFirstNameInLegalEntitysOrder() {
		final var first = workplace(0, false, "2");
		final var second = workplace(1, false, "2");
		final var rows = List.of(
			EnterpriseWorkplaceSniCodeEntity.create().withWorkplace(second).withOrdinal(0).withSniCode("70100").withName("Second"),
			EnterpriseWorkplaceSniCodeEntity.create().withWorkplace(first).withOrdinal(0).withSniCode("70100"),
			EnterpriseWorkplaceSniCodeEntity.create().withWorkplace(first).withOrdinal(1).withSniCode("70100").withName("First"));

		assertThat(EnterpriseSniCodeUtil.of(rows)).containsExactly(new SniCode("70100", "First"));
	}

	@Test
	void skipsRowsWithoutCodeOrWorkplace() {
		final var rows = new ArrayList<EnterpriseWorkplaceSniCodeEntity>();
		rows.add(null);
		rows.add(EnterpriseWorkplaceSniCodeEntity.create().withSniCode("70100"));
		rows.add(EnterpriseWorkplaceSniCodeEntity.create().withWorkplace(workplace(0, true, "1")).withSniCode(" "));

		assertThat(EnterpriseSniCodeUtil.of(rows)).isEmpty();
		assertThat(EnterpriseSniCodeUtil.of(List.of())).isEmpty();
	}

	private static List<EnterpriseWorkplaceSniCodeEntity> rowsOf(final List<Workplace> workplaces) {
		final var rows = new ArrayList<EnterpriseWorkplaceSniCodeEntity>();
		for (var i = 0; i < workplaces.size(); i++) {
			final var workplace = workplaces.get(i);
			final var entity = workplace(i, workplace.mainWorkplace(), workplace.employeeSizeCode());
			for (var j = 0; j < workplace.sniCodes().size(); j++) {
				final var sniCode = workplace.sniCodes().get(j);
				rows.add(EnterpriseWorkplaceSniCodeEntity.create().withWorkplace(entity).withOrdinal(j).withSniCode(sniCode.code()).withName(sniCode.name()));
			}
		}
		return rows;
	}

	private static List<EnterpriseWorkplaceSniCodeEntity> rows(final EnterpriseWorkplaceEntity workplace, final String... codes) {
		final var rows = new ArrayList<EnterpriseWorkplaceSniCodeEntity>();
		for (var j = 0; j < codes.length; j++) {
			rows.add(EnterpriseWorkplaceSniCodeEntity.create().withWorkplace(workplace).withOrdinal(j).withSniCode(codes[j]).withName("Name of " + codes[j]));
		}
		return rows;
	}

	private static EnterpriseWorkplaceEntity workplace(final int ordinal, final boolean mainWorkplace, final String employeeSizeCode) {
		return EnterpriseWorkplaceEntity.create().withOrdinal(ordinal).withMainWorkplace(mainWorkplace).withEmployeeSizeCode(employeeSizeCode);
	}

	/**
	 * The rows come in any order from the database, so the order must come from the ordinals.
	 */
	private static List<EnterpriseWorkplaceSniCodeEntity> shuffled(final List<EnterpriseWorkplaceSniCodeEntity> rows) {
		final var copy = new ArrayList<>(rows);
		Collections.shuffle(copy, new Random(42));
		return copy;
	}
}
