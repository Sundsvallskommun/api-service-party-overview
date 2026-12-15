package se.sundsvall.partyoverview.api.model;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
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

class EngagementTest {

	private static final Random RANDOM = new Random();

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> LocalDate.now(systemDefault()).plusDays(RANDOM.nextInt(1000)), LocalDate.class);
		registerValueGenerator(() -> OffsetDateTime.now(systemDefault()).plusDays(RANDOM.nextInt(1000)), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		assertThat(Engagement.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var id = "0d64beb2-3aa9-4a7c-8d5f-a5e1d1b3a6f1";
		final var namespace = "CONTACTCENTER";
		final var objectType = "ERRAND";
		final var source = "SUPPORT_MANAGEMENT";
		final var objectId = "f0882f1d-06bc-47fd-b017-1d8307f5ce95";
		final var reference = "KC-23020004";
		final var category = "Bygglov";
		final var title = "Ansökan om bygglov";
		final var status = "ONGOING";
		final var roles = List.of("APPLICANT");
		final var validFrom = LocalDate.of(2026, 1, 1);
		final var validTo = LocalDate.of(2026, 12, 31);
		final var sourceCreated = OffsetDateTime.now(ZoneId.systemDefault()).minusDays(1);
		final var sourceModified = OffsetDateTime.now(ZoneId.systemDefault());
		final var contactChannels = List.of(ContactChannel.create().withType("EMAIL"));
		final var contactPersons = List.of(ContactPerson.create().withName("Anna Andersson"));
		final var protectionLevel = "SECRECY_MARKING";

		final var engagement = Engagement.create()
			.withId(id)
			.withNamespace(namespace)
			.withObjectType(objectType)
			.withSource(source)
			.withObjectId(objectId)
			.withReference(reference)
			.withCategory(category)
			.withTitle(title)
			.withStatus(status)
			.withRoles(roles)
			.withValidFrom(validFrom)
			.withValidTo(validTo)
			.withSourceCreated(sourceCreated)
			.withSourceModified(sourceModified)
			.withProtectionLevel(protectionLevel)
			.withContactChannels(contactChannels)
			.withContactPersons(contactPersons);

		assertThat(engagement).hasNoNullFieldsOrProperties();
		assertThat(engagement.getId()).isEqualTo(id);
		assertThat(engagement.getNamespace()).isEqualTo(namespace);
		assertThat(engagement.getObjectType()).isEqualTo(objectType);
		assertThat(engagement.getSource()).isEqualTo(source);
		assertThat(engagement.getObjectId()).isEqualTo(objectId);
		assertThat(engagement.getReference()).isEqualTo(reference);
		assertThat(engagement.getCategory()).isEqualTo(category);
		assertThat(engagement.getTitle()).isEqualTo(title);
		assertThat(engagement.getStatus()).isEqualTo(status);
		assertThat(engagement.getRoles()).isEqualTo(roles);
		assertThat(engagement.getValidFrom()).isEqualTo(validFrom);
		assertThat(engagement.getValidTo()).isEqualTo(validTo);
		assertThat(engagement.getSourceCreated()).isEqualTo(sourceCreated);
		assertThat(engagement.getSourceModified()).isEqualTo(sourceModified);
		assertThat(engagement.getProtectionLevel()).isEqualTo(protectionLevel);
		assertThat(engagement.getContactChannels()).isEqualTo(contactChannels);
		assertThat(engagement.getContactPersons()).isEqualTo(contactPersons);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(Engagement.create()).hasAllNullFieldsOrProperties();
		assertThat(new Engagement()).hasAllNullFieldsOrProperties();
	}
}
