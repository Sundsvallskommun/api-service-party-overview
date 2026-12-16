-- Anna's notes, in UTC: one in CONTACTCENTER that has been changed three times, one in BYGGR and one global. Runs
-- after testdata-customer.sql.
insert into note (id, customer_id, namespace, subject, body, created, created_by, modified, modified_by, version)
values ('5e000000-0000-4000-8000-000000000001', 'c0000000-0000-4000-8000-000000000001', 'CONTACTCENTER', 'Samtal om fakturan', 'Anna ringde om sin faktura.', '2026-11-01 08:00:00', 'joe01doe',
        '2026-11-02 08:00:00', 'ann02doe', 3),
       ('5e000000-0000-4000-8000-000000000002', 'c0000000-0000-4000-8000-000000000001', 'BYGGR', null, 'Anna frågade om sitt bygglov.', '2026-11-03 08:00:00', 'joe01doe', null, null, 0),
       ('5e000000-0000-4000-8000-000000000003', 'c0000000-0000-4000-8000-000000000001', null, 'Adressändring', 'Anna har flyttat.', '2026-11-04 08:00:00', 'the-chat-bot', null, null, 0);

insert into note_participant (note_id, type, value)
values ('5e000000-0000-4000-8000-000000000001', 'PARTY_ID', '9a6f1a3e-2c4b-4d5e-8f70-1a2b3c4d5e67'),
       ('5e000000-0000-4000-8000-000000000001', 'CUSTOM', 'Bo Berg'),
       ('5e000000-0000-4000-8000-000000000001', 'AD_ACCOUNT', 'joe01doe');

insert into note_history (id, note_id, type, description, performed_by_type, performed_by, occurred, created)
values ('6e000000-0000-4000-8000-000000000001', '5e000000-0000-4000-8000-000000000001', 'CREATED', null, 'AD_ACCOUNT', 'joe01doe', '2026-11-01 08:00:00', '2026-11-01 08:00:00'),
       ('6e000000-0000-4000-8000-000000000005', '5e000000-0000-4000-8000-000000000001', 'UPDATED', null, 'AD_ACCOUNT', 'joe01doe', '2026-11-01 09:00:00', '2026-11-01 09:00:00'),
       ('6e000000-0000-4000-8000-000000000006', '5e000000-0000-4000-8000-000000000001', 'UPDATED', null, 'CUSTOM', 'the-chat-bot', '2026-11-01 10:00:00', '2026-11-01 10:00:00'),
       ('6e000000-0000-4000-8000-000000000002', '5e000000-0000-4000-8000-000000000001', 'UPDATED', null, 'AD_ACCOUNT', 'ann02doe', '2026-11-02 08:00:00', '2026-11-02 08:00:00'),
       ('6e000000-0000-4000-8000-000000000003', '5e000000-0000-4000-8000-000000000002', 'CREATED', null, 'AD_ACCOUNT', 'joe01doe', '2026-11-03 08:00:00', '2026-11-03 08:00:00'),
       ('6e000000-0000-4000-8000-000000000004', '5e000000-0000-4000-8000-000000000003', 'CREATED', null, 'CUSTOM', 'the-chat-bot', '2026-11-04 08:00:00', '2026-11-04 08:00:00');
