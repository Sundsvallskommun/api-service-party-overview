package se.sundsvall.partyoverview.service.util;

import org.junit.jupiter.api.Test;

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
}
