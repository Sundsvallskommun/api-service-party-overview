package se.sundsvall.partyoverview.api.model;

import java.util.List;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToString;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.MatcherAssert.assertThat;

class WorkplaceTest {

	@Test
	void testBean() {
		assertThat(Workplace.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var cfarNumber = "31107162";
		final var name = "SCA-HÄLSAN";
		final var mainWorkplace = true;
		final var addresses = List.of(Address.create().withStreet("Storgatan 1"));
		final var phoneNumber = "060194100";
		final var protectionLevel = "UNKNOWN";
		final var employeeSize = NamedCode.create().withCode("3");
		final var sniCodes = List.of(SniCode.create().withCode("86212"));

		final var workplace = Workplace.create()
			.withCfarNumber(cfarNumber)
			.withName(name)
			.withMainWorkplace(mainWorkplace)
			.withAddresses(addresses)
			.withPhoneNumber(phoneNumber)
			.withProtectionLevel(protectionLevel)
			.withEmployeeSize(employeeSize)
			.withSniCodes(sniCodes);

		assertThat(workplace).hasNoNullFieldsOrProperties();
		assertThat(workplace.getCfarNumber()).isEqualTo(cfarNumber);
		assertThat(workplace.getName()).isEqualTo(name);
		assertThat(workplace.isMainWorkplace()).isEqualTo(mainWorkplace);
		assertThat(workplace.getAddresses()).isEqualTo(addresses);
		assertThat(workplace.getPhoneNumber()).isEqualTo(phoneNumber);
		assertThat(workplace.getProtectionLevel()).isEqualTo(protectionLevel);
		assertThat(workplace.getEmployeeSize()).isEqualTo(employeeSize);
		assertThat(workplace.getSniCodes()).isEqualTo(sniCodes);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(Workplace.create()).hasAllNullFieldsOrPropertiesExcept("mainWorkplace");
		assertThat(new Workplace()).hasAllNullFieldsOrPropertiesExcept("mainWorkplace");
		assertThat(Workplace.create().isMainWorkplace()).isFalse();
	}
}
