-- CustomerSearchIT: customers in 2281 for the search, and one in 2262. The persons and their numbers are fictional.

insert into customer (id, municipality_id, party_id, party_type, name, protection_level, registry_party_id, registry_party_unknown, created)
values ('c1300000-0000-4000-8000-000000000001', '2281', '9a130000-0000-4000-8000-000000000001', 'PRIVATE', 'Anna Andersson', 'NONE', '9a130000-0000-4000-8000-000000000001', false, '2026-01-01 12:00:00'),
       ('c1300000-0000-4000-8000-000000000002', '2281', '9a130000-0000-4000-8000-000000000002', 'PRIVATE', 'Bertil Berg', 'NONE', null, false, '2026-01-01 12:00:00'),
       ('c1300000-0000-4000-8000-000000000003', '2281', '9a130000-0000-4000-8000-000000000003', 'ENTERPRISE', 'SCA Forest Products AB', 'NONE', null, false, '2026-01-01 12:00:00'),
       ('c1300000-0000-4000-8000-000000000004', '2281', '9a130000-0000-4000-8000-000000000004', 'ENTERPRISE', 'Overifierade Bolaget AB', 'NONE', null, false, '2026-01-01 12:00:00'),
       ('c1300000-0000-4000-8000-000000000005', '2281', '9a130000-0000-4000-8000-000000000005', 'ENTERPRISE', 'Okända Bolaget AB', 'NONE', null, false, '2026-01-01 12:00:00'),
       ('c1300000-0000-4000-8000-000000000006', '2281', '9a130000-0000-4000-8000-000000000006', 'PRIVATE', 'Petra Skyddad', 'SECRECY_MARKING', '9a130000-0000-4000-8000-000000000006', false,
        '2026-01-01 12:00:00'),
       ('c1300000-0000-4000-8000-000000000007', '2281', '9a130000-0000-4000-8000-000000000007', 'PRIVATE', 'Kalle Medsökande', 'NONE', null, false, '2026-01-01 12:00:00'),
       ('c1300000-0000-4000-8000-000000000008', '2281', '9a130000-0000-4000-8000-000000000008', 'ENTERPRISE', 'Kontorsbolaget AB', 'NONE', null, false, '2026-01-01 12:00:00'),
       -- Two customers that only the id tells apart, inserted in the opposite order
       ('c1300000-0000-4000-8000-000000000010', '2281', '9a130000-0000-4000-8000-000000000010', 'PRIVATE', 'Lika Namn', 'NONE', null, false, '2026-01-01 12:00:00'),
       ('c1300000-0000-4000-8000-000000000009', '2281', '9a130000-0000-4000-8000-000000000009', 'PRIVATE', 'Lika Namn', 'NONE', null, false, '2026-01-01 12:00:00'),
       -- A customer in another municipality, whom no search in 2281 finds
       ('c1300000-0000-4000-8000-000000000011', '2262', '9a130000-0000-4000-8000-000000000011', 'PRIVATE', 'Anna Annan', 'NONE', null, false, '2026-01-01 12:00:00');

-- Anna, Petra and Sigrid, a contact person of SCA who is no customer. Olle, a contact person of Okända Bolaget, has no row.
insert into registry_person (id, party_id, municipality_id, protection, classified, protected_nr, checked, created)
values ('b1300000-0000-4000-8000-000000000001', '9a130000-0000-4000-8000-000000000001', '2281', 'NONE', null, null, '2026-12-01 01:00:00', '2026-01-01 12:00:00'),
       ('b1300000-0000-4000-8000-000000000006', '9a130000-0000-4000-8000-000000000006', '2281', 'SECRECY_MARKING', 'J', null, '2026-12-01 01:00:00', '2026-01-01 12:00:00'),
       ('b1300000-0000-4000-8000-000000000012', '9a130000-0000-4000-8000-000000000012', '2281', 'PROTECTED_REGISTRATION', null, 'J', '2026-12-01 01:00:00', '2026-01-01 12:00:00');

-- Anna has an address in Östersund besides the one in Sundsvall
insert into customer_address (id, customer_id, address_type, care_of, street, postal_code, city, country, created)
values ('a1300000-0000-4000-8000-000000000001', 'c1300000-0000-4000-8000-000000000001', 'POSTAL_ADDRESS', null, 'Storgatan 1', '85230', 'Sundsvall', null, '2026-01-01 12:00:00'),
       ('a1300000-0000-4000-8000-000000000002', 'c1300000-0000-4000-8000-000000000001', 'SEPARATE_ADDRESS', null, 'Fjällvägen 9', '83131', 'Östersund', null, '2026-01-01 12:00:00'),
       ('a1300000-0000-4000-8000-000000000003', 'c1300000-0000-4000-8000-000000000002', 'POSTAL_ADDRESS', null, 'Bergsgatan 2', '85231', 'Sundsvall', null, '2026-01-01 12:00:00'),
       ('a1300000-0000-4000-8000-000000000004', 'c1300000-0000-4000-8000-000000000003', 'VISITING_ADDRESS', null, 'Skepparplatsen 1', '85188', 'Sundsvall', null, '2026-01-01 12:00:00'),
       ('a1300000-0000-4000-8000-000000000006', 'c1300000-0000-4000-8000-000000000006', 'POSTAL_ADDRESS', null, 'Hemliga gatan 7', '85240', 'Sundsvall', null, '2026-01-01 12:00:00'),
       ('a1300000-0000-4000-8000-000000000007', 'c1300000-0000-4000-8000-000000000007', 'POSTAL_ADDRESS', null, 'Medvägen 1', '85241', 'Sundsvall', null, '2026-01-01 12:00:00'),
       ('a1300000-0000-4000-8000-000000000008', 'c1300000-0000-4000-8000-000000000008', 'POSTAL_ADDRESS', null, 'Kontorsgatan 2', '85234', 'Sundsvall', null, '2026-01-01 12:00:00'),
       ('a1300000-0000-4000-8000-000000000009', 'c1300000-0000-4000-8000-000000000009', 'POSTAL_ADDRESS', null, 'Likagatan 1', '85242', 'Sundsvall', null, '2026-01-01 12:00:00'),
       ('a1300000-0000-4000-8000-000000000010', 'c1300000-0000-4000-8000-000000000010', 'POSTAL_ADDRESS', null, 'Likagatan 1', '85242', 'Sundsvall', null, '2026-01-01 12:00:00');

-- KC-23020004 is Anna's errand in CONTACTCENTER, PRH-2022-000001 an errand of Petra and Kalle, and SCA has a case in BYGGR
insert into engagement (id, customer_id, municipality_id, namespace, object_type, source, object_id, reference, category, title, status, source_modified, created)
values ('e1300000-0000-4000-8000-000000000001', 'c1300000-0000-4000-8000-000000000001', '2281', 'CONTACTCENTER', 'ERRAND', 'SUPPORT_MANAGEMENT', 'errand-1', 'KC-23020004', 'PARKERING',
        'Felparkerad bil', 'ONGOING', '2026-02-01 12:00:00', '2026-02-01 12:00:00'),
       ('e1300000-0000-4000-8000-000000000003', 'c1300000-0000-4000-8000-000000000003', '2281', 'BYGGR', 'ERRAND', 'CASE_DATA', 'case-3', 'BYGG 2026-000123', 'BYGGLOV',
        'Bygglov för virkesupplag', 'ONGOING', '2026-02-01 12:00:00', '2026-02-01 12:00:00'),
       ('e1300000-0000-4000-8000-000000000006', 'c1300000-0000-4000-8000-000000000006', '2281', 'CONTACTCENTER', 'ERRAND', 'SUPPORT_MANAGEMENT', 'errand-6', 'PRH-2022-000001',
        'FARDTJANST', 'Ansökan om färdtjänst', 'ONGOING', '2026-02-01 12:00:00', '2026-02-01 12:00:00'),
       ('e1300000-0000-4000-8000-000000000007', 'c1300000-0000-4000-8000-000000000007', '2281', 'CONTACTCENTER', 'ERRAND', 'SUPPORT_MANAGEMENT', 'errand-6', 'PRH-2022-000001',
        'FARDTJANST', 'Ansökan om färdtjänst', 'ONGOING', '2026-02-01 12:00:00', '2026-02-01 12:00:00'),
       ('e1300000-0000-4000-8000-000000000008', 'c1300000-0000-4000-8000-000000000008', '2281', 'CONTACTCENTER', 'ERRAND', 'SUPPORT_MANAGEMENT', 'errand-8', 'KC-24010001', 'FAKTURA',
        'Fråga om faktura', 'ONGOING', '2026-02-01 12:00:00', '2026-02-01 12:00:00');

insert into contact (id, customer_id, engagement_id, namespace, source, contact_type, party_id, registry_party_id, party_protection, fallback_protection, name, role,
                     address_type, care_of, street, postal_code, city, version, created)
values -- Anna's own contact details in CONTACTCENTER, and Gustav, a contact person in her errand
       ('d1300000-0000-4000-8000-000000000001', 'c1300000-0000-4000-8000-000000000001', null, 'CONTACTCENTER', 'SUPPORT_MANAGEMENT', 'CUSTOMER', null, null, null, null, null, null,
        null, null, null, null, null, 0, '2026-01-01 12:00:00'),
       ('d1300000-0000-4000-8000-000000000002', 'c1300000-0000-4000-8000-000000000001', 'e1300000-0000-4000-8000-000000000001', 'CONTACTCENTER', 'SUPPORT_MANAGEMENT',
        'CONTACT_PERSON', null, null, null, null, 'Gustav Granne', 'CONTACT', 'POSTAL_ADDRESS', null, 'Grannvägen 5', '85235', 'Sundsvall', 0, '2026-01-01 12:00:00'),
       -- Bertil's own contact details, without a namespace, with Anna's phone number in another format
       ('d1300000-0000-4000-8000-000000000003', 'c1300000-0000-4000-8000-000000000002', null, null, 'CONTRACT', 'CUSTOMER', null, null, null, null, null, null, null, null, null,
        null, null, 0, '2026-01-01 12:00:00'),
       -- Sigrid, with protected registration, is a contact person in SCA's case in BYGGR
       ('d1300000-0000-4000-8000-000000000004', 'c1300000-0000-4000-8000-000000000003', 'e1300000-0000-4000-8000-000000000003', 'BYGGR', 'CASE_DATA', 'CONTACT_PERSON',
        '9a130000-0000-4000-8000-000000000012', '9a130000-0000-4000-8000-000000000012', null, null, 'Sigrid Skyddad', 'CONTACT', null, null, null, null, null, 0,
        '2026-01-01 12:00:00'),
       -- Ulla's level is UNVERIFIED, since nothing is known about it, and Olle's UNKNOWN, since he has no row in registry_person
       ('d1300000-0000-4000-8000-000000000005', 'c1300000-0000-4000-8000-000000000004', null, null, 'REST', 'CONTACT_PERSON', null, null, null, null, 'Ulla Overifierad',
        'Kontaktperson', null, null, null, null, null, 0, '2026-01-01 12:00:00'),
       ('d1300000-0000-4000-8000-000000000006', 'c1300000-0000-4000-8000-000000000005', null, null, 'REST', 'CONTACT_PERSON', '9a130000-0000-4000-8000-000000000013',
        '9a130000-0000-4000-8000-000000000013', null, null, 'Olle Okänd', 'Kontaktperson', null, null, null, null, null, 0, '2026-01-01 12:00:00'),
       -- Petra's own contact details
       ('d1300000-0000-4000-8000-000000000007', 'c1300000-0000-4000-8000-000000000006', null, null, 'CONTRACT', 'CUSTOMER', null, null, null, null, null, null, null, null, null,
        null, null, 0, '2026-01-01 12:00:00'),
       -- Anna Assistent is a contact person in Kontorsbolaget's errand in CONTACTCENTER, without an address
       ('d1300000-0000-4000-8000-000000000008', 'c1300000-0000-4000-8000-000000000008', 'e1300000-0000-4000-8000-000000000008', 'CONTACTCENTER', 'SUPPORT_MANAGEMENT',
        'CONTACT_PERSON', null, null, null, null, 'Anna Assistent', 'CONTACT', null, null, null, null, null, 0, '2026-01-01 12:00:00');

insert into contact_channel (contact_id, type, value)
values ('d1300000-0000-4000-8000-000000000001', 'PHONE', '070-123 45 67'),
       ('d1300000-0000-4000-8000-000000000001', 'EMAIL', 'anna@example.com'),
       ('d1300000-0000-4000-8000-000000000002', 'PHONE', '+46 60 12 34 56'),
       ('d1300000-0000-4000-8000-000000000003', 'PHONE', '0701234567'),
       ('d1300000-0000-4000-8000-000000000007', 'PHONE', '060-55 55 55'),
       ('d1300000-0000-4000-8000-000000000007', 'EMAIL', 'petra@example.com');

insert into note (id, customer_id, namespace, subject, body, created, created_by, version)
values ('5e130000-0000-4000-8000-000000000001', 'c1300000-0000-4000-8000-000000000002', null, 'Anteckning', 'Bertil sa zzz och somnade.', '2026-03-01 08:00:00', 'joe01doe', 0),
       ('5e130000-0000-4000-8000-000000000002', 'c1300000-0000-4000-8000-000000000006', null, 'Samtal', 'Petra ringde om resan.', '2026-03-02 08:00:00', 'joe01doe', 0),
       ('5e130000-0000-4000-8000-000000000003', 'c1300000-0000-4000-8000-000000000003', 'BYGGR', 'Besök', 'Vi tittade på virkesstapeln.', '2026-03-03 08:00:00', 'joe01doe', 0);

-- SCA's business is in the SNI name and in the description, and Bollsta sågverk is a workplace
insert into enterprise_profile (customer_id, business_description, phone_number, fetched, content_hash, created)
values ('c1300000-0000-4000-8000-000000000003', 'Bolaget ska bedriva handel med trävaror.', '060-19 30 00', '2026-12-01 01:00:00',
        '0000000000000000000000000000000000000000000000000000000000000000', '2026-01-01 12:00:00');

insert into enterprise_workplace (id, customer_id, cfar_number, name, ordinal, main_workplace, employee_size_code, employee_size_name, phone_number, created)
values ('f1300000-0000-4000-8000-000000000001', 'c1300000-0000-4000-8000-000000000003', '69427235', 'Bollsta sågverk', 0, true, '2', '1–4 anställda', '0612-123 45',
        '2026-01-01 12:00:00');

insert into enterprise_workplace_address (id, workplace_id, address_type, care_of, street, postal_code, city, country, created)
values ('fa130000-0000-4000-8000-000000000001', 'f1300000-0000-4000-8000-000000000001', 'VISITING_ADDRESS', null, 'Bruksvägen 15', '87330', 'Bollstabruk', null,
        '2026-01-01 12:00:00');

insert into enterprise_workplace_sni_code (id, workplace_id, ordinal, sni_code, name, created)
values ('fb130000-0000-4000-8000-000000000001', 'f1300000-0000-4000-8000-000000000001', 0, '02400', 'Service till skogsbruk', '2026-01-01 12:00:00');

-- Nils, who becomes a customer through a message in test21, has a row in registry_person, so that Citizen is not called
insert into party_role (id, municipality_id, source, namespace, role, classification, created, created_by)
values ('e1300000-0000-4000-8000-0000000000a1', '2281', 'SUPPORT_MANAGEMENT', null, 'APPLICANT', 'CUSTOMER', '2026-01-01 12:00:00', 'joe01doe');

insert into registry_person (id, party_id, municipality_id, protection, classified, protected_nr, checked, created)
values ('b1300000-0000-4000-8000-000000000014', '9a130000-0000-4000-8000-000000000014', '2281', 'NONE', null, null, '2026-12-01 01:00:00', '2026-01-01 12:00:00');
