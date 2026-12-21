package se.sundsvall.partyoverview.integration.db.search;

import org.hibernate.search.backend.elasticsearch.analysis.ElasticsearchAnalysisConfigurationContext;
import org.hibernate.search.backend.elasticsearch.analysis.ElasticsearchAnalysisConfigurer;

/**
 * The analyzers and normalizers of the customer index (§6.2). The fields refer to them by the constants, and Hibernate
 * Search gets the class through {@code hibernate.search.backend.analysis.configurer}.
 */
public class SearchAnalysisConfigurer implements ElasticsearchAnalysisConfigurer {

	/** Free text: split into words, lowercased and stemmed for Swedish. */
	public static final String TEXT = "text_sv";

	/** The whole value as one token, lowercased, for references. */
	static final String LOWERCASE = "lowercase_normalizer";

	/**
	 * The sort key of the name: lowercased, with å, ä and ö mapped to the characters after z, in that order, so that
	 * the names sort as in Swedish.
	 */
	public static final String NAME_SORT = "name_sort";

	/**
	 * A phone number as {@code PhoneNumberUtil} normalizes it: {@code +46} and {@code 0046} at the start, also with the
	 * trunk prefix after them, become {@code 0}, and everything but the digits is removed. Applied to both the indexed
	 * values and the searched number.
	 */
	static final String PHONE = "phone";

	private static final String LOWERCASE_FILTER = "lowercase";
	private static final String SWEDISH_STEMMER = "swedish_light_stemmer";
	private static final String SWEDISH_LETTERS_LAST = "swedish_letters_last";
	private static final String PHONE_KEEP_DIGITS_AND_PLUS = "phone_keep_digits_and_plus";
	private static final String PHONE_COUNTRY_CODE = "phone_country_code";
	private static final String PHONE_KEEP_DIGITS = "phone_keep_digits";

	@Override
	public void configure(final ElasticsearchAnalysisConfigurationContext context) {
		context.tokenFilter(SWEDISH_STEMMER)
			.type("stemmer")
			.param("language", "light_swedish");

		context.analyzer(TEXT).custom()
			.tokenizer("standard")
			.tokenFilters(LOWERCASE_FILTER, SWEDISH_STEMMER);

		context.normalizer(LOWERCASE).custom()
			.tokenFilters(LOWERCASE_FILTER);

		// '{', '|' and '}' are the three characters after 'z', and the char filter runs before the lowercase filter
		context.charFilter(SWEDISH_LETTERS_LAST)
			.type("mapping")
			.param("mappings", "Å => {", "å => {", "Ä => |", "ä => |", "Ö => }", "ö => }");

		context.normalizer(NAME_SORT).custom()
			.charFilters(SWEDISH_LETTERS_LAST)
			.tokenFilters(LOWERCASE_FILTER);

		patternReplace(context, PHONE_KEEP_DIGITS_AND_PLUS, "[^\\d+]", "");
		patternReplace(context, PHONE_COUNTRY_CODE, "^(\\+|00)460?", "0");
		patternReplace(context, PHONE_KEEP_DIGITS, "\\D", "");

		context.normalizer(PHONE).custom()
			.charFilters(PHONE_KEEP_DIGITS_AND_PLUS, PHONE_COUNTRY_CODE, PHONE_KEEP_DIGITS);
	}

	private static void patternReplace(final ElasticsearchAnalysisConfigurationContext context, final String name, final String pattern, final String replacement) {
		context.charFilter(name)
			.type("pattern_replace")
			.param("pattern", pattern)
			.param("replacement", replacement);
	}
}
