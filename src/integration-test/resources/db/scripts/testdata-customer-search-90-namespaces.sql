-- CustomerSearchIT: a customer with an engagement, a contact person and a note in each of 90 namespaces, NS001 to NS090, so
-- that the index has values in contacts_ns_, engagements_ns_ and notes_ns_ of 90 namespaces. seq_1_to_90 is a table of
-- MariaDB's Sequence engine.
insert into customer (id, municipality_id, party_id, party_type, name, protection_level, registry_party_id, registry_party_unknown, created)
values ('c1300000-0000-4000-8000-000000000020', '2281', '9a130000-0000-4000-8000-000000000020', 'PRIVATE', 'Många Namnrymder', 'NONE', null, false, '2026-01-01 12:00:00');

insert into customer_address (id, customer_id, address_type, care_of, street, postal_code, city, country, created)
values ('a1300000-0000-4000-8000-000000000020', 'c1300000-0000-4000-8000-000000000020', 'POSTAL_ADDRESS', null, 'Ånggatan 3', '85240', 'Sundsvall', null, '2026-01-01 12:00:00');

insert into engagement (id, customer_id, municipality_id, namespace, object_type, source, object_id, reference, category, title, status, source_modified, created)
select concat('e1390000-0000-4000-8000-', lpad(seq, 12, '0')), 'c1300000-0000-4000-8000-000000000020', '2281', concat('NS', lpad(seq, 3, '0')), 'ERRAND', 'SUPPORT_MANAGEMENT',
       concat('errand-ns-', seq), null, 'VATTEN', 'Fiskevatten', 'ONGOING', '2026-02-01 12:00:00', '2026-02-01 12:00:00'
from seq_1_to_90;

insert into contact (id, customer_id, engagement_id, namespace, source, contact_type, name, role, version, created)
select concat('d1390000-0000-4000-8000-', lpad(seq, 12, '0')), 'c1300000-0000-4000-8000-000000000020', concat('e1390000-0000-4000-8000-', lpad(seq, 12, '0')),
       concat('NS', lpad(seq, 3, '0')), 'SUPPORT_MANAGEMENT', 'CONTACT_PERSON', 'Kontakta Personsson', 'CONTACT', 0, '2026-01-01 12:00:00'
from seq_1_to_90;

insert into note (id, customer_id, namespace, subject, body, created, created_by, version)
select concat('5e139000-0000-4000-8000-', lpad(seq, 12, '0')), 'c1300000-0000-4000-8000-000000000020', concat('NS', lpad(seq, 3, '0')), 'Båtplats', 'Bryggan behöver lagas.',
       '2026-03-01 08:00:00', 'joe01doe', 0
from seq_1_to_90;
