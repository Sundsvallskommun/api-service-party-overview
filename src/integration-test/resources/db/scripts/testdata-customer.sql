-- Customers in 2281 for the read API. The persons are fictional. SCA's profile, workplaces and SNI codes are LegalEntity's
-- answer in src/test/resources/legalentity/sca-forest-products.json, stored as EnterpriseProfileService stores it.

-- A protected private customer, its owner of a sole trader, the sole trader, SCA, a company without a profile and another private customer
insert into customer (id, municipality_id, party_id, party_type, name, protection_level, registry_party_id, registry_party_unknown, created)
values ('c0000000-0000-4000-8000-000000000001', '2281', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e61', 'PRIVATE', 'Anna Andersson', 'SECRECY_MARKING', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e61', false, '2026-01-01 12:00:00'),
       ('c0000000-0000-4000-8000-000000000002', '2281', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e67', 'PRIVATE', 'Test Testsson', 'NONE', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e67', false, '2026-01-01 12:00:00'),
       ('c0000000-0000-4000-8000-000000000003', '2281', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e66', 'ENTERPRISE', 'Testssons Snickeri', 'NONE', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e67', false, '2026-01-01 12:00:00'),
       ('c0000000-0000-4000-8000-000000000004', '2281', '442530dc-97c7-48af-945f-e684a7211085', 'ENTERPRISE', 'SCA Forest Products Aktiebolag', 'UNKNOWN', null, true, '2026-01-01 12:00:00'),
       ('c0000000-0000-4000-8000-000000000005', '2281', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e65', 'ENTERPRISE', 'Bolaget Utan Profil AB', 'NONE', null, false, '2026-01-01 12:00:00'),
       ('c0000000-0000-4000-8000-000000000006', '2281', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e68', 'PRIVATE', 'Bertil Bengtsson', 'NONE', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e68', false, '2026-01-01 12:00:00');

insert into registry_person (id, party_id, municipality_id, protection, classified, protected_nr, checked, created)
values ('b0000000-0000-4000-8000-000000000001', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e61', '2281', 'SECRECY_MARKING', 'J', null, '2026-12-01 01:00:00', '2026-01-01 12:00:00'),
       ('b0000000-0000-4000-8000-000000000002', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e62', '2281', 'PROTECTED_REGISTRATION', null, 'J', '2026-12-01 01:00:00', '2026-01-01 12:00:00'),
       ('b0000000-0000-4000-8000-000000000003', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e63', '2281', 'NONE', null, null, '2026-12-01 01:00:00', '2026-01-01 12:00:00'),
       ('b0000000-0000-4000-8000-000000000004', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e67', '2281', 'NONE', null, null, '2026-12-01 01:00:00', '2026-01-01 12:00:00'),
       ('b0000000-0000-4000-8000-000000000005', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e68', '2281', 'NONE', null, null, '2026-12-01 01:00:00', '2026-01-01 12:00:00');

-- Anna's addresses, out of order
insert into customer_address (id, customer_id, address_type, care_of, street, postal_code, city, country, created)
values ('a0000000-0000-4000-8000-000000000001', 'c0000000-0000-4000-8000-000000000001', 'SEPARATE_ADDRESS', null, 'Särskild väg 1', '85230', 'Sundsvall', null, '2026-01-01 12:00:00'),
       ('a0000000-0000-4000-8000-000000000002', 'c0000000-0000-4000-8000-000000000001', 'POPULATION_REGISTRATION_ADDRESS', null, 'Folkbokföringsgatan 2', '85231', 'Sundsvall', null, '2026-01-01 12:00:00'),
       ('a0000000-0000-4000-8000-000000000003', 'c0000000-0000-4000-8000-000000000001', 'POSTAL_ADDRESS', null, 'Postgatan 3', '85232', 'Sundsvall', null, '2026-01-01 12:00:00'),
       ('a0000000-0000-4000-8000-000000000004', 'c0000000-0000-4000-8000-000000000001', 'INVOICE_ADDRESS', 'Ekonomiavdelningen', 'Fakturagatan 4', '85233', 'Sundsvall', 'Sverige', '2026-01-01 12:00:00'),
       ('a0000000-0000-4000-8000-000000000005', 'c0000000-0000-4000-8000-000000000001', 'POSTAL_ADDRESS', null, 'Adressvägen 9', '85234', 'Sundsvall', null, '2026-01-01 12:00:00'),
       ('a0000000-0000-4000-8000-000000000006', 'c0000000-0000-4000-8000-000000000004', 'POSTAL_ADDRESS', null, null, '85188', 'SUNDSVALL', null, '2026-01-01 12:00:00'),
       ('a0000000-0000-4000-8000-000000000007', 'c0000000-0000-4000-8000-000000000004', 'VISITING_ADDRESS', null, 'SKEPPARPLATSEN 1', '85234', 'SUNDSVALL', null, '2026-01-01 12:00:00');

-- Anna's own contact details from CUSTOMER messages, in two namespaces and one global, where the phone number is the same
insert into contact (id, customer_id, engagement_id, namespace, source, contact_type, party_id, registry_party_id, party_protection, fallback_protection, name, role, version, created)
values ('d0000000-0000-4000-8000-000000000001', 'c0000000-0000-4000-8000-000000000001', null, 'CONTACTCENTER', 'SUPPORT_MANAGEMENT', 'CUSTOMER', null, null, null, null, null, null, 0, '2026-01-01 12:00:00'),
       ('d0000000-0000-4000-8000-000000000002', 'c0000000-0000-4000-8000-000000000001', null, 'BYGGR', 'CASE_DATA', 'CUSTOMER', null, null, null, null, null, null, 0, '2026-01-01 12:00:00'),
       ('d0000000-0000-4000-8000-000000000003', 'c0000000-0000-4000-8000-000000000001', null, null, 'CONTRACT', 'CUSTOMER', null, null, null, null, null, null, 0, '2026-01-01 12:00:00'),
       -- SCA's officers from LegalEntity: a person and a company that is no sole trader
       ('d0000000-0000-4000-8000-000000000004', 'c0000000-0000-4000-8000-000000000004', null, null, 'LEGAL_ENTITY', 'CONTACT_PERSON', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e63', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e63', null, null, 'Tolvan Tolvansson', 'styrelseledamot, verkställande direktör, styrelseordförande', 0, '2026-01-01 12:00:00'),
       ('d0000000-0000-4000-8000-000000000005', 'c0000000-0000-4000-8000-000000000004', null, null, 'LEGAL_ENTITY', 'CONTACT_PERSON', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e64', null, null, 'NONE', 'Revisionsbyrån Exempel Aktiebolag', 'revisor', 0, '2026-01-01 12:00:00'),
       -- A contact person of SCA with protected registration in registry_person
       ('d0000000-0000-4000-8000-000000000007', 'c0000000-0000-4000-8000-000000000004', null, null, 'REST', 'CONTACT_PERSON', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e62', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e62', null, null, 'Sigrid Skyddad', 'Kontaktperson', 0, '2026-01-01 12:00:00'),
       -- SCA's own contact details from a CUSTOMER message
       ('d0000000-0000-4000-8000-000000000006', 'c0000000-0000-4000-8000-000000000004', null, 'CONTACTCENTER', 'SUPPORT_MANAGEMENT', 'CUSTOMER', null, null, null, null, null, null, 0, '2026-01-01 12:00:00');

insert into contact_channel (contact_id, type, value)
values ('d0000000-0000-4000-8000-000000000001', 'PHONE', '070-123 45 67'),
       ('d0000000-0000-4000-8000-000000000001', 'EMAIL', 'anna@example.com'),
       ('d0000000-0000-4000-8000-000000000002', 'EMAIL', 'anna.bygg@example.com'),
       ('d0000000-0000-4000-8000-000000000003', 'PHONE', '0701234567'),
       ('d0000000-0000-4000-8000-000000000006', 'EMAIL', 'kundtjanst@example.com'),
       ('d0000000-0000-4000-8000-000000000007', 'EMAIL', 'sigrid@example.com'),
       ('d0000000-0000-4000-8000-000000000007', 'PHONE', '070-765 43 21');

insert into enterprise_profile (customer_id, legal_form_code, legal_form_name, company_form, registered_office_municipality_code, registered_office_municipality_name, registered,
                                deregistered, deregistration_reason_code, deregistration_reason_name, employee_size_code, employee_size_name, revenue_size_code,
                                revenue_size_name, revenue_year, workplace_count, business_description, email, phone_number, fetched, content_hash, created)
values ('c0000000-0000-4000-8000-000000000004', '49', 'Övriga aktiebolag', 'Aktiebolag', '2281', 'Sundsvall kommun', '1989-12-15', null, null, null, '8', '200–499 anställda', '16',
        '100000 - 499999 tkr', 2024, 10, 'Bolaget skall äga och förvalta aktier och andra andelsbevis i industriella företag.', null, null, '2026-12-01 01:00:00',
        '0000000000000000000000000000000000000000000000000000000000000000', '2026-01-01 12:00:00');

insert into enterprise_proceeding (id, customer_id, code, name, started, created)
values ('e0000000-0000-4000-8000-000000000001', 'c0000000-0000-4000-8000-000000000004', 'FU', 'Fusion', '2026-03-01', '2026-01-01 12:00:00');

insert into enterprise_workplace (id, customer_id, cfar_number, name, ordinal, main_workplace, employee_size_code, employee_size_name, phone_number, created)
values ('f0000000-0000-4000-8000-000000000000', 'c0000000-0000-4000-8000-000000000004', '31107162', null, 0, true, '7', '100–199 anställda', null, '2026-01-01 12:00:00'),
       ('f0000000-0000-4000-8000-000000000001', 'c0000000-0000-4000-8000-000000000004', '31728876', null, 1, false, '6', '50–99 anställda', null, '2026-01-01 12:00:00'),
       ('f0000000-0000-4000-8000-000000000002', 'c0000000-0000-4000-8000-000000000004', '47331574', 'SCA-HÄLSAN', 2, false, '3', '5–9 anställda', '060194100', '2026-01-01 12:00:00'),
       ('f0000000-0000-4000-8000-000000000003', 'c0000000-0000-4000-8000-000000000004', '53616470', 'Merlo', 3, false, '2', '1–4 anställda', '060594160', '2026-01-01 12:00:00'),
       ('f0000000-0000-4000-8000-000000000004', 'c0000000-0000-4000-8000-000000000004', '69427193', 'Obbola', 4, false, '2', '1–4 anställda', '060193000', '2026-01-01 12:00:00'),
       ('f0000000-0000-4000-8000-000000000005', 'c0000000-0000-4000-8000-000000000004', '69427201', 'Munksunds pappersbruk', 5, false, '2', '1–4 anställda', '060193000', '2026-01-01 12:00:00'),
       ('f0000000-0000-4000-8000-000000000006', 'c0000000-0000-4000-8000-000000000004', '69427219', 'Tunadalshamnen', 6, false, '3', '5–9 anställda', '060193000', '2026-01-01 12:00:00'),
       ('f0000000-0000-4000-8000-000000000007', 'c0000000-0000-4000-8000-000000000004', '69427227', 'Umeå C', 7, false, '2', '1–4 anställda', '060193000', '2026-01-01 12:00:00'),
       ('f0000000-0000-4000-8000-000000000008', 'c0000000-0000-4000-8000-000000000004', '69427235', 'Bollsta sågverk', 8, false, '2', '1–4 anställda', '060193000', '2026-01-01 12:00:00'),
       ('f0000000-0000-4000-8000-000000000009', 'c0000000-0000-4000-8000-000000000004', '70847421', 'Marieberg', 9, false, '6', '50–99 anställda', '060193000', '2026-01-01 12:00:00');

insert into enterprise_workplace_address (id, workplace_id, address_type, care_of, street, postal_code, city, country, created)
values ('fa000000-0000-4000-8000-000000000000', 'f0000000-0000-4000-8000-000000000000', 'POSTAL_ADDRESS', null, null, '85188', 'SUNDSVALL', 'Sverige', '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000001', 'f0000000-0000-4000-8000-000000000000', 'VISITING_ADDRESS', null, 'SKEPPARPLATSEN 1', '85234', 'SUNDSVALL', null, '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000002', 'f0000000-0000-4000-8000-000000000001', 'POSTAL_ADDRESS', null, 'BOX 716', '85121', 'SUNDSVALL', 'Sverige', '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000003', 'f0000000-0000-4000-8000-000000000001', 'VISITING_ADDRESS', null, 'Sidsjövägen 2', '85233', 'SUNDSVALL', null, '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000004', 'f0000000-0000-4000-8000-000000000002', 'POSTAL_ADDRESS', null, 'BOX 728', '85121', 'SUNDSVALL', 'Sverige', '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000005', 'f0000000-0000-4000-8000-000000000002', 'VISITING_ADDRESS', null, 'Ortviksvägen 80', '85633', 'SUNDSVALL', null, '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000006', 'f0000000-0000-4000-8000-000000000003', 'POSTAL_ADDRESS', null, 'MERLOVÄGEN 5', '86134', 'TIMRÅ', 'Sverige', '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000007', 'f0000000-0000-4000-8000-000000000003', 'VISITING_ADDRESS', null, 'MERLOVÄGEN 5', '86134', 'TIMRÅ', null, '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000008', 'f0000000-0000-4000-8000-000000000004', 'POSTAL_ADDRESS', null, null, '91380', 'Obbola', 'Sverige', '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000009', 'f0000000-0000-4000-8000-000000000004', 'VISITING_ADDRESS', null, 'Linjevägen 33', '91342', 'Obbola', null, '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000010', 'f0000000-0000-4000-8000-000000000005', 'POSTAL_ADDRESS', null, null, '94187', 'Piteå', 'Sverige', '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000011', 'f0000000-0000-4000-8000-000000000005', 'VISITING_ADDRESS', null, 'Munksundsvägen', '94153', 'Piteå', null, '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000012', 'f0000000-0000-4000-8000-000000000006', 'POSTAL_ADDRESS', null, 'Box 805', '85123', 'Sundsvall', 'Sverige', '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000013', 'f0000000-0000-4000-8000-000000000006', 'VISITING_ADDRESS', null, 'Sjöfartsvägen 7', '85634', 'Sundsvall', null, '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000014', 'f0000000-0000-4000-8000-000000000007', 'POSTAL_ADDRESS', null, 'Renmarkstorget 12 C', '90326', 'Umeå', 'Sverige', '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000015', 'f0000000-0000-4000-8000-000000000007', 'VISITING_ADDRESS', null, 'Renmarkstorget 12 C', '90326', 'Umeå', null, '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000016', 'f0000000-0000-4000-8000-000000000008', 'POSTAL_ADDRESS', null, 'Bruksvägen 15', '87330', 'Bollstabruk', 'Sverige', '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000017', 'f0000000-0000-4000-8000-000000000008', 'VISITING_ADDRESS', null, 'Bruksvägen 15', '87330', 'Bollstabruk', null, '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000018', 'f0000000-0000-4000-8000-000000000009', 'POSTAL_ADDRESS', null, 'Skönsbergsvägen 3', '85641', 'Sundsvall', 'Sverige', '2026-01-01 12:00:00'),
       ('fa000000-0000-4000-8000-000000000019', 'f0000000-0000-4000-8000-000000000009', 'VISITING_ADDRESS', null, 'Skönsbergsvägen 3', '85641', 'Sundsvall', null, '2026-01-01 12:00:00');

insert into enterprise_workplace_sni_code (id, workplace_id, ordinal, sni_code, name, created)
values ('fb000000-0000-4000-8000-000000000000', 'f0000000-0000-4000-8000-000000000000', 0, '70100', 'Verksamheter som utövas av huvudkontor', '2026-01-01 12:00:00'),
       ('fb000000-0000-4000-8000-000000000001', 'f0000000-0000-4000-8000-000000000001', 0, '70100', 'Verksamheter som utövas av huvudkontor', '2026-01-01 12:00:00'),
       ('fb000000-0000-4000-8000-000000000002', 'f0000000-0000-4000-8000-000000000001', 1, '72190', 'Annan naturvetenskaplig och teknisk forskning och utveckling', '2026-01-01 12:00:00'),
       ('fb000000-0000-4000-8000-000000000003', 'f0000000-0000-4000-8000-000000000002', 0, '86212', 'Annan allmän öppen hälso- och sjukvård, ej primärvård', '2026-01-01 12:00:00'),
       ('fb000000-0000-4000-8000-000000000004', 'f0000000-0000-4000-8000-000000000003', 0, '91012', 'Arkivverksamhet', '2026-01-01 12:00:00'),
       ('fb000000-0000-4000-8000-000000000005', 'f0000000-0000-4000-8000-000000000004', 0, '70100', 'Verksamheter som utövas av huvudkontor', '2026-01-01 12:00:00'),
       ('fb000000-0000-4000-8000-000000000006', 'f0000000-0000-4000-8000-000000000005', 0, '70100', 'Verksamheter som utövas av huvudkontor', '2026-01-01 12:00:00'),
       ('fb000000-0000-4000-8000-000000000007', 'f0000000-0000-4000-8000-000000000006', 0, '70100', 'Verksamheter som utövas av huvudkontor', '2026-01-01 12:00:00'),
       ('fb000000-0000-4000-8000-000000000008', 'f0000000-0000-4000-8000-000000000007', 0, '70100', 'Verksamheter som utövas av huvudkontor', '2026-01-01 12:00:00'),
       ('fb000000-0000-4000-8000-000000000009', 'f0000000-0000-4000-8000-000000000008', 0, '70100', 'Verksamheter som utövas av huvudkontor', '2026-01-01 12:00:00'),
       ('fb000000-0000-4000-8000-000000000010', 'f0000000-0000-4000-8000-000000000009', 0, '70100', 'Verksamheter som utövas av huvudkontor', '2026-01-01 12:00:00');
