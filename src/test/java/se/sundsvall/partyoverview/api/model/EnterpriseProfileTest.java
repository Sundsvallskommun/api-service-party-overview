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

class EnterpriseProfileTest {

	private static final Random RANDOM = new Random();

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> LocalDate.now(systemDefault()).plusDays(RANDOM.nextInt(1000)), LocalDate.class);
		registerValueGenerator(() -> OffsetDateTime.now(systemDefault()).plusDays(RANDOM.nextInt(1000)), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		assertThat(EnterpriseProfile.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var legalForm = NamedCode.create().withCode("49");
		final var companyForm = "Aktiebolag";
		final var registeredOfficeMunicipality = NamedCode.create().withCode("2281");
		final var registered = LocalDate.of(1989, 12, 15);
		final var deregistered = LocalDate.of(2026, 6, 30);
		final var deregistrationReason = NamedCode.create().withCode("FU");
		final var proceedings = List.of(Proceeding.create().withCode("KK"));
		final var employeeSize = NamedCode.create().withCode("8");
		final var revenueSize = NamedCode.create().withCode("16");
		final var revenueYear = 2024;
		final var workplaceCount = 10;
		final var businessDescription = "Bolaget skall äga och förvalta aktier";
		final var email = "info@example.com";
		final var phoneNumber = "060-19 10 00";
		final var sniCodes = List.of(SniCode.create().withCode("70100"));
		final var fetched = OffsetDateTime.now(ZoneId.systemDefault());

		final var enterpriseProfile = EnterpriseProfile.create()
			.withLegalForm(legalForm)
			.withCompanyForm(companyForm)
			.withRegisteredOfficeMunicipality(registeredOfficeMunicipality)
			.withRegistered(registered)
			.withDeregistered(deregistered)
			.withDeregistrationReason(deregistrationReason)
			.withProceedings(proceedings)
			.withEmployeeSize(employeeSize)
			.withRevenueSize(revenueSize)
			.withRevenueYear(revenueYear)
			.withWorkplaceCount(workplaceCount)
			.withBusinessDescription(businessDescription)
			.withEmail(email)
			.withPhoneNumber(phoneNumber)
			.withSniCodes(sniCodes)
			.withFetched(fetched);

		assertThat(enterpriseProfile).hasNoNullFieldsOrProperties();
		assertThat(enterpriseProfile.getLegalForm()).isEqualTo(legalForm);
		assertThat(enterpriseProfile.getCompanyForm()).isEqualTo(companyForm);
		assertThat(enterpriseProfile.getRegisteredOfficeMunicipality()).isEqualTo(registeredOfficeMunicipality);
		assertThat(enterpriseProfile.getRegistered()).isEqualTo(registered);
		assertThat(enterpriseProfile.getDeregistered()).isEqualTo(deregistered);
		assertThat(enterpriseProfile.getDeregistrationReason()).isEqualTo(deregistrationReason);
		assertThat(enterpriseProfile.getProceedings()).isEqualTo(proceedings);
		assertThat(enterpriseProfile.getEmployeeSize()).isEqualTo(employeeSize);
		assertThat(enterpriseProfile.getRevenueSize()).isEqualTo(revenueSize);
		assertThat(enterpriseProfile.getRevenueYear()).isEqualTo(revenueYear);
		assertThat(enterpriseProfile.getWorkplaceCount()).isEqualTo(workplaceCount);
		assertThat(enterpriseProfile.getBusinessDescription()).isEqualTo(businessDescription);
		assertThat(enterpriseProfile.getEmail()).isEqualTo(email);
		assertThat(enterpriseProfile.getPhoneNumber()).isEqualTo(phoneNumber);
		assertThat(enterpriseProfile.getSniCodes()).isEqualTo(sniCodes);
		assertThat(enterpriseProfile.getFetched()).isEqualTo(fetched);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(EnterpriseProfile.create()).hasAllNullFieldsOrProperties();
		assertThat(new EnterpriseProfile()).hasAllNullFieldsOrProperties();
	}
}
