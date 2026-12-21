-- CustomerSearchIT: 60 more namespaces, NS091 to NS150, for the customer of testdata-customer-search-90-namespaces.sql,
-- so that a query of 10 words without a filter has more clauses than OpenSearch's ceiling of 4096.
insert into engagement (id, customer_id, municipality_id, namespace, object_type, source, object_id, reference, category, title, status, source_modified, created)
select concat('e1390000-0000-4000-8000-', lpad(seq, 12, '0')), 'c1300000-0000-4000-8000-000000000020', '2281', concat('NS', lpad(seq, 3, '0')), 'ERRAND', 'SUPPORT_MANAGEMENT',
       concat('errand-ns-', seq), null, 'VATTEN', 'Fiskevatten', 'ONGOING', '2026-02-01 12:00:00', '2026-02-01 12:00:00'
from seq_91_to_150;

insert into contact (id, customer_id, engagement_id, namespace, source, contact_type, name, role, version, created)
select concat('d1390000-0000-4000-8000-', lpad(seq, 12, '0')), 'c1300000-0000-4000-8000-000000000020', concat('e1390000-0000-4000-8000-', lpad(seq, 12, '0')),
       concat('NS', lpad(seq, 3, '0')), 'SUPPORT_MANAGEMENT', 'CONTACT_PERSON', 'Kontakta Personsson', 'CONTACT', 0, '2026-01-01 12:00:00'
from seq_91_to_150;

insert into note (id, customer_id, namespace, subject, body, created, created_by, version)
select concat('5e139000-0000-4000-8000-', lpad(seq, 12, '0')), 'c1300000-0000-4000-8000-000000000020', concat('NS', lpad(seq, 3, '0')), 'Båtplats', 'Bryggan behöver lagas.',
       '2026-03-01 08:00:00', 'joe01doe', 0
from seq_91_to_150;
