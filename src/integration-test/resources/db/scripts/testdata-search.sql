-- Customers in 2281 for the search index. The persons and companies are fictional.

-- A company with a profile, an unprotected private customer, a private customer whose protection is UNKNOWN and a company
-- without a profile
insert into customer (id, municipality_id, party_id, party_type, name, protection_level, registry_party_id, registry_party_unknown, created)
values ('c5000000-0000-4000-8000-000000000001', '2281', '5a000000-0000-4000-8000-000000000001', 'ENTERPRISE', 'Skogsbolaget AB', 'NONE', null, false, '2026-01-01 12:00:00'),
       ('c5000000-0000-4000-8000-000000000002', '2281', '5a000000-0000-4000-8000-000000000002', 'PRIVATE', 'Bertil Berg', 'NONE', null, false, '2026-01-01 12:00:00'),
       ('c5000000-0000-4000-8000-000000000003', '2281', '5a000000-0000-4000-8000-000000000003', 'PRIVATE', 'Cecilia Carlsson', 'UNKNOWN', null, true, '2026-01-01 12:00:00'),
       ('c5000000-0000-4000-8000-000000000004', '2281', '5a000000-0000-4000-8000-000000000004', 'ENTERPRISE', 'Bolaget Utan Profil AB', 'NONE', null, false, '2026-01-01 12:00:00');

insert into customer_address (id, customer_id, address_type, care_of, street, postal_code, city, country, created)
values ('a5000000-0000-4000-8000-000000000001', 'c5000000-0000-4000-8000-000000000001', 'POSTAL_ADDRESS', 'Ekonomiavdelningen', 'Skogsvägen 1', '85230', 'Sundsvall', null, '2026-01-01 12:00:00'),
       ('a5000000-0000-4000-8000-000000000002', 'c5000000-0000-4000-8000-000000000002', 'POSTAL_ADDRESS', null, 'Bergsgatan 2', '85231', 'Sundsvall', null, '2026-01-01 12:00:00'),
       ('a5000000-0000-4000-8000-000000000003', 'c5000000-0000-4000-8000-000000000003', 'POSTAL_ADDRESS', null, 'Carlsvägen 3', '85232', 'Sundsvall', null, '2026-01-01 12:00:00');

insert into engagement (id, customer_id, municipality_id, namespace, object_type, source, object_id, reference, category, title, status, source_modified, created)
values ('e5000000-0000-4000-8000-000000000001', 'c5000000-0000-4000-8000-000000000001', '2281', 'CONTACTCENTER', 'ERRAND', 'SUPPORT_MANAGEMENT', 'errand-51', 'KC-23020004', 'BYGGLOV',
        'Bygglov för garage', 'ONGOING', '2026-02-01 12:00:00', '2026-02-01 12:00:00'),
       ('e5000000-0000-4000-8000-000000000002', 'c5000000-0000-4000-8000-000000000002', '2281', null, 'CONTRACT', 'CONTRACT', 'contract-52', null, 'ARRENDE',
        'Arrende av mark', 'ACTIVE', '2026-02-01 12:00:00', '2026-02-01 12:00:00');

-- The company's and Cecilia's own contact details, and a contact person on the company's engagement
insert into contact (id, customer_id, engagement_id, namespace, source, contact_type, name, street, postal_code, city, version, created)
values ('d5000000-0000-4000-8000-000000000001', 'c5000000-0000-4000-8000-000000000001', null, 'CONTACTCENTER', 'SUPPORT_MANAGEMENT', 'CUSTOMER', null, null, null, null, 0, '2026-01-01 12:00:00'),
       ('d5000000-0000-4000-8000-000000000002', 'c5000000-0000-4000-8000-000000000001', 'e5000000-0000-4000-8000-000000000001', 'CONTACTCENTER', 'SUPPORT_MANAGEMENT', 'CONTACT_PERSON',
        'Kalle Kontakt', 'Kontaktgatan 4', '85233', 'Sundsvall', 0, '2026-01-01 12:00:00'),
       ('d5000000-0000-4000-8000-000000000003', 'c5000000-0000-4000-8000-000000000003', null, null, 'SUPPORT_MANAGEMENT', 'CUSTOMER', null, null, null, null, 0, '2026-01-01 12:00:00');

insert into contact_channel (contact_id, type, value)
values ('d5000000-0000-4000-8000-000000000001', 'PHONE', '+46 70-123 45 67'),
       ('d5000000-0000-4000-8000-000000000001', 'EMAIL', 'info@skogsbolaget.example'),
       ('d5000000-0000-4000-8000-000000000002', 'PHONE', '0046701234568'),
       ('d5000000-0000-4000-8000-000000000003', 'PHONE', '-'),
       ('d5000000-0000-4000-8000-000000000003', 'EMAIL', 'cecilia@example.com');

insert into note (id, customer_id, namespace, subject, body, created, created_by, version)
values ('5e500000-0000-4000-8000-000000000001', 'c5000000-0000-4000-8000-000000000002', null, 'Samtal', 'Bertil ringde om arrendet.', '2026-03-01 08:00:00', 'joe01doe', 0),
       ('5e500000-0000-4000-8000-000000000002', 'c5000000-0000-4000-8000-000000000002', 'CONTACTCENTER', 'Besök', 'Bertil besökte kontaktcenter.', '2026-03-02 08:00:00', 'joe01doe', 0);

insert into enterprise_profile (customer_id, business_description, phone_number, fetched, content_hash, created)
values ('c5000000-0000-4000-8000-000000000001', 'Skogsbruk och sågverk', '060-12 34 56', '2026-01-01 12:00:00', 'hash', '2026-01-01 12:00:00');

insert into enterprise_workplace (id, customer_id, cfar_number, name, ordinal, main_workplace, employee_size_code, employee_size_name, phone_number, created)
values ('f5000000-0000-4000-8000-000000000001', 'c5000000-0000-4000-8000-000000000001', '41000001', 'Sågverket i Skog', 0, true, '5', '20–49 anställda', '060-65 43 21', '2026-01-01 12:00:00');

insert into enterprise_workplace_address (id, workplace_id, address_type, care_of, street, postal_code, city, country, created)
values ('fa500000-0000-4000-8000-000000000001', 'f5000000-0000-4000-8000-000000000001', 'VISITING_ADDRESS', null, 'Sågvägen 3', '85234', 'Sundsvall', null, '2026-01-01 12:00:00');

insert into enterprise_workplace_sni_code (id, workplace_id, ordinal, sni_code, name, created)
values ('fb500000-0000-4000-8000-000000000001', 'f5000000-0000-4000-8000-000000000001', 0, '02100', 'Skogsförvaltning', '2026-01-01 12:00:00');
