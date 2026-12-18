package se.sundsvall.partyoverview.integration.db.search;

import java.util.List;
import org.hibernate.search.engine.backend.document.DocumentElement;
import org.hibernate.search.engine.backend.document.IndexFieldReference;
import org.hibernate.search.mapper.orm.HibernateOrmExtension;
import org.hibernate.search.mapper.pojo.bridge.TypeBridge;
import org.hibernate.search.mapper.pojo.bridge.binding.TypeBindingContext;
import org.hibernate.search.mapper.pojo.bridge.mapping.programmatic.TypeBinder;
import org.hibernate.search.mapper.pojo.bridge.runtime.TypeBridgeWriteContext;
import se.sundsvall.partyoverview.integration.db.model.CustomerEntity;

import static se.sundsvall.partyoverview.integration.db.search.CustomerDocument.CONTACTS;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocument.ENGAGEMENTS;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocument.NOTES;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocument.PHONES;
import static se.sundsvall.partyoverview.integration.db.search.CustomerDocument.REFERENCES;
import static se.sundsvall.partyoverview.integration.db.search.SearchAnalysisConfigurer.LOWERCASE;
import static se.sundsvall.partyoverview.integration.db.search.SearchAnalysisConfigurer.PHONE;
import static se.sundsvall.partyoverview.integration.db.search.SearchAnalysisConfigurer.TEXT;

/**
 * Builds the part of a customer's search document that the entity's own columns do not give (§6.2): the addresses, the
 * contacts and phones, the references, engagements and notes per namespace, and the company's business and workplaces.
 * <p>
 * The rows are read with projections in the session that indexes the customer, and {@link CustomerDocument} works out
 * the values. The fields per namespace are declared as field templates, since the namespaces are not known in advance.
 * The document is only written when the relay or a reindexing indexes the customer, so it depends on the customer
 * alone.
 */
public class CustomerDocumentBinder implements TypeBinder {

	private static final String CARE_OF = "careOf";
	private static final String STREET = "street";
	private static final String POSTAL_CODE = "postalCode";
	private static final String CITY = "city";
	private static final String BUSINESS = "business";
	private static final String WORKPLACES = "workplaces";

	@Override
	public void bind(final TypeBindingContext context) {
		context.dependencies().useRootOnly();

		final var schema = context.indexSchemaElement();
		final var types = context.typeFactory();
		final var text = types.asString().analyzer(TEXT).toIndexFieldType();
		final var reference = types.asString().normalizer(LOWERCASE).toIndexFieldType();
		final var phone = types.asString().normalizer(PHONE).toIndexFieldType();

		final var bridge = new Bridge(
			schema.field(CARE_OF, text).multiValued().toReference(),
			schema.field(STREET, text).multiValued().toReference(),
			schema.field(POSTAL_CODE, text).multiValued().toReference(),
			schema.field(CITY, text).multiValued().toReference(),
			schema.field(BUSINESS, text).multiValued().toReference(),
			schema.field(WORKPLACES, text).multiValued().toReference());

		schema.fieldTemplate("contacts", text).matchingPathGlob(CONTACTS + "*").multiValued();
		schema.fieldTemplate("phones", phone).matchingPathGlob(PHONES + "*").multiValued();
		schema.fieldTemplate("references", reference).matchingPathGlob(REFERENCES + "*").multiValued();
		schema.fieldTemplate("engagements", text).matchingPathGlob(ENGAGEMENTS + "*").multiValued();
		schema.fieldTemplate("notes", text).matchingPathGlob(NOTES + "*").multiValued();

		context.bridge(CustomerEntity.class, bridge);
	}

	/**
	 * Writes the values of one customer.
	 */
	record Bridge(IndexFieldReference<String> careOf, IndexFieldReference<String> street, IndexFieldReference<String> postalCode, IndexFieldReference<String> city,
		IndexFieldReference<String> business, IndexFieldReference<String> workplaces)
		implements
		TypeBridge<CustomerEntity> {

		@Override
		public void write(final DocumentElement target, final CustomerEntity customer, final TypeBridgeWriteContext context) {
			final var session = context.extension(HibernateOrmExtension.get()).session();
			write(target, CustomerDocument.of(CustomerDocumentReader.read(session, customer.getId())));
		}

		void write(final DocumentElement target, final CustomerDocument document) {
			addAll(target, careOf, document.careOf());
			addAll(target, street, document.street());
			addAll(target, postalCode, document.postalCode());
			addAll(target, city, document.city());
			addAll(target, business, document.business());
			addAll(target, workplaces, document.workplaces());
			document.fields().forEach((name, values) -> values.forEach(value -> target.addValue(name, value)));
		}

		private static void addAll(final DocumentElement target, final IndexFieldReference<String> field, final List<String> values) {
			values.forEach(value -> target.addValue(field, value));
		}
	}
}
