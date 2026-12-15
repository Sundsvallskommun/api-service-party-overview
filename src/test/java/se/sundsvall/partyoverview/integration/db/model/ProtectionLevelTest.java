package se.sundsvall.partyoverview.integration.db.model;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.PROTECTED_REGISTRATION;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.SECRECY_MARKING;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNKNOWN;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.UNVERIFIED;

class ProtectionLevelTest {

	@Test
	void theLevelsAreDeclaredFromTheLowestToTheHighest() {
		assertThat(ProtectionLevel.values()).containsExactly(NONE, UNVERIFIED, UNKNOWN, SECRECY_MARKING, PROTECTED_REGISTRATION);
	}

	@Test
	void highestPicksTheHighestLevelWhateverTheOrder() {
		assertThat(ProtectionLevel.highest(PROTECTED_REGISTRATION, UNKNOWN, NONE)).contains(PROTECTED_REGISTRATION);
		assertThat(ProtectionLevel.highest(NONE, SECRECY_MARKING, UNVERIFIED)).contains(SECRECY_MARKING);
		assertThat(ProtectionLevel.highest(UNKNOWN, UNVERIFIED)).contains(UNKNOWN);
		assertThat(ProtectionLevel.highest(NONE)).contains(NONE);
	}

	@Test
	void highestSkipsNull() {
		assertThat(ProtectionLevel.highest(null, UNVERIFIED, null)).contains(UNVERIFIED);
		assertThat(ProtectionLevel.highest(Stream.of(null, SECRECY_MARKING))).contains(SECRECY_MARKING);
	}

	@Test
	void highestIsEmptyWithoutALevel() {
		assertThat(ProtectionLevel.highest()).isEmpty();
		assertThat(ProtectionLevel.highest((ProtectionLevel) null)).isEmpty();
		assertThat(ProtectionLevel.highest(Stream.empty())).isEmpty();
	}
}
