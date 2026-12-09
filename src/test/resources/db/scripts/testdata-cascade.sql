-- Customer A, an enterprise, has a row in every table under a customer. Customer B, a private person, has some rows of
-- its own, and customer A as a contact person.
insert into customer (id, municipality_id, party_id, party_type, name, protection_level, registry_party_id, registry_party_unknown, created)
values ('customer-a', '2281', 'party-a', 'ENTERPRISE', 'Företaget AB', 'NONE', 'registry-party-a', false, now(6)),
       ('customer-b', '2281', 'party-b', 'PRIVATE', 'Bertil Bengtsson', 'NONE', 'party-b', false, now(6));

insert into customer_address (id, customer_id, address_type, street, postal_code, city, created)
values ('address-a', 'customer-a', 'POSTAL_ADDRESS', 'Storgatan 1', '85230', 'Sundsvall', now(6)),
       ('address-b', 'customer-b', 'POSTAL_ADDRESS', 'Lillgatan 2', '85231', 'Sundsvall', now(6));

insert into customer_asserted_protection (id, customer_id, source, protection, created)
values ('protection-a', 'customer-a', 'CASE_DATA', 'SECRECY_MARKING', now(6));

insert into enterprise_profile (customer_id, legal_form_code, fetched, content_hash, created)
values ('customer-a', '49', now(6), 'hash-a', now(6));

insert into enterprise_workplace (id, customer_id, cfar_number, ordinal, main_workplace, created)
values ('workplace-a', 'customer-a', '12345678', 1, 1, now(6));

insert into enterprise_workplace_address (id, workplace_id, address_type, street, created)
values ('workplace-address-a', 'workplace-a', 'VISITING_ADDRESS', 'Storgatan 1', now(6));

insert into sni_classification (code, level, parent_code, name, created)
values ('I', 'SECTION', null, 'Hotell- och restaurangverksamhet', now(6)),
       ('56', 'DIVISION', 'I', 'Restaurang-, catering- och barverksamhet', now(6)),
       ('561', 'GROUP', '56', 'Restaurangverksamhet', now(6)),
       ('5610', 'CLASS', '561', 'Restaurangverksamhet', now(6)),
       ('56100', 'SUBCLASS', '5610', 'Restaurangverksamhet', now(6));

insert into enterprise_workplace_sni_code (id, workplace_id, ordinal, sni_code, name, created)
values ('sni-code-a', 'workplace-a', 1, '56100', 'Restaurangverksamhet', now(6));

insert into enterprise_proceeding (id, customer_id, code, name, created)
values ('proceeding-a', 'customer-a', 'KK', 'Konkurs', now(6));

insert into engagement (id, customer_id, municipality_id, object_type, source, object_id, source_modified, created)
values ('engagement-a', 'customer-a', '2281', 'ERRAND', 'CASE_DATA', 'errand-1', now(6), now(6)),
       ('engagement-b', 'customer-b', '2281', 'ERRAND', 'CASE_DATA', 'errand-1', now(6), now(6));

insert into engagement_role (engagement_id, role, created)
values ('engagement-a', 'APPLICANT', now(6)),
       ('engagement-b', 'CONTACT', now(6));

insert into engagement_history (id, engagement_id, type, occurred, created)
values ('engagement-history-a', 'engagement-a', 'CREATED', now(6), now(6));

insert into contact (id, customer_id, engagement_id, source, contact_type, party_id, name, version, created)
values ('contact-a', 'customer-a', 'engagement-a', 'CASE_DATA', 'CONTACT_PERSON', 'party-c', 'Kalle Kontakt', 0, now(6)),
       ('contact-b-is-a', 'customer-b', null, 'CASE_DATA', 'CONTACT_PERSON', 'party-a', 'Företaget AB', 0, now(6));

insert into contact_channel (contact_id, type, value)
values ('contact-a', 'EMAIL', 'kalle@x.se'),
       ('contact-b-is-a', 'PHONE', '060123456');

insert into registry_person (id, party_id, municipality_id, protection, created)
values ('registry-person-a', 'registry-party-a', '2281', 'NONE', now(6)),
       ('registry-person-b', 'party-b', '2281', 'NONE', now(6));

insert into contact_setting (id, municipality_id, party_id, setting_id, source_modified, created)
values ('contact-setting-a', '2281', 'party-a', 'setting-a', now(6), now(6));

insert into contact_setting_channel (contact_setting_id, type, value)
values ('contact-setting-a', 'EMAIL', 'info@foretaget.se');

insert into note (id, customer_id, body, created, created_by, version)
values ('note-a', 'customer-a', 'Anteckning om A', now(6), 'joe01doe', 0),
       ('note-b', 'customer-b', 'Anteckning om B', now(6), 'joe01doe', 0);

insert into note_history (id, note_id, type, performed_by_type, performed_by, occurred, created)
values ('note-history-a', 'note-a', 'CREATED', 'AD_ACCOUNT', 'joe01doe', now(6), now(6));

insert into note_participant (note_id, type, value)
values ('note-a', 'AD_ACCOUNT', 'joe01doe');

insert into note_attachment (id, note_id, file_name, mime_type, file_size, created, created_by)
values ('attachment-a', 'note-a', 'a.pdf', 'application/pdf', 3, now(6), 'joe01doe');

insert into note_attachment_data (note_attachment_id, data, created)
values ('attachment-a', x'010203', now(6));

insert into label (id, municipality_id, namespace, name, created, created_by)
values ('label-1', '2281', null, 'VIP', now(6), 'joe01doe'),
       ('label-2', '2281', null, 'Ny kund', now(6), 'joe01doe');

insert into customer_label (customer_id, label_id, created, created_by)
values ('customer-a', 'label-1', now(6), 'joe01doe'),
       ('customer-a', 'label-2', now(6), 'joe01doe'),
       ('customer-b', 'label-1', now(6), 'joe01doe');

insert into source_object (id, municipality_id, object_type, source, object_id, version, deleted, created)
values ('source-object-customer-a', '2281', 'CUSTOMER', 'CASE_DATA', 'party-a', 1, 0, now(6)),
       ('source-object-errand', '2281', 'ERRAND', 'CASE_DATA', 'errand-1', 1, 0, now(6));

insert into technical_log (id, municipality_id, party_id, channel, outcome, created)
values ('log-a', '2281', 'party-a', 'MESSAGE', 'CUSTOMER_CREATED', now(6));

insert into search_index_queue (customer_id, version, attempts, prioritized, created)
values ('customer-a', 0, 0, 0, now(6));
