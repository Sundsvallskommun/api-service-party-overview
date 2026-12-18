package se.sundsvall.partyoverview.integration.db.search;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import org.hibernate.Session;
import se.sundsvall.partyoverview.integration.db.model.AddressEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ChannelEmbeddable;
import se.sundsvall.partyoverview.integration.db.model.ContactType;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceEntity;
import se.sundsvall.partyoverview.integration.db.model.EnterpriseWorkplaceSniCodeEntity;
import se.sundsvall.partyoverview.integration.db.search.CustomerDocument.Contact;
import se.sundsvall.partyoverview.integration.db.search.CustomerDocument.Engagement;
import se.sundsvall.partyoverview.integration.db.search.CustomerDocument.Note;
import se.sundsvall.partyoverview.integration.db.search.CustomerDocument.Profile;
import se.sundsvall.partyoverview.integration.db.search.CustomerDocument.Rows;
import se.sundsvall.partyoverview.integration.db.search.CustomerDocument.Workplace;
import se.sundsvall.partyoverview.integration.legalentity.model.SniCode;
import se.sundsvall.partyoverview.service.enterprise.EnterpriseSniCodes;

/**
 * Reads the rows that a customer's search document is built from, with projections in the session that indexes the
 * customer, so that no entity is loaded.
 */
final class CustomerDocumentReader {

	private static final String CUSTOMER_ID = "customerId";

	private CustomerDocumentReader() {}

	/**
	 * @param  session    the session that indexes the customer, in its transaction
	 * @param  customerId the customer's id
	 * @return            the customer's rows
	 */
	static Rows read(final Session session, final String customerId) {
		return new Rows(addresses(session, customerId), contacts(session, customerId), engagements(session, customerId), notes(session, customerId),
			profile(session, customerId));
	}

	private static List<AddressEmbeddable> addresses(final Session session, final String customerId) {
		return session.createSelectionQuery("select a.address from CustomerAddressEntity a where a.customer.id = :customerId", AddressEmbeddable.class)
			.setParameter(CUSTOMER_ID, customerId)
			.getResultList();
	}

	private static List<Contact> contacts(final Session session, final String customerId) {
		final var channels = new HashMap<String, List<ChannelEmbeddable>>();
		session.createSelectionQuery("select c.id, ch from ContactEntity c join c.channels ch where c.customer.id = :customerId", Object[].class)
			.setParameter(CUSTOMER_ID, customerId)
			.getResultList()
			.forEach(row -> channels.computeIfAbsent((String) row[0], _ -> new ArrayList<>()).add((ChannelEmbeddable) row[1]));

		return session.createSelectionQuery("""
			select c.id, e.id, c.namespace, c.contactType, c.name, c.address, coalesce(c.modified, c.created)
			from ContactEntity c left join c.engagement e
			where c.customer.id = :customerId""", Object[].class)
			.setParameter(CUSTOMER_ID, customerId)
			.getResultList()
			.stream()
			.map(row -> new Contact((String) row[0], (String) row[1], (String) row[2], (ContactType) row[3], (String) row[4], (AddressEmbeddable) row[5],
				channels.getOrDefault((String) row[0], List.of()), (OffsetDateTime) row[6]))
			.toList();
	}

	private static List<Engagement> engagements(final Session session, final String customerId) {
		return session.createSelectionQuery("""
			select e.id, e.namespace, e.title, e.category, e.reference, e.objectId, e.sourceModified
			from EngagementEntity e
			where e.customer.id = :customerId""", Object[].class)
			.setParameter(CUSTOMER_ID, customerId)
			.getResultList()
			.stream()
			.map(row -> new Engagement((String) row[0], (String) row[1], (String) row[2], (String) row[3], (String) row[4], (String) row[5], (OffsetDateTime) row[6]))
			.toList();
	}

	private static List<Note> notes(final Session session, final String customerId) {
		return session.createSelectionQuery("select n.id, n.namespace, n.subject, n.body, n.created from NoteEntity n where n.customer.id = :customerId", Object[].class)
			.setParameter(CUSTOMER_ID, customerId)
			.getResultList()
			.stream()
			.map(row -> new Note((String) row[0], (String) row[1], (String) row[2], (String) row[3], (OffsetDateTime) row[4]))
			.toList();
	}

	private static Optional<Profile> profile(final Session session, final String customerId) {
		return session.createSelectionQuery("select p.businessDescription, p.phoneNumber from EnterpriseProfileEntity p where p.customerId = :customerId", Object[].class)
			.setParameter(CUSTOMER_ID, customerId)
			.getResultList()
			.stream()
			.findFirst()
			.map(row -> profile(session, customerId, (String) row[0], (String) row[1]));
	}

	private static Profile profile(final Session session, final String customerId, final String businessDescription, final String phoneNumber) {
		final var addresses = new HashMap<String, List<AddressEmbeddable>>();
		session.createSelectionQuery("select a.workplace.id, a.address from EnterpriseWorkplaceAddressEntity a where a.workplace.profile.customerId = :customerId", Object[].class)
			.setParameter(CUSTOMER_ID, customerId)
			.getResultList()
			.forEach(row -> addresses.computeIfAbsent((String) row[0], _ -> new ArrayList<>()).add((AddressEmbeddable) row[1]));

		// Detached workplaces with the columns that EnterpriseSniCodes orders the company's codes by
		final var workplaces = new HashMap<String, EnterpriseWorkplaceEntity>();
		final var workplaceRows = new ArrayList<Workplace>();
		session.createSelectionQuery("""
			select w.id, w.name, w.mainWorkplace, w.employeeSizeCode, w.ordinal, w.phoneNumber
			from EnterpriseWorkplaceEntity w
			where w.profile.customerId = :customerId""", Object[].class)
			.setParameter(CUSTOMER_ID, customerId)
			.getResultList()
			.forEach(row -> {
				final var id = (String) row[0];
				workplaces.put(id, EnterpriseWorkplaceEntity.create().withId(id).withMainWorkplace((boolean) row[2]).withEmployeeSizeCode((String) row[3]).withOrdinal((int) row[4]));
				workplaceRows.add(new Workplace((String) row[1], (boolean) row[2], (String) row[3], (int) row[4], (String) row[5], addresses.getOrDefault(id, List.of())));
			});

		final var sniCodes = session.createSelectionQuery("""
			select s.workplace.id, s.ordinal, s.sniCode, s.name
			from EnterpriseWorkplaceSniCodeEntity s
			where s.workplace.profile.customerId = :customerId""", Object[].class)
			.setParameter(CUSTOMER_ID, customerId)
			.getResultList()
			.stream()
			.map(row -> EnterpriseWorkplaceSniCodeEntity.create().withWorkplace(workplaces.get((String) row[0])).withOrdinal((int) row[1]).withSniCode((String) row[2])
				.withName((String) row[3]))
			.toList();

		return new Profile(businessDescription, phoneNumber, EnterpriseSniCodes.of(sniCodes).stream().map(SniCode::name).toList(), workplaceRows);
	}
}
