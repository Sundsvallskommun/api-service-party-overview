package se.sundsvall.partyoverview.service.util;

import org.junit.jupiter.api.Test;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.AddressType;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

class ColumnValueUtilTest {

	private static final String SMILE = "😀";

	@Test
	void fitTrimsAndMakesBlankNull() {
		assertThat(ColumnValueUtil.fit(null, 5)).isNull();
		assertThat(ColumnValueUtil.fit("   ", 5)).isNull();
		assertThat(ColumnValueUtil.fit("  abc  ", 5)).isEqualTo("abc");
		assertThat(ColumnValueUtil.fit(" abcdefg ", 5)).isEqualTo("abcde");
	}

	@Test
	void shortenCountsCharactersAndNeverSplitsOne() {
		assertThat(ColumnValueUtil.shorten(null, 2)).isNull();
		assertThat(ColumnValueUtil.shorten("ab", 2)).isEqualTo("ab");
		assertThat(ColumnValueUtil.shorten("a" + SMILE + "b", 2)).isEqualTo("a" + SMILE);
		assertThat(ColumnValueUtil.shorten(SMILE + SMILE + SMILE, 2)).isEqualTo(SMILE + SMILE);
	}

	@Test
	void fitBytesCountsBytesInUtf8() {
		assertThat(ColumnValueUtil.fitBytes(null, 4)).isNull();
		assertThat(ColumnValueUtil.fitBytes(" ", 4)).isNull();
		assertThat(ColumnValueUtil.fitBytes(" åäö ", 6)).isEqualTo("åäö");
		assertThat(ColumnValueUtil.fitBytes("åäö", 5)).isEqualTo("åä");
		assertThat(ColumnValueUtil.fitBytes("a" + SMILE, 4)).isEqualTo("a");
		assertThat(ColumnValueUtil.fitBytes("a".repeat(70_000), 65_535).getBytes(UTF_8)).hasSize(65_535);
	}

	@Test
	void fitAddressFitsEachField() {
		final var address = AddressEmbeddable.create()
			.withAddressType(AddressType.POSTAL_ADDRESS)
			.withCareOf(" c/o " + "c".repeat(300))
			.withStreet("s".repeat(300))
			.withPostalCode(" 851 85 " + "9".repeat(20))
			.withCity("  ")
			.withCountry(" Sverige ");

		final var fitted = ColumnValueUtil.fitAddress(address);

		assertThat(fitted.getAddressType()).isEqualTo(AddressType.POSTAL_ADDRESS);
		assertThat(fitted.getCareOf()).hasSize(255).startsWith("c/o ");
		assertThat(fitted.getStreet()).hasSize(255);
		assertThat(fitted.getPostalCode()).isEqualTo("851 85 999999999");
		assertThat(fitted.getCity()).isNull();
		assertThat(fitted.getCountry()).isEqualTo("Sverige");
		assertThat(address.getStreet()).hasSize(300);
	}
}
