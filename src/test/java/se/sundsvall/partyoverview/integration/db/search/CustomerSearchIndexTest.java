package se.sundsvall.partyoverview.integration.db.search;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static net.javacrumbs.jsonunit.assertj.JsonAssertions.assertThatJson;

/**
 * The native clause of a search without a namespace filter. The clauses that the DSL builds are shown against
 * OpenSearch
 * in CustomerSearchIT.
 */
class CustomerSearchIndexTest {

	private static final String TEXT_CLAUSE = """
		{
			"simple_query_string": {
				"query": "%s",
				"fields": ["name", "careOf", "street", "postalCode", "city", "business", "workplaces",
					"contacts_global", "contacts_ns_*", "engagements_global", "engagements_ns_*", "notes_global", "notes_ns_*"],
				"default_operator": "and",
				"flags": "AND|OR|PHRASE|PRECEDENCE|WHITESPACE|ESCAPE"
			}
		}""";

	@Test
	void aQueryWithWordsSearchesTheTextAndReferenceFieldsOfEveryNamespace() {
		final var json = CustomerSearchIndex.everyNamespaceJson(query("Anna Sundsvall", false));

		assertThatJson(json.toString()).isEqualTo("""
			{"bool": {"should": [
				%s,
				{"multi_match": {"query": "Anna Sundsvall", "fields": ["references_global", "references_ns_*"]}}
			], "minimum_should_match": 1}}""".formatted(TEXT_CLAUSE.formatted("Anna Sundsvall")));
	}

	@Test
	void aPhoneNumberSearchesThePhoneFieldsToo() {
		final var json = CustomerSearchIndex.everyNamespaceJson(query("0701234567", true));

		assertThatJson(json.toString()).isEqualTo("""
			{"bool": {"should": [
				%s,
				{"multi_match": {"query": "0701234567", "fields": ["phones_global", "phones_ns_*"]}},
				{"multi_match": {"query": "0701234567", "fields": ["references_global", "references_ns_*"]}}
			], "minimum_should_match": 1}}""".formatted(TEXT_CLAUSE.formatted("0701234567")));
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"*", " * ", "*\u0001"
	})
	void aLoneAsteriskIsEscapedSinceTheParserWouldMatchEveryDocument(final String text) {
		final var json = CustomerSearchIndex.everyNamespaceJson(query(text, false));

		assertThatJson(json.toString()).inPath("bool.should[0].simple_query_string.query").isString().isEqualTo("\\*");
		assertThatJson(json.toString()).inPath("bool.should[1].multi_match.query").isString().isEqualTo(text);
	}

	@Test
	void anAsteriskBesideOtherCharactersIsLeftAsItIs() {
		final var json = CustomerSearchIndex.everyNamespaceJson(query("Anna*", false));

		assertThatJson(json.toString()).inPath("bool.should[0].simple_query_string.query").isString().isEqualTo("Anna*");
	}

	private static CustomerQuery query(final String text, final boolean phone) {
		return new CustomerQuery("2281", null, text, List.of(), phone, List.of(), Duration.ofSeconds(5));
	}
}
