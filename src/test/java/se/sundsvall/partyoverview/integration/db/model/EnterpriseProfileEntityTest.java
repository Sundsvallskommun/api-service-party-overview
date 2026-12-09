package se.sundsvall.partyoverview.integration.db.model;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Random;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToStringExcluding;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static com.google.code.beanmatchers.BeanMatchers.registerValueGenerator;
import static java.time.OffsetDateTime.now;
import static java.time.temporal.ChronoUnit.MILLIS;
import static java.time.temporal.ChronoUnit.SECONDS;
import static java.util.UUID.randomUUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class EnterpriseProfileEntityTest {

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
		registerValueGenerator(() -> LocalDate.now().plusDays(new Random().nextInt(1000)), LocalDate.class);
		registerValueGenerator(() -> CustomerEntity.create().withId(randomUUID().toString()), CustomerEntity.class);
	}

	@Test
	void testBean() {
		assertThat(EnterpriseProfileEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToStringExcluding("customer")));
	}

	@Test
	void testBuilderMethods() {
		final var customerId = "e11e2174-c5d3-4802-9c8a-21787f939d67";
		final var customer = CustomerEntity.create().withId("c5fa768b-ac78-4b16-aec7-b79c71172be5");
		final var legalFormCode = "legalFormCode";
		final var legalFormName = "legalFormName";
		final var companyForm = "companyForm";
		final var registeredOfficeMunicipalityCode = "registeredOfficeMunicipalityCode";
		final var registeredOfficeMunicipalityName = "registeredOfficeMunicipalityName";
		final var registered = LocalDate.of(2020, 1, 8);
		final var deregistered = LocalDate.of(2020, 1, 9);
		final var deregistrationReasonCode = "deregistrationReasonCode";
		final var deregistrationReasonName = "deregistrationReasonName";
		final var employeeSizeCode = "employeeSizeCode";
		final var employeeSizeName = "employeeSizeName";
		final var revenueSizeCode = "revenueSizeCode";
		final var revenueSizeName = "revenueSizeName";
		final var revenueYear = 16;
		final var workplaceCount = 17;
		final var businessDescription = "businessDescription";
		final var email = "email";
		final var phoneNumber = "phoneNumber";
		final var fetched = now().minusDays(21);
		final var contentHash = "contentHash";
		final var created = now().minusDays(23);
		final var modified = now().minusDays(24);

		final var entity = EnterpriseProfileEntity.create()
			.withCustomerId(customerId)
			.withCustomer(customer)
			.withLegalFormCode(legalFormCode)
			.withLegalFormName(legalFormName)
			.withCompanyForm(companyForm)
			.withRegisteredOfficeMunicipalityCode(registeredOfficeMunicipalityCode)
			.withRegisteredOfficeMunicipalityName(registeredOfficeMunicipalityName)
			.withRegistered(registered)
			.withDeregistered(deregistered)
			.withDeregistrationReasonCode(deregistrationReasonCode)
			.withDeregistrationReasonName(deregistrationReasonName)
			.withEmployeeSizeCode(employeeSizeCode)
			.withEmployeeSizeName(employeeSizeName)
			.withRevenueSizeCode(revenueSizeCode)
			.withRevenueSizeName(revenueSizeName)
			.withRevenueYear(revenueYear)
			.withWorkplaceCount(workplaceCount)
			.withBusinessDescription(businessDescription)
			.withEmail(email)
			.withPhoneNumber(phoneNumber)
			.withFetched(fetched)
			.withContentHash(contentHash)
			.withCreated(created)
			.withModified(modified);

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getCustomerId()).isEqualTo(customerId);
		assertThat(entity.getCustomer()).isEqualTo(customer);
		assertThat(entity.getLegalFormCode()).isEqualTo(legalFormCode);
		assertThat(entity.getLegalFormName()).isEqualTo(legalFormName);
		assertThat(entity.getCompanyForm()).isEqualTo(companyForm);
		assertThat(entity.getRegisteredOfficeMunicipalityCode()).isEqualTo(registeredOfficeMunicipalityCode);
		assertThat(entity.getRegisteredOfficeMunicipalityName()).isEqualTo(registeredOfficeMunicipalityName);
		assertThat(entity.getRegistered()).isEqualTo(registered);
		assertThat(entity.getDeregistered()).isEqualTo(deregistered);
		assertThat(entity.getDeregistrationReasonCode()).isEqualTo(deregistrationReasonCode);
		assertThat(entity.getDeregistrationReasonName()).isEqualTo(deregistrationReasonName);
		assertThat(entity.getEmployeeSizeCode()).isEqualTo(employeeSizeCode);
		assertThat(entity.getEmployeeSizeName()).isEqualTo(employeeSizeName);
		assertThat(entity.getRevenueSizeCode()).isEqualTo(revenueSizeCode);
		assertThat(entity.getRevenueSizeName()).isEqualTo(revenueSizeName);
		assertThat(entity.getRevenueYear()).isEqualTo(revenueYear);
		assertThat(entity.getWorkplaceCount()).isEqualTo(workplaceCount);
		assertThat(entity.getBusinessDescription()).isEqualTo(businessDescription);
		assertThat(entity.getEmail()).isEqualTo(email);
		assertThat(entity.getPhoneNumber()).isEqualTo(phoneNumber);
		assertThat(entity.getFetched()).isEqualTo(fetched);
		assertThat(entity.getContentHash()).isEqualTo(contentHash);
		assertThat(entity.getCreated()).isEqualTo(created);
		assertThat(entity.getModified()).isEqualTo(modified);
		assertThat(entity.toString()).contains("customer='" + customer.getId() + "'");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(EnterpriseProfileEntity.create()).hasAllNullFieldsOrProperties();
	}

	@Test
	void onCreateSetsCreatedTruncatedToMillis() {
		final var entity = EnterpriseProfileEntity.create();

		entity.onCreate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getCreated().truncatedTo(MILLIS));
		assertThat(entity.getModified()).isNull();
	}

	@Test
	void onUpdateSetsModifiedTruncatedToMillisAndKeepsCreated() {
		final var created = now().minusDays(1).truncatedTo(MILLIS);
		final var entity = EnterpriseProfileEntity.create().withCreated(created);

		entity.onUpdate();

		assertThat(entity.getModified()).isCloseTo(now(), within(2, SECONDS)).isEqualTo(entity.getModified().truncatedTo(MILLIS));
		assertThat(entity.getCreated()).isEqualTo(created);
	}
}
