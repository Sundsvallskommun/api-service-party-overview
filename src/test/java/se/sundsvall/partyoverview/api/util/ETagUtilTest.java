package se.sundsvall.partyoverview.api.util;

import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.springframework.http.HttpStatus.PRECONDITION_REQUIRED;

class ETagUtilTest {

	@Test
	void ofGivesAStrongETag() {
		assertThat(ETagUtil.of(0)).isEqualTo("\"0\"");
		assertThat(ETagUtil.of(3)).isEqualTo("\"3\"");
	}

	@ParameterizedTest
	@MethodSource("headers")
	void ifMatch(final String header, final Set<String> expectedTags) {
		assertThat(ETagUtil.ifMatch(header).tags()).isEqualTo(expectedTags);
	}

	private static Stream<Arguments> headers() {
		return Stream.of(
			arguments("\"3\"", Set.of("3")),
			arguments("W/\"3\"", Set.of("3")),
			arguments(" \"2\" , W/\"3\",\"4\" ", Set.of("2", "3", "4")),
			arguments("\"3\", *", Set.of("3")),
			arguments("3", Set.of()),
			arguments("\"\"", Set.of()),
			arguments("\"abc\"", Set.of("abc")));
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {
		" ", "*", " * ", "*, *"
	})
	void ifMatchRequiresAnETag(final String header) {
		assertThatThrownBy(() -> ETagUtil.ifMatch(header))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(PRECONDITION_REQUIRED));
	}
}
