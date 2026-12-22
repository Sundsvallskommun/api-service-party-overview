package se.sundsvall.partyoverview.api.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.dept44.support.Identifier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static se.sundsvall.dept44.support.Identifier.Type.AD_ACCOUNT;
import static se.sundsvall.dept44.support.Identifier.Type.CUSTOM;

class SentByUtilTest {

	@AfterEach
	void tearDown() {
		Identifier.remove();
	}

	private static void setHeader(final String header) {
		Identifier.set(Identifier.parse(header));
	}

	@Test
	void givesTheCaller() {
		setHeader("joe01doe; type=adAccount");
		assertThat(SentByUtil.getCaller()).extracting(Identifier::getValue, Identifier::getType).containsExactly("joe01doe", AD_ACCOUNT);
	}

	@Test
	void removesWhitespace() {
		setHeader("Anna Berg; type=custom");
		assertThat(SentByUtil.getCaller()).extracting(Identifier::getValue, Identifier::getType).containsExactly("AnnaBerg", CUSTOM);
	}

	@Test
	void treatsATypeInTheWrongCaseAsCustom() {
		setHeader("joe01doe; type=adaccount");
		assertThat(SentByUtil.getCaller().getType()).isEqualTo(CUSTOM);
	}

	@Test
	void acceptsAValueOf255Characters() {
		setHeader("a".repeat(255) + "; type=adAccount");
		assertThat(SentByUtil.getCaller().getValue()).hasSize(255);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = "joe01doe")
	void rejectsAMissingOrUnreadableHeader(final String header) {
		setHeader(header);
		assertThatThrownBy(SentByUtil::getCaller).isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
			assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST);
			assertThat(problem.getDetail()).isEqualTo("X-Sent-By is missing or cannot be parsed, expected e.g. 'joe01doe; type=adAccount'");
		});
	}

	@Test
	void rejectsAValueOf256Characters() {
		setHeader("a".repeat(256) + "; type=adAccount");
		assertThatThrownBy(SentByUtil::getCaller).isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
			assertThat(problem.getStatus()).isEqualTo(BAD_REQUEST);
			assertThat(problem.getDetail()).isEqualTo("X-Sent-By is longer than 255 characters");
		});
	}
}
