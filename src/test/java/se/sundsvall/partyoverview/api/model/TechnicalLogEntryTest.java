package se.sundsvall.partyoverview.api.model;

import java.time.OffsetDateTime;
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

class TechnicalLogEntryTest {

	private static final Random RANDOM = new Random();

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> OffsetDateTime.now(systemDefault()).plusDays(RANDOM.nextInt(1000)), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		assertThat(TechnicalLogEntry.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var created = OffsetDateTime.now(systemDefault());

		final var entry = TechnicalLogEntry.create()
			.withOutcome("ENGAGEMENT_UPDATED")
			.withChannel("MESSAGE")
			.withSource("CASE_DATA")
			.withObjectType("ERRAND")
			.withObjectId("errand-1")
			.withOperation("UPDATE")
			.withSourceVersion(3L)
			.withMessageId("message-id")
			.withRequestId("request-id")
			.withPerformedBy("joe01doe")
			.withProtectionLevel("SECRECY_MARKING")
			.withCreated(created);

		assertThat(entry).hasNoNullFieldsOrProperties();
		assertThat(entry.getOutcome()).isEqualTo("ENGAGEMENT_UPDATED");
		assertThat(entry.getChannel()).isEqualTo("MESSAGE");
		assertThat(entry.getSource()).isEqualTo("CASE_DATA");
		assertThat(entry.getObjectType()).isEqualTo("ERRAND");
		assertThat(entry.getObjectId()).isEqualTo("errand-1");
		assertThat(entry.getOperation()).isEqualTo("UPDATE");
		assertThat(entry.getSourceVersion()).isEqualTo(3L);
		assertThat(entry.getMessageId()).isEqualTo("message-id");
		assertThat(entry.getRequestId()).isEqualTo("request-id");
		assertThat(entry.getPerformedBy()).isEqualTo("joe01doe");
		assertThat(entry.getProtectionLevel()).isEqualTo("SECRECY_MARKING");
		assertThat(entry.getCreated()).isEqualTo(created);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(TechnicalLogEntry.create()).hasAllNullFieldsOrProperties();
		assertThat(new TechnicalLogEntry()).hasAllNullFieldsOrProperties();
	}
}
