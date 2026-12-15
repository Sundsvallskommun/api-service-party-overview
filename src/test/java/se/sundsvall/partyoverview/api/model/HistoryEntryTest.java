package se.sundsvall.partyoverview.api.model;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Random;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToString;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static com.google.code.beanmatchers.BeanMatchers.registerValueGenerator;
import static java.time.ZoneId.systemDefault;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class HistoryEntryTest {

	private static final Random RANDOM = new Random();

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> OffsetDateTime.now(systemDefault()).plusDays(RANDOM.nextInt(1000)), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		assertThat(HistoryEntry.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var type = "STATUS_CHANGED";
		final var description = "Ärendet har avslutats";
		final var performedBy = PerformedBy.create().withType("adAccount").withValue("joe01doe");
		final var occurred = OffsetDateTime.now(ZoneId.systemDefault());

		final var historyEntry = HistoryEntry.create()
			.withType(type)
			.withDescription(description)
			.withPerformedBy(performedBy)
			.withOccurred(occurred);

		assertThat(historyEntry).hasNoNullFieldsOrProperties();
		assertThat(historyEntry.getType()).isEqualTo(type);
		assertThat(historyEntry.getDescription()).isEqualTo(description);
		assertThat(historyEntry.getPerformedBy()).isEqualTo(performedBy);
		assertThat(historyEntry.getOccurred()).isEqualTo(occurred);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(HistoryEntry.create()).hasAllNullFieldsOrProperties();
		assertThat(new HistoryEntry()).hasAllNullFieldsOrProperties();
	}
}
