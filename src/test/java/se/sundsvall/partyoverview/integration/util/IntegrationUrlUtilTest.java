package se.sundsvall.partyoverview.integration.util;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IntegrationUrlUtilTest {

	@ParameterizedTest
	@ValueSource(strings = {
		"https://api.example.se/citizen/3.0",
		"http://localhost:8080/legalentity",
		"https://api.example.se:8443/citizen",
		"https://api.example.se",
		"http://localhost:/citizen" // The test profiles' URL before WireMock has a port
	})
	void acceptsAUrlAsLogbookWritesIt(final String url) {
		assertThat(IntegrationUrlUtil.requireLogbookForm(url)).isEqualTo(url);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"api.example.se/citizen/3.0",
		"//api.example.se/citizen/3.0",
		"ftp://api.example.se/citizen",
		"https://api.example.se:443/citizen",
		"http://api.example.se:80/citizen",
		"https://api.example.se/citizen/",
		"https://user@api.example.se/citizen",
		"https://api.example.se/citizen?version=3",
		"https://api.example.se/citizen#top",
		"https://api example.se/citizen",
		""
	})
	@NullSource
	void rejectsAUrlThatLogbookWritesInAnotherWay(final String url) {
		assertThatThrownBy(() -> IntegrationUrlUtil.requireLogbookForm(url)).isInstanceOf(IllegalArgumentException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"https://user:secret@api.example.se/citizen", "https://user:secret@api example.se/citizen"
	})
	void leavesTheUrlOutOfTheFailure(final String url) {
		assertThatThrownBy(() -> IntegrationUrlUtil.requireLogbookForm(url))
			.isInstanceOf(IllegalArgumentException.class)
			.hasNoCause()
			.message().doesNotContain("secret");
	}
}
