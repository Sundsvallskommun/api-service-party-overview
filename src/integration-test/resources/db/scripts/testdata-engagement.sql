-- Engagements of the customers in testdata-customer.sql. Two of Anna's engagements share source_modified, so that the
-- id decides their order.
insert into engagement (id, customer_id, municipality_id, namespace, object_type, source, object_id, reference, category, title, status, valid_from, valid_to,
                        source_created, source_modified, created)
values ('1e000000-0000-4000-8000-000000000001', 'c0000000-0000-4000-8000-000000000001', '2281', 'CONTACTCENTER', 'ERRAND', 'SUPPORT_MANAGEMENT', 'errand-1', 'KC-20260001', 'COMPLAINT',
        'Snöröjning', 'ONGOING', null, null, '2026-10-01 08:00:00', '2026-11-03 10:00:00', '2026-10-01 08:00:01'),
       ('1e000000-0000-4000-8000-000000000002', 'c0000000-0000-4000-8000-000000000001', '2281', 'BYGGR', 'ERRAND', 'CASE_DATA', 'errand-2', 'BYGG-2026-17', 'BUILDING_PERMIT', 'Bygglov',
        'NEW', null, null, '2026-10-02 08:00:00', '2026-11-02 10:00:00', '2026-10-02 08:00:01'),
       ('1e000000-0000-4000-8000-000000000003', 'c0000000-0000-4000-8000-000000000001', '2281', null, 'CONTRACT', 'CONTRACT', 'contract-1', '2026-00042', 'LEASEHOLD', 'Arrende', 'ACTIVE',
        '2026-01-01', null, '2025-12-01 08:00:00', '2026-11-01 10:00:00', '2025-12-01 08:00:01'),
       ('1e000000-0000-4000-8000-000000000004', 'c0000000-0000-4000-8000-000000000001', '2281', 'CONTACTCENTER', 'ASSET', 'PARTY_ASSETS', 'asset-1', 'PRH-0001', 'PARKINGPERMIT',
        'Parkeringstillstånd', 'ACTIVE', '2026-06-01', '2027-05-31', '2026-06-01 08:00:00', '2026-11-03 10:00:00', '2026-06-01 08:00:01'),
       ('1e000000-0000-4000-8000-000000000005', 'c0000000-0000-4000-8000-000000000004', '2281', 'CONTACTCENTER', 'ERRAND', 'SUPPORT_MANAGEMENT', 'errand-5', 'KC-20260005', 'QUESTION',
        'Fråga om faktura', 'SOLVED', null, null, '2026-09-01 08:00:00', '2026-09-02 10:00:00', '2026-09-01 08:00:01'),
       -- SCA's asset and contract without a namespace, as PARTY_ASSETS and CONTRACT publish them
       ('1e000000-0000-4000-8000-000000000006', 'c0000000-0000-4000-8000-000000000004', '2281', null, 'ASSET', 'PARTY_ASSETS', 'asset-6', 'PRH-0006', 'PARKINGPERMIT',
        'Parkeringstillstånd', 'ACTIVE', '2026-04-01', '2027-03-31', '2026-04-01 08:00:00', '2026-04-01 08:00:00', '2026-04-01 08:00:01'),
       ('1e000000-0000-4000-8000-000000000007', 'c0000000-0000-4000-8000-000000000004', '2281', null, 'CONTRACT', 'CONTRACT', 'contract-7', '2026-00077', 'LEASEHOLD', null, 'ACTIVE',
        '2026-01-01', null, '2025-11-01 08:00:00', '2026-08-01 10:00:00', '2025-11-01 08:00:01');

insert into engagement_role (engagement_id, role, created)
values ('1e000000-0000-4000-8000-000000000001', 'PRIMARY', '2026-10-01 08:00:01'),
       ('1e000000-0000-4000-8000-000000000001', 'APPLICANT', '2026-10-01 08:00:01'),
       ('1e000000-0000-4000-8000-000000000002', 'APPLICANT', '2026-10-02 08:00:01'),
       ('1e000000-0000-4000-8000-000000000003', 'LESSEE', '2025-12-01 08:00:01'),
       ('1e000000-0000-4000-8000-000000000005', 'PRIMARY', '2026-09-01 08:00:01'),
       ('1e000000-0000-4000-8000-000000000006', 'OWNER', '2026-04-01 08:00:01'),
       ('1e000000-0000-4000-8000-000000000007', 'LESSEE', '2025-11-01 08:00:01');

-- The engagements' own contact details and contact persons, never shown on the customer or on another engagement
insert into contact (id, customer_id, engagement_id, namespace, source, contact_type, party_id, registry_party_id, party_protection, fallback_protection, name, role, version, created)
values ('d1000000-0000-4000-8000-000000000001', 'c0000000-0000-4000-8000-000000000001', '1e000000-0000-4000-8000-000000000001', 'CONTACTCENTER', 'SUPPORT_MANAGEMENT', 'CUSTOMER', null, null,
        null, null, null, null, 0, '2026-10-01 08:00:01'),
       ('d1000000-0000-4000-8000-000000000002', 'c0000000-0000-4000-8000-000000000001', '1e000000-0000-4000-8000-000000000001', 'CONTACTCENTER', 'SUPPORT_MANAGEMENT', 'CONTACT_PERSON',
        '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e62', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e62', null, null, 'Sigrid Skyddad', 'CONTACT', 0, '2026-10-01 08:00:01'),
       ('d1000000-0000-4000-8000-000000000003', 'c0000000-0000-4000-8000-000000000001', '1e000000-0000-4000-8000-000000000001', 'CONTACTCENTER', 'SUPPORT_MANAGEMENT', 'CONTACT_PERSON',
        null, null, 'SECRECY_MARKING', 'UNVERIFIED', 'Olle Okänd', 'GUARDIAN', 0, '2026-10-01 08:00:01'),
       ('d1000000-0000-4000-8000-000000000004', 'c0000000-0000-4000-8000-000000000001', '1e000000-0000-4000-8000-000000000002', 'BYGGR', 'CASE_DATA', 'CUSTOMER', null, null, null, null,
        null, null, 0, '2026-10-02 08:00:01');

-- A contact person with an address in the company's engagement
insert into contact (id, customer_id, engagement_id, namespace, source, contact_type, party_id, registry_party_id, party_protection, fallback_protection, name, role, address_type,
                     care_of, street, postal_code, city, version, created)
values ('d1000000-0000-4000-8000-000000000005', 'c0000000-0000-4000-8000-000000000004', '1e000000-0000-4000-8000-000000000005', 'CONTACTCENTER', 'SUPPORT_MANAGEMENT', 'CONTACT_PERSON',
        '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e63', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e63', null, null, 'Tolvan Tolvansson', 'CONTACT', 'POSTAL_ADDRESS', 'SCA', 'Box 805', '85123',
        'Sundsvall', 0, '2026-09-01 08:00:01');

insert into contact_channel (contact_id, type, value)
values ('d1000000-0000-4000-8000-000000000001', 'EMAIL', 'anna.arende@example.com'),
       ('d1000000-0000-4000-8000-000000000001', 'PHONE', '+46701234567'),
       ('d1000000-0000-4000-8000-000000000002', 'EMAIL', 'sigrid.ombud@example.com'),
       ('d1000000-0000-4000-8000-000000000004', 'EMAIL', 'anna.bygglov@example.com'),
       ('d1000000-0000-4000-8000-000000000005', 'PHONE', '060-19 30 00');

insert into engagement_history (id, engagement_id, type, description, performed_by_type, performed_by, occurred, created)
values ('4e000000-0000-4000-8000-000000000001', '1e000000-0000-4000-8000-000000000001', 'CREATED', 'Ärendet skapades', null, null, '2026-10-01 08:00:00', '2026-10-01 08:00:01'),
       ('4e000000-0000-4000-8000-000000000002', '1e000000-0000-4000-8000-000000000001', 'STATUS_CHANGED', 'Status ändrades till ONGOING', 'ADMINISTRATOR', 'joe01doe', '2026-11-03 10:00:00',
        '2026-11-03 10:00:01'),
       ('4e000000-0000-4000-8000-000000000003', '1e000000-0000-4000-8000-000000000001', 'UPDATED', 'Ärendet uppdaterades', 'ADMINISTRATOR', 'joe01doe', '2026-10-15 09:30:00',
        '2026-10-15 09:30:01');
