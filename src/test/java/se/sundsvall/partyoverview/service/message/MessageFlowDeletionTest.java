package se.sundsvall.partyoverview.service.message;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.partyoverview.integration.db.model.ProtectionLevel.NONE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OBJECT_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_MUNICIPALITY_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_OBJECT_ID;
import static se.sundsvall.partyoverview.service.message.MessageTestData.OTHER_SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P1;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P2;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P3;
import static se.sundsvall.partyoverview.service.message.MessageTestData.P4;
import static se.sundsvall.partyoverview.service.message.MessageTestData.SOURCE;
import static se.sundsvall.partyoverview.service.message.MessageTestData.privateParty;
import static se.sundsvall.partyoverview.service.message.MessageTestData.update;

/**
 * The acceptance criteria of the automatic deletion of a customer for the person's contact rows at other customers.
 */
class MessageFlowDeletionTest extends AbstractMessageFlowTest {

	private static final String THIRD_OBJECT_ID = "errand-3";

	/**
	 * P2 is a customer in the object, and a contact person at P1 in two objects from the source and one from the other
	 * source, at P1 from REST, at P3 from LegalEntity and at P1 in another municipality. The message makes P2 a contact
	 * person at P4 in the object.
	 */
	@Test
	void anAutomaticDeletionRemovesThePersonsContactRowsFromTheSourcesObjects() {
		handle(update(1, privateParty(P2, "APPLICANT")));
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "CONTACT")).withObjectId(OTHER_OBJECT_ID));
		handle(update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "CONTACT")).withObjectId(THIRD_OBJECT_ID));
		handle(OTHER_SOURCE, update(1, privateParty(P1, "APPLICANT"), privateParty(P2, "CONTACT")));
		final var p1 = customerId(P1);
		final var p3 = insertCustomer(MUNICIPALITY_ID, P3, "PRIVATE", NONE, P3);
		final var otherMunicipality = insertCustomer(OTHER_MUNICIPALITY_ID, P1, "PRIVATE", NONE, P1);
		insertContact(p1, "REST");
		insertContact(p3, "LEGAL_ENTITY");
		insertContact(otherMunicipality, SOURCE);
		assertThat(contacts(P1)).hasSize(4);
		jdbcTemplate.update("delete from search_index_queue");

		final var messageId = handle(update(2, privateParty(P4, "APPLICANT"), privateParty(P2, "CONTACT")));

		assertThat(customer(P2)).isNull();
		assertThat(outcomes(P2, messageId)).containsExactlyInAnyOrder("ENGAGEMENT_REMOVED", "CUSTOMER_DELETED");
		assertThat(contacts(P1)).singleElement().satisfies(row -> assertThat(row.get("source")).isEqualTo("REST"));
		assertThat(jdbcTemplate.queryForObject("select count(*) from contact_channel where contact_id not in (select id from contact)", Integer.class)).isZero();
		assertThat(contacts(P3)).singleElement().satisfies(row -> assertThat(row.get("source")).isEqualTo("LEGAL_ENTITY"));
		assertThat(contacts(P4)).singleElement().satisfies(row -> {
			assertThat(row.get("party_id")).isEqualTo(P2);
			assertThat(row.get("engagement_id")).isEqualTo(engagement(P4, SOURCE, OBJECT_ID).get("id"));
		});
		assertThat(jdbcTemplate.queryForObject("select count(*) from contact where customer_id = ?", Integer.class, otherMunicipality)).isEqualTo(1);

		assertThat(logRows(MUNICIPALITY_ID, P1)).filteredOn(row -> messageId.equals(row.get("message_id"))).hasSize(2).allSatisfy(row -> {
			assertThat(row.get("outcome")).isEqualTo("CONTACT_REMOVED");
			assertThat(row.get("channel")).isEqualTo("MESSAGE");
			assertThat(row.get("request_id")).isEqualTo(REQUEST_ID);
			assertThat(row.get("object_type")).isNull();
			assertThat(row.get("object_id")).isNull();
			assertThat(row.get("operation")).isNull();
			assertThat(row.get("source_version")).isNull();
		}).extracting(row -> row.get("source")).containsExactlyInAnyOrder(SOURCE, OTHER_SOURCE);
		assertThat(logRows(MUNICIPALITY_ID, P3)).isEmpty();
		assertThat(marks()).containsEntry(p1, true).doesNotContainKeys(p3, otherMunicipality);

		handle(update(2, privateParty(P1, "APPLICANT"), privateParty(P2, "CONTACT")).withObjectId(OTHER_OBJECT_ID));
		assertThat(contacts(P1)).extracting(row -> row.get("source") + ":" + row.get("party_id")).containsExactlyInAnyOrder("REST:" + P2, SOURCE + ":" + P2);
	}

	private void insertContact(final String customerId, final String source) {
		jdbcTemplate.update("""
			insert into contact (id, customer_id, source, contact_type, party_id, registry_party_id, name, version, created)
			values (uuid(), ?, ?, 'CONTACT_PERSON', ?, ?, 'Anna', 0, now(6))
			""", customerId, source, P2, P2);
	}
}
