-- Empties every table except flyway_schema_history and shedlock. Runs before each integration test that writes data.
set foreign_key_checks = 0;

truncate table contact;
truncate table contact_channel;
truncate table contact_setting;
truncate table contact_setting_channel;
truncate table customer;
truncate table customer_address;
truncate table customer_asserted_protection;
truncate table customer_label;
truncate table engagement;
truncate table engagement_history;
truncate table engagement_role;
truncate table enterprise_proceeding;
truncate table enterprise_profile;
truncate table enterprise_workplace;
truncate table enterprise_workplace_address;
truncate table enterprise_workplace_sni_code;
truncate table label;
truncate table note;
truncate table note_attachment;
truncate table note_attachment_data;
truncate table note_history;
truncate table note_participant;
truncate table party_role;
truncate table registry_person;
truncate table search_index_queue;
truncate table search_reindex_job;
truncate table sni_classification;
truncate table source_object;
truncate table technical_log;

-- The pooled connection keeps the value, and without the checks the cascades do nothing
set foreign_key_checks = 1;
