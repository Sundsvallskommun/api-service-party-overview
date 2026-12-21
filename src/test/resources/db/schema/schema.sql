
    create table contact (
        id varchar(36) not null,
        address_type varchar(32),
        care_of varchar(255),
        city varchar(255),
        country varchar(255),
        postal_code varchar(16),
        street varchar(255),
        contact_type varchar(32) not null,
        created datetime(6) not null,
        created_by varchar(255),
        fallback_protection varchar(32),
        modified datetime(6),
        modified_by varchar(255),
        name varchar(255),
        namespace varchar(32),
        party_id varchar(36),
        party_protection varchar(32),
        registry_party_id varchar(36),
        role varchar(64),
        source varchar(64) not null,
        version bigint not null,
        customer_id varchar(36) not null,
        engagement_id varchar(36),
        primary key (id)
    ) engine=InnoDB;

    create table contact_channel (
        contact_id varchar(36) not null,
        type varchar(32) not null,
        value varchar(255) collate utf8mb4_bin not null,
        primary key (contact_id, type, value)
    ) engine=InnoDB;

    create table contact_setting (
        id varchar(36) not null,
        created datetime(6) not null,
        modified datetime(6),
        municipality_id varchar(8) not null,
        party_id varchar(36) not null,
        setting_id varchar(255) not null,
        source_modified datetime(6) not null,
        primary key (id)
    ) engine=InnoDB;

    create table contact_setting_channel (
        contact_setting_id varchar(36) not null,
        type varchar(32) not null,
        value varchar(255) collate utf8mb4_bin not null,
        primary key (contact_setting_id, type, value)
    ) engine=InnoDB;

    create table customer (
        id varchar(36) not null,
        created datetime(6) not null,
        legal_entity_not_found_checked datetime(6),
        modified datetime(6),
        municipality_id varchar(8) not null,
        name varchar(255),
        name_address_source_modified datetime(6),
        party_id varchar(36) not null,
        party_type varchar(16) not null,
        protection_level varchar(32) not null,
        registry_party_id varchar(36),
        registry_party_unknown bit not null,
        primary key (id)
    ) engine=InnoDB;

    create table customer_address (
        id varchar(36) not null,
        address_type varchar(32) not null,
        care_of varchar(255),
        city varchar(255),
        country varchar(255),
        postal_code varchar(16),
        street varchar(255),
        created datetime(6) not null,
        customer_id varchar(36) not null,
        primary key (id)
    ) engine=InnoDB;

    create table customer_asserted_protection (
        id varchar(36) not null,
        created datetime(6) not null,
        modified datetime(6),
        protection varchar(32) not null,
        source varchar(64) not null,
        customer_id varchar(36) not null,
        primary key (id)
    ) engine=InnoDB;

    create table customer_label (
        created datetime(6) not null,
        created_by varchar(255) not null,
        customer_id varchar(36) not null,
        label_id varchar(36) not null,
        primary key (customer_id, label_id)
    ) engine=InnoDB;

    create table engagement (
        id varchar(36) not null,
        category varchar(255),
        created datetime(6) not null,
        modified datetime(6),
        municipality_id varchar(8) not null,
        namespace varchar(32),
        object_id varchar(255) not null,
        object_type varchar(32) not null,
        party_protection varchar(32),
        reference varchar(255),
        source varchar(64) not null,
        source_created datetime(6),
        source_modified datetime(6) not null,
        status varchar(255),
        title varchar(512),
        valid_from date,
        valid_to date,
        customer_id varchar(36) not null,
        primary key (id)
    ) engine=InnoDB;

    create table engagement_history (
        id varchar(36) not null,
        created datetime(6) not null,
        description varchar(1024),
        occurred datetime(6) not null,
        performed_by varchar(255),
        performed_by_type varchar(32),
        type varchar(64) not null,
        engagement_id varchar(36) not null,
        primary key (id)
    ) engine=InnoDB;

    create table engagement_role (
        role varchar(64) collate utf8mb4_bin not null,
        created datetime(6) not null,
        engagement_id varchar(36) not null,
        primary key (engagement_id, role)
    ) engine=InnoDB;

    create table enterprise_proceeding (
        id varchar(36) not null,
        code varchar(32),
        created datetime(6) not null,
        name varchar(255),
        started date,
        customer_id varchar(36) not null,
        primary key (id)
    ) engine=InnoDB;

    create table enterprise_profile (
        customer_id varchar(36) not null,
        business_description text,
        company_form varchar(64),
        content_hash varchar(64) not null,
        created datetime(6) not null,
        deregistered date,
        deregistration_reason_code varchar(32),
        deregistration_reason_name varchar(255),
        email varchar(255),
        employee_size_code varchar(8),
        employee_size_name varchar(64),
        fetched datetime(6) not null,
        legal_form_code varchar(8),
        legal_form_name varchar(255),
        modified datetime(6),
        phone_number varchar(255),
        registered date,
        registered_office_municipality_code varchar(8),
        registered_office_municipality_name varchar(255),
        revenue_size_code varchar(8),
        revenue_size_name varchar(64),
        revenue_year integer,
        workplace_count integer,
        primary key (customer_id)
    ) engine=InnoDB;

    create table enterprise_workplace (
        id varchar(36) not null,
        cfar_number varchar(16),
        created datetime(6) not null,
        employee_size_code varchar(8),
        employee_size_name varchar(64),
        main_workplace bit not null,
        name varchar(255),
        ordinal integer not null,
        phone_number varchar(255),
        customer_id varchar(36) not null,
        primary key (id)
    ) engine=InnoDB;

    create table enterprise_workplace_address (
        id varchar(36) not null,
        address_type varchar(32) not null,
        care_of varchar(255),
        city varchar(255),
        country varchar(255),
        postal_code varchar(16),
        street varchar(255),
        created datetime(6) not null,
        workplace_id varchar(36) not null,
        primary key (id)
    ) engine=InnoDB;

    create table enterprise_workplace_sni_code (
        id varchar(36) not null,
        created datetime(6) not null,
        name varchar(255),
        ordinal integer not null,
        sni_code varchar(16) not null,
        workplace_id varchar(36) not null,
        primary key (id)
    ) engine=InnoDB;

    create table label (
        id varchar(36) not null,
        created datetime(6) not null,
        created_by varchar(255) not null,
        municipality_id varchar(8) not null,
        name varchar(64) not null,
        name_key varchar(64) collate utf8mb4_bin as (lower(name)) persistent,
        namespace varchar(32),
        namespace_key varchar(32) collate utf8mb4_bin as (lower(coalesce(namespace, ''))) persistent,
        primary key (id)
    ) engine=InnoDB;

    create table note (
        id varchar(36) not null,
        body text not null,
        created datetime(6) not null,
        created_by varchar(255) not null,
        modified datetime(6),
        modified_by varchar(255),
        namespace varchar(32),
        subject varchar(255),
        version bigint not null,
        customer_id varchar(36) not null,
        primary key (id)
    ) engine=InnoDB;

    create table note_attachment (
        id varchar(36) not null,
        created datetime(6) not null,
        created_by varchar(255) not null,
        file_name varchar(255) not null,
        file_size bigint not null,
        mime_type varchar(255) not null,
        note_id varchar(36) not null,
        primary key (id)
    ) engine=InnoDB;

    create table note_attachment_data (
        note_attachment_id varchar(36) not null,
        created datetime(6) not null,
        data longblob not null,
        primary key (note_attachment_id)
    ) engine=InnoDB;

    create table note_history (
        id varchar(36) not null,
        created datetime(6) not null,
        description varchar(1024),
        occurred datetime(6) not null,
        performed_by varchar(255),
        performed_by_type varchar(32),
        type varchar(64) not null,
        note_id varchar(36) not null,
        primary key (id)
    ) engine=InnoDB;

    create table note_participant (
        note_id varchar(36) not null,
        type varchar(16) not null,
        value varchar(255) collate utf8mb4_bin not null,
        primary key (note_id, type, value)
    ) engine=InnoDB;

    create table party_role (
        id varchar(36) not null,
        classification varchar(32) not null,
        created datetime(6) not null,
        created_by varchar(255),
        municipality_id varchar(8) not null,
        namespace varchar(32),
        namespace_key varchar(32) collate utf8mb4_bin as (lower(coalesce(namespace, ''))) persistent,
        role varchar(64) not null,
        role_key varchar(64) collate utf8mb4_bin as (lower(role)) persistent,
        source varchar(64) not null,
        primary key (id)
    ) engine=InnoDB;

    create table registry_person (
        id varchar(36) not null,
        checked datetime(6),
        classified varchar(32),
        created datetime(6) not null,
        modified datetime(6),
        municipality_id varchar(8) not null,
        party_id varchar(36) not null,
        protected_nr varchar(32),
        protection varchar(32) not null,
        primary key (id)
    ) engine=InnoDB;

    create table search_index_queue (
        customer_id varchar(36) not null,
        attempts integer default 0 not null,
        created datetime(6) not null,
        prioritized bit not null,
        version bigint not null,
        primary key (customer_id)
    ) engine=InnoDB;

    create table search_reindex_job (
        id varchar(36) not null,
        created datetime(6) not null,
        created_by varchar(255) not null,
        finished datetime(6),
        heartbeat datetime(6) not null,
        modified datetime(6),
        status varchar(16) not null,
        primary key (id)
    ) engine=InnoDB;

    create table sni_classification (
        code varchar(16) not null,
        created datetime(6) not null,
        level varchar(16) not null,
        modified datetime(6),
        name varchar(255),
        parent_code varchar(16),
        primary key (code)
    ) engine=InnoDB;

    create table source_object (
        id varchar(36) not null,
        created datetime(6) not null,
        deleted bit not null,
        modified datetime(6),
        municipality_id varchar(8) not null,
        object_id varchar(255) not null,
        object_type varchar(32) not null,
        source varchar(64) not null,
        version bigint not null,
        primary key (id)
    ) engine=InnoDB;

    create table technical_log (
        id varchar(36) not null,
        channel varchar(16) not null,
        created datetime(6) not null,
        message_id varchar(36),
        municipality_id varchar(8) not null,
        object_id varchar(255),
        object_type varchar(32),
        operation varchar(16),
        outcome varchar(32) not null,
        party_id varchar(36) not null,
        performed_by varchar(255),
        protection_level varchar(32),
        request_id varchar(255),
        source varchar(64),
        source_version bigint,
        primary key (id)
    ) engine=InnoDB;

    create index idx_contact_customer_id_engagement_id_namespace 
       on contact (customer_id, engagement_id, namespace);

    create index idx_contact_engagement_id 
       on contact (engagement_id);

    create index idx_contact_party_id 
       on contact (party_id);

    create index idx_contact_registry_party_id 
       on contact (registry_party_id);

    alter table if exists contact_setting 
       add constraint uq_contact_setting_municipality_id_party_id unique (municipality_id, party_id);

    alter table if exists contact_setting 
       add constraint uq_contact_setting_setting_id unique (setting_id);

    create index idx_customer_party_id 
       on customer (party_id);

    create index idx_customer_registry_party_id 
       on customer (registry_party_id);

    alter table if exists customer 
       add constraint uq_customer_municipality_id_party_id unique (municipality_id, party_id);

    create index idx_customer_address_customer_id 
       on customer_address (customer_id);

    alter table if exists customer_asserted_protection 
       add constraint uq_customer_asserted_protection_customer_id_source unique (customer_id, source);

    create index idx_customer_label_label_id 
       on customer_label (label_id);

    create index idx_engagement_customer_id_source_modified 
       on engagement (customer_id, source_modified);

    create index idx_engagement_customer_id_source_created 
       on engagement (customer_id, source_created);

    create index idx_engagement_customer_id_object_type_source_modified 
       on engagement (customer_id, object_type, source_modified);

    create index idx_engagement_customer_id_object_type_source_created 
       on engagement (customer_id, object_type, source_created);

    create index idx_engagement_customer_id_party_protection 
       on engagement (customer_id, party_protection);

    alter table if exists engagement 
       add constraint uq_engagement_source_object_customer_id unique (municipality_id, object_type, object_id, source, customer_id);

    create index idx_engagement_history_engagement_id_occurred 
       on engagement_history (engagement_id, occurred);

    create index idx_enterprise_proceeding_customer_id 
       on enterprise_proceeding (customer_id);

    alter table if exists enterprise_workplace 
       add constraint uq_enterprise_workplace_customer_id_ordinal unique (customer_id, ordinal);

    create index idx_enterprise_workplace_address_workplace_id 
       on enterprise_workplace_address (workplace_id);

    alter table if exists enterprise_workplace_sni_code 
       add constraint uq_enterprise_workplace_sni_code_workplace_id_ordinal unique (workplace_id, ordinal);

    alter table if exists label 
       add constraint uq_label_municipality_id_namespace_key_name_key unique (municipality_id, namespace_key, name_key);

    create index idx_note_customer_id_created 
       on note (customer_id, created);

    create index idx_note_attachment_note_id_created 
       on note_attachment (note_id, created);

    create index idx_note_history_note_id_occurred 
       on note_history (note_id, occurred);

    alter table if exists party_role 
       add constraint uq_party_role_municipality_id_source_namespace_key_role_key unique (municipality_id, source, namespace_key, role_key);

    create index idx_registry_person_checked_created 
       on registry_person (checked, created);

    alter table if exists registry_person 
       add constraint uq_registry_person_party_id unique (party_id);

    create index idx_search_index_queue_prioritized_created_attempts 
       on search_index_queue (prioritized, created, attempts);

    create index idx_search_reindex_job_created 
       on search_reindex_job (created);

    create index idx_sni_classification_parent_code 
       on sni_classification (parent_code);

    create index idx_source_object_object_type_deleted 
       on source_object (object_type, deleted);

    alter table if exists source_object 
       add constraint uq_source_object_municipality_id_object_type_object_id_source unique (municipality_id, object_type, object_id, source);

    create index idx_technical_log_municipality_id_party_id_created 
       on technical_log (municipality_id, party_id, created);

    create index idx_technical_log_municipality_id_created
       on technical_log (municipality_id, created);

    create index idx_technical_log_created 
       on technical_log (created);

    alter table if exists contact 
       add constraint fk_contact_customer_id 
       foreign key (customer_id) 
       references customer (id) 
       on delete cascade;

    alter table if exists contact 
       add constraint fk_contact_engagement_id 
       foreign key (engagement_id) 
       references engagement (id) 
       on delete cascade;

    alter table if exists contact_channel 
       add constraint fk_contact_channel_contact_id 
       foreign key (contact_id) 
       references contact (id) 
       on delete cascade;

    alter table if exists contact_setting_channel 
       add constraint fk_contact_setting_channel_contact_setting_id 
       foreign key (contact_setting_id) 
       references contact_setting (id) 
       on delete cascade;

    alter table if exists customer_address 
       add constraint fk_customer_address_customer_id 
       foreign key (customer_id) 
       references customer (id) 
       on delete cascade;

    alter table if exists customer_asserted_protection 
       add constraint fk_customer_asserted_protection_customer_id 
       foreign key (customer_id) 
       references customer (id) 
       on delete cascade;

    alter table if exists customer_label 
       add constraint fk_customer_label_customer_id 
       foreign key (customer_id) 
       references customer (id) 
       on delete cascade;

    alter table if exists customer_label 
       add constraint fk_customer_label_label_id 
       foreign key (label_id) 
       references label (id) 
       on delete cascade;

    alter table if exists engagement 
       add constraint fk_engagement_customer_id 
       foreign key (customer_id) 
       references customer (id) 
       on delete cascade;

    alter table if exists engagement_history 
       add constraint fk_engagement_history_engagement_id 
       foreign key (engagement_id) 
       references engagement (id) 
       on delete cascade;

    alter table if exists engagement_role 
       add constraint fk_engagement_role_engagement_id 
       foreign key (engagement_id) 
       references engagement (id) 
       on delete cascade;

    alter table if exists enterprise_proceeding 
       add constraint fk_enterprise_proceeding_customer_id 
       foreign key (customer_id) 
       references enterprise_profile (customer_id) 
       on delete cascade;

    alter table if exists enterprise_profile 
       add constraint fk_enterprise_profile_customer_id 
       foreign key (customer_id) 
       references customer (id) 
       on delete cascade;

    alter table if exists enterprise_workplace 
       add constraint fk_enterprise_workplace_customer_id 
       foreign key (customer_id) 
       references enterprise_profile (customer_id) 
       on delete cascade;

    alter table if exists enterprise_workplace_address 
       add constraint fk_enterprise_workplace_address_workplace_id 
       foreign key (workplace_id) 
       references enterprise_workplace (id) 
       on delete cascade;

    alter table if exists enterprise_workplace_sni_code 
       add constraint fk_enterprise_workplace_sni_code_workplace_id 
       foreign key (workplace_id) 
       references enterprise_workplace (id) 
       on delete cascade;

    alter table if exists note 
       add constraint fk_note_customer_id 
       foreign key (customer_id) 
       references customer (id) 
       on delete cascade;

    alter table if exists note_attachment 
       add constraint fk_note_attachment_note_id 
       foreign key (note_id) 
       references note (id) 
       on delete cascade;

    alter table if exists note_attachment_data 
       add constraint fk_note_attachment_data_note_attachment_id 
       foreign key (note_attachment_id) 
       references note_attachment (id) 
       on delete cascade;

    alter table if exists note_history 
       add constraint fk_note_history_note_id 
       foreign key (note_id) 
       references note (id) 
       on delete cascade;

    alter table if exists note_participant 
       add constraint fk_note_participant_note_id 
       foreign key (note_id) 
       references note (id) 
       on delete cascade;

    alter table if exists sni_classification 
       add constraint fk_sni_classification_parent_code 
       foreign key (parent_code) 
       references sni_classification (code);
