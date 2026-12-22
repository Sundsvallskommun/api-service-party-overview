package se.sundsvall.partyoverview.integration.db.search;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.hibernate.search.backend.elasticsearch.ElasticsearchExtension;
import org.hibernate.search.engine.search.common.BooleanOperator;
import org.hibernate.search.engine.search.predicate.dsl.PredicateFinalStep;
import org.hibernate.search.engine.search.predicate.dsl.SearchPredicateFactory;
import org.hibernate.search.engine.search.predicate.dsl.SimpleQueryFlag;
import org.hibernate.search.engine.search.sort.dsl.SearchSortFactory;
import org.hibernate.search.engine.search.sort.dsl.SortFinalStep;
import org.hibernate.search.engine.search.sort.dsl.SortOrder;
import org.hibernate.search.mapper.orm.Search;
import org.hibernate.search.util.common.SearchException;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.stereotype.Component;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocument.CONTACTS;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocument.ENGAGEMENTS;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocument.GLOBAL;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocument.NAMESPACE;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocument.NOTES;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocument.PHONES;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocument.REFERENCES;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocumentBinder.BUSINESS;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocumentBinder.CARE_OF;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocumentBinder.CITY;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocumentBinder.POSTAL_CODE;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocumentBinder.STREET;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocumentBinder.WORKPLACES;

/**
 * Runs a {@link CustomerQuery} against the search index (§6.2), and gives the ids of the customers that match, without
 * reading the database.
 * <p>
 * The query filters on the municipality and the kind of party, and has one {@code must} clause where at least one of
 * these matches: a {@code simple_query_string} with AND over every text field, so that each word must be in some field
 * of the customer, the phone fields and the reference fields. The text fields are the name, the addresses,
 * {@code business}, {@code workplaces} and the global and namespace fields of the contacts, engagements and notes. With
 * a namespace filter only the given namespaces' fields are searched, and the clause is built with Hibernate Search's
 * DSL. Without one every namespace's fields are searched, also those of a namespace that came after the index was
 * built, and the fields are given to OpenSearch with wildcards, which only a native clause can do.
 * <p>
 * The syntax of the query is limited to AND, OR, phrases, precedence and escaping (decision 25b), so a client can use
 * neither negation, prefixes nor fuzziness, and a query is never refused for its syntax.
 * <p>
 * Must only be used when the search is turned on, since Hibernate Search does not start otherwise.
 */
@Component
public class CustomerSearchIndex {

	static final String ID = "id";
	static final String MUNICIPALITY_ID = "municipalityId";
	static final String PARTY_TYPE = "partyType";
	static final String NAME = "name";
	static final String NAME_SORT = "name_sort";
	/** The fields that are the same in every search. */
	static final List<String> CUSTOMER_FIELDS = List.of(NAME, CARE_OF, STREET, POSTAL_CODE, CITY, BUSINESS, WORKPLACES);
	/** The prefixes of the text fields that are grouped per namespace. */
	static final List<String> NAMESPACED_TEXT = List.of(CONTACTS, ENGAGEMENTS, NOTES);

	private static final SimpleQueryFlag[] FLAGS = {
		SimpleQueryFlag.AND, SimpleQueryFlag.OR, SimpleQueryFlag.PHRASE, SimpleQueryFlag.PRECEDENCE, SimpleQueryFlag.WHITESPACE, SimpleQueryFlag.ESCAPE
	};
	private static final String NATIVE_FLAGS = "AND|OR|PHRASE|PRECEDENCE|WHITESPACE|ESCAPE";
	private static final String MATCH_ALL = "*";
	private static final String EVERY_NAMESPACE = NAMESPACE + MATCH_ALL;
	private static final String QUERY = "query";
	private static final String FIELDS = "fields";

	private final EntityManagerFactory entityManagerFactory;

	public CustomerSearchIndex(final EntityManagerFactory entityManagerFactory) {
		this.entityManagerFactory = entityManagerFactory;
	}

	/**
	 * Searches the index. The session that runs the search reads nothing from the database, so it takes no connection
	 * from the pool while OpenSearch answers.
	 *
	 * @param  query           the search
	 * @param  offset          the number of hits before the page
	 * @param  limit           the most hits on the page
	 * @return                 the ids of the page's customers, in order, and the total number of hits
	 * @throws SearchException if OpenSearch cannot be reached, fails, refuses the query or has not answered within the
	 *                         query's timeout, which gives a {@code SearchTimeoutException}
	 */
	public CustomerHits search(final CustomerQuery query, final int offset, final int limit) {
		try (var entityManager = entityManagerFactory.createEntityManager()) {
			final var result = Search.session(entityManager).search(CustomerEntity.class)
				.select(f -> f.id(String.class))
				.where(f -> predicate(f, query))
				.sort(f -> sort(f, query.order()))
				.failAfter(query.timeout().toMillis(), MILLISECONDS)
				.fetch(offset, limit);
			return new CustomerHits(result.hits(), result.total().hitCount());
		}
	}

	private static PredicateFinalStep predicate(final SearchPredicateFactory f, final CustomerQuery query) {
		final var bool = f.bool().filter(f.match().field(MUNICIPALITY_ID).matching(query.municipalityId()));
		if (query.partyType() != null) {
			bool.filter(f.match().field(PARTY_TYPE).matching(query.partyType()));
		}
		// A should clause next to a filter is optional, so the clauses that match are one must clause of their own
		return bool.must(query.namespaces().isEmpty() ? everyNamespace(f, query) : inNamespaces(f, query));
	}

	/**
	 * The clauses over the global fields and the given namespaces' fields, built with the DSL.
	 */
	private static PredicateFinalStep inNamespaces(final SearchPredicateFactory f, final CustomerQuery query) {
		final var suffixes = Stream.concat(Stream.of(GLOBAL), query.namespaces().stream().map(CustomerDocument::suffix)).distinct().toList();
		final var textFields = new ArrayList<>(CUSTOMER_FIELDS);
		NAMESPACED_TEXT.forEach(prefix -> suffixes.forEach(suffix -> textFields.add(prefix + suffix)));

		final var anyOf = f.or().add(f.simpleQueryString()
			.fields(textFields.toArray(String[]::new))
			.matching(simpleQuery(query.text()))
			.defaultOperator(BooleanOperator.AND)
			.flags(FLAGS));
		if (query.phone()) {
			anyOf.add(f.match().fields(suffixes.stream().map(suffix -> PHONES + suffix).toArray(String[]::new)).matching(query.text()));
		}
		if (query.reference()) {
			anyOf.add(f.match().fields(suffixes.stream().map(suffix -> REFERENCES + suffix).toArray(String[]::new)).matching(query.text()));
		}
		return anyOf;
	}

	/**
	 * The clauses over the global fields and every namespace's fields, as one native clause, since the fields from a
	 * field template cannot be listed in advance.
	 */
	private static PredicateFinalStep everyNamespace(final SearchPredicateFactory f, final CustomerQuery query) {
		return f.extension(ElasticsearchExtension.get()).fromJson(everyNamespaceJson(query));
	}

	/**
	 * @param  query the search
	 * @return       a {@code bool} where at least one of the clauses over every namespace's fields must match
	 */
	static JsonObject everyNamespaceJson(final CustomerQuery query) {
		final var textFields = new JsonArray();
		CUSTOMER_FIELDS.forEach(textFields::add);
		NAMESPACED_TEXT.forEach(prefix -> {
			textFields.add(prefix + GLOBAL);
			textFields.add(prefix + EVERY_NAMESPACE);
		});
		final var simpleQueryString = new JsonObject();
		simpleQueryString.addProperty(QUERY, simpleQuery(query.text()));
		simpleQueryString.add(FIELDS, textFields);
		simpleQueryString.addProperty("default_operator", "and");
		simpleQueryString.addProperty("flags", NATIVE_FLAGS);

		final var should = new JsonArray();
		should.add(wrap("simple_query_string", simpleQueryString));
		if (query.phone()) {
			should.add(multiMatch(query.text(), PHONES));
		}
		if (query.reference()) {
			should.add(multiMatch(query.text(), REFERENCES));
		}
		final var bool = new JsonObject();
		bool.add("should", should);
		bool.addProperty("minimum_should_match", 1);
		return wrap("bool", bool);
	}

	/**
	 * A {@code multi_match} over the global field and every namespace's field with the prefix, since {@code match} takes
	 * no wildcard in the field's name.
	 */
	private static JsonObject multiMatch(final String text, final String prefix) {
		final var fields = new JsonArray();
		fields.add(prefix + GLOBAL);
		fields.add(prefix + EVERY_NAMESPACE);
		final var multiMatch = new JsonObject();
		multiMatch.addProperty(QUERY, text);
		multiMatch.add(FIELDS, fields);
		return wrap("multi_match", multiMatch);
	}

	/**
	 * The text for {@code simple_query_string}, where a lone {@code *} is escaped, since Lucene's parser matches every
	 * document for it whatever the flags are. The parser trims the text with {@link String#trim}, which also removes
	 * control characters. Escaped, it is a character that the analyzer drops, so it matches nothing.
	 */
	private static String simpleQuery(final String text) {
		return MATCH_ALL.equals(text.trim()) ? "\\" + MATCH_ALL : text;
	}

	private static JsonObject wrap(final String name, final JsonObject value) {
		final var wrapper = new JsonObject();
		wrapper.add(name, value);
		return wrapper;
	}

	private static SortFinalStep sort(final SearchSortFactory f, final List<CustomerQuery.Order> orders) {
		final var composite = f.composite();
		orders.forEach(order -> {
			final var direction = order.direction() == Direction.DESC ? SortOrder.DESC : SortOrder.ASC;
			composite.add(switch (order.key()) {
				case RELEVANCE -> f.score().order(direction);
				case NAME -> f.field(NAME_SORT).order(direction);
				case ID -> f.field(ID).order(direction);
			});
		});
		return composite;
	}

	/**
	 * A page of hits.
	 *
	 * @param customerIds the ids of the page's customers, in order
	 * @param total       the total number of hits
	 */
	public record CustomerHits(List<String> customerIds, long total) {
	}
}
