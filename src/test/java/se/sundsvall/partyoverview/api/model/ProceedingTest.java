package se.sundsvall.partyoverview.api.model;

import java.time.LocalDate;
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

class ProceedingTest {

	private static final Random RANDOM = new Random();

	@BeforeAll
	static void setup() {
		registerValueGenerator(() -> LocalDate.now(systemDefault()).plusDays(RANDOM.nextInt(1000)), LocalDate.class);
	}

	@Test
	void testBean() {
		assertThat(Proceeding.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var code = "KK";
		final var name = "Konkurs";
		final var started = LocalDate.of(2026, 3, 1);

		final var proceeding = Proceeding.create()
			.withCode(code)
			.withName(name)
			.withStarted(started);

		assertThat(proceeding).hasNoNullFieldsOrProperties();
		assertThat(proceeding.getCode()).isEqualTo(code);
		assertThat(proceeding.getName()).isEqualTo(name);
		assertThat(proceeding.getStarted()).isEqualTo(started);
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(Proceeding.create()).hasAllNullFieldsOrProperties();
		assertThat(new Proceeding()).hasAllNullFieldsOrProperties();
	}
}
