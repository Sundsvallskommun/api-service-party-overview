-- The technical log of two parties in 2281 and of the first party in 2262, with created in UTC. The first party is Anna in
-- testdata-customer.sql, and the second party is no customer, as after a deletion of the customer.
insert into technical_log (id, municipality_id, party_id, channel, message_id, request_id, source, object_type, object_id, operation, source_version, outcome, performed_by,
                           protection_level, created)
values ('7e000000-0000-4000-8000-000000000001', '2281', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e61', 'MESSAGE', '6f1d2c3b-4a5e-4f60-8b7a-9c0d1e2f3a41', 'request-1', 'CASE_DATA',
        'ERRAND', 'KC-1', 'UPDATE', 1, 'ENGAGEMENT_CREATED', null, null, '2024-03-01 08:00:00.000'),
       ('7e000000-0000-4000-8000-000000000002', '2281', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e61', 'MESSAGE', '6f1d2c3b-4a5e-4f60-8b7a-9c0d1e2f3a42', 'request-2', 'CASE_DATA',
        'CUSTOMER', null, 'UPDATE', 2, 'PROTECTION_CHANGED', null, 'SECRECY_MARKING', '2024-12-31 23:59:59.999'),
       ('7e000000-0000-4000-8000-000000000003', '2281', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e61', 'REST', null, 'request-3', null, null, null, null, null, 'NOTE_CREATED',
        'joe01doe', null, '2025-01-01 00:00:00.000'),
       ('7e000000-0000-4000-8000-000000000004', '2281', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e61', 'SCHEDULER', null, 'request-4', null, null, null, null, null,
        'PROTECTION_CHANGED', null, 'NONE', '2026-06-01 02:00:00.000'),
       ('7e000000-0000-4000-8000-000000000005', '2281', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e70', 'MESSAGE', '6f1d2c3b-4a5e-4f60-8b7a-9c0d1e2f3a45', 'request-5', 'CASE_DATA',
        'ERRAND', 'KC-2', 'DELETE', 3, 'ENGAGEMENT_REMOVED', null, null, '2024-06-01 08:00:00.000'),
       ('7e000000-0000-4000-8000-000000000006', '2281', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e70', 'REST', null, 'request-6', null, null, null, null, null, 'CUSTOMER_DELETED',
        'ann02doe', null, '2026-01-01 08:00:00.000'),
       ('7e000000-0000-4000-8000-000000000007', '2262', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e61', 'MESSAGE', '6f1d2c3b-4a5e-4f60-8b7a-9c0d1e2f3a47', 'request-7', 'CASE_DATA',
        'ERRAND', 'KC-3', 'UPDATE', 1, 'ENGAGEMENT_CREATED', null, null, '2020-01-01 08:00:00.000');
