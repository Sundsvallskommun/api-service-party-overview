create table if not exists customer (
    id                             varchar(36)  not null,
    municipality_id                varchar(8)   not null,
    party_id                       varchar(36)  not null,
    party_type                     varchar(16)  not null,
    name                           varchar(255),
    name_address_source_modified   datetime(6),
    protection_level               varchar(32)  not null,
    registry_party_id              varchar(36),
    registry_party_unknown         bit          not null,
    legal_entity_not_found_checked datetime(6),
    created                        datetime(6)  not null,
    modified                       datetime(6),
    primary key (id),
    constraint uq_customer_municipality_id_party_id unique (municipality_id, party_id),
    index idx_customer_party_id (party_id),
    index idx_customer_registry_party_id (registry_party_id)
) engine = InnoDB;

create table if not exists customer_address (
    id           varchar(36)  not null,
    customer_id  varchar(36)  not null,
    address_type varchar(32)  not null,
    care_of      varchar(255),
    street       varchar(255),
    city         varchar(255),
    country      varchar(255),
    postal_code  varchar(16),
    created      datetime(6)  not null,
    primary key (id),
    index idx_customer_address_customer_id (customer_id),
    constraint fk_customer_address_customer_id foreign key (customer_id) references customer (id) on delete cascade
) engine = InnoDB;

create table if not exists customer_asserted_protection (
    id          varchar(36) not null,
    customer_id varchar(36) not null,
    source      varchar(64) not null,
    protection  varchar(32) not null,
    created     datetime(6) not null,
    modified    datetime(6),
    primary key (id),
    constraint uq_customer_asserted_protection_customer_id_source unique (customer_id, source),
    constraint fk_customer_asserted_protection_customer_id foreign key (customer_id) references customer (id) on delete cascade
) engine = InnoDB;

create table if not exists enterprise_profile (
    customer_id                         varchar(36)  not null,
    legal_form_code                     varchar(8),
    legal_form_name                     varchar(255),
    company_form                        varchar(64),
    registered_office_municipality_code varchar(8),
    registered_office_municipality_name varchar(255),
    registered                          date,
    deregistered                        date,
    deregistration_reason_code          varchar(32),
    deregistration_reason_name          varchar(255),
    employee_size_code                  varchar(8),
    employee_size_name                  varchar(64),
    revenue_size_code                   varchar(8),
    revenue_size_name                   varchar(64),
    revenue_year                        int,
    workplace_count                     int,
    business_description                text,
    email                               varchar(255),
    phone_number                        varchar(255),
    fetched                             datetime(6)  not null,
    content_hash                        varchar(64)  not null,
    created                             datetime(6)  not null,
    modified                            datetime(6),
    primary key (customer_id),
    constraint fk_enterprise_profile_customer_id foreign key (customer_id) references customer (id) on delete cascade
) engine = InnoDB;

create table if not exists enterprise_workplace (
    id                 varchar(36)  not null,
    customer_id        varchar(36)  not null,
    cfar_number        varchar(16),
    name               varchar(255),
    ordinal            int          not null,
    main_workplace     bit          not null,
    employee_size_code varchar(8),
    employee_size_name varchar(64),
    phone_number       varchar(255),
    created            datetime(6)  not null,
    primary key (id),
    constraint uq_enterprise_workplace_customer_id_ordinal unique (customer_id, ordinal),
    constraint fk_enterprise_workplace_customer_id foreign key (customer_id) references enterprise_profile (customer_id) on delete cascade
) engine = InnoDB;

create table if not exists enterprise_workplace_address (
    id           varchar(36)  not null,
    workplace_id varchar(36)  not null,
    address_type varchar(32)  not null,
    care_of      varchar(255),
    street       varchar(255),
    city         varchar(255),
    country      varchar(255),
    postal_code  varchar(16),
    created      datetime(6)  not null,
    primary key (id),
    index idx_enterprise_workplace_address_workplace_id (workplace_id),
    constraint fk_enterprise_workplace_address_workplace_id foreign key (workplace_id) references enterprise_workplace (id) on delete cascade
) engine = InnoDB;

create table if not exists enterprise_workplace_sni_code (
    id           varchar(36)  not null,
    workplace_id varchar(36)  not null,
    ordinal      int          not null,
    sni_code     varchar(16)  not null,
    name         varchar(255),
    created      datetime(6)  not null,
    primary key (id),
    constraint uq_enterprise_workplace_sni_code_workplace_id_ordinal unique (workplace_id, ordinal),
    constraint fk_enterprise_workplace_sni_code_workplace_id foreign key (workplace_id) references enterprise_workplace (id) on delete cascade
) engine = InnoDB;

create table if not exists sni_classification (
    code        varchar(16)  not null,
    level       varchar(16)  not null,
    parent_code varchar(16),
    name        varchar(255),
    created     datetime(6)  not null,
    modified    datetime(6),
    primary key (code),
    index idx_sni_classification_parent_code (parent_code),
    constraint fk_sni_classification_parent_code foreign key (parent_code) references sni_classification (code)
) engine = InnoDB;

create table if not exists enterprise_proceeding (
    id          varchar(36)  not null,
    customer_id varchar(36)  not null,
    code        varchar(32),
    name        varchar(255),
    started     date,
    created     datetime(6)  not null,
    primary key (id),
    index idx_enterprise_proceeding_customer_id (customer_id),
    constraint fk_enterprise_proceeding_customer_id foreign key (customer_id) references enterprise_profile (customer_id) on delete cascade
) engine = InnoDB;

create table if not exists engagement (
    id               varchar(36)  not null,
    customer_id      varchar(36)  not null,
    municipality_id  varchar(8)   not null,
    namespace        varchar(32),
    object_type      varchar(32)  not null,
    source           varchar(64)  not null,
    object_id        varchar(255) not null,
    reference        varchar(255),
    category         varchar(255),
    title            varchar(512),
    status           varchar(255),
    party_protection varchar(32),
    valid_from       date,
    valid_to         date,
    source_created   datetime(6),
    source_modified  datetime(6)  not null,
    created          datetime(6)  not null,
    modified         datetime(6),
    primary key (id),
    constraint uq_engagement_source_object_customer_id unique (municipality_id, object_type, object_id, source, customer_id),
    index idx_engagement_customer_id_source_modified (customer_id, source_modified),
    index idx_engagement_customer_id_source_created (customer_id, source_created),
    index idx_engagement_customer_id_object_type_source_modified (customer_id, object_type, source_modified),
    index idx_engagement_customer_id_object_type_source_created (customer_id, object_type, source_created),
    index idx_engagement_customer_id_party_protection (customer_id, party_protection),
    constraint fk_engagement_customer_id foreign key (customer_id) references customer (id) on delete cascade
) engine = InnoDB;

create table if not exists engagement_role (
    engagement_id varchar(36) not null,
    role          varchar(64) collate utf8mb4_bin not null,
    created       datetime(6) not null,
    primary key (engagement_id, role),
    constraint fk_engagement_role_engagement_id foreign key (engagement_id) references engagement (id) on delete cascade
) engine = InnoDB;

create table if not exists engagement_history (
    id                varchar(36)   not null,
    engagement_id     varchar(36)   not null,
    type              varchar(64)   not null,
    description       varchar(1024),
    performed_by_type varchar(32),
    performed_by      varchar(255),
    occurred          datetime(6)   not null,
    created           datetime(6)   not null,
    primary key (id),
    index idx_engagement_history_engagement_id_occurred (engagement_id, occurred),
    constraint fk_engagement_history_engagement_id foreign key (engagement_id) references engagement (id) on delete cascade
) engine = InnoDB;

create table if not exists contact (
    id                  varchar(36)  not null,
    customer_id         varchar(36)  not null,
    engagement_id       varchar(36),
    namespace           varchar(32),
    source              varchar(64)  not null,
    contact_type        varchar(32)  not null,
    party_id            varchar(36),
    registry_party_id   varchar(36),
    party_protection    varchar(32),
    fallback_protection varchar(32),
    name                varchar(255),
    role                varchar(64),
    address_type        varchar(32),
    care_of             varchar(255),
    street              varchar(255),
    city                varchar(255),
    country             varchar(255),
    postal_code         varchar(16),
    version             bigint       not null,
    created             datetime(6)  not null,
    modified            datetime(6),
    created_by          varchar(255),
    modified_by         varchar(255),
    primary key (id),
    index idx_contact_customer_id_engagement_id_namespace (customer_id, engagement_id, namespace),
    index idx_contact_engagement_id (engagement_id),
    index idx_contact_party_id (party_id),
    index idx_contact_registry_party_id (registry_party_id),
    constraint fk_contact_customer_id foreign key (customer_id) references customer (id) on delete cascade,
    constraint fk_contact_engagement_id foreign key (engagement_id) references engagement (id) on delete cascade
) engine = InnoDB;

create table if not exists contact_channel (
    contact_id varchar(36)                          not null,
    type       varchar(32)                          not null,
    value      varchar(255) collate utf8mb4_bin not null,
    primary key (contact_id, type, value),
    constraint fk_contact_channel_contact_id foreign key (contact_id) references contact (id) on delete cascade
) engine = InnoDB;

create table if not exists registry_person (
    id              varchar(36) not null,
    party_id        varchar(36) not null,
    municipality_id varchar(8)  not null,
    protection      varchar(32) not null,
    classified      varchar(32),
    protected_nr    varchar(32),
    checked         datetime(6),
    created         datetime(6) not null,
    modified        datetime(6),
    primary key (id),
    constraint uq_registry_person_party_id unique (party_id),
    index idx_registry_person_checked_created (checked, created)
) engine = InnoDB;

create table if not exists contact_setting (
    id              varchar(36)  not null,
    municipality_id varchar(8)   not null,
    party_id        varchar(36)  not null,
    setting_id      varchar(255) not null,
    source_modified datetime(6)  not null,
    created         datetime(6)  not null,
    modified        datetime(6),
    primary key (id),
    constraint uq_contact_setting_municipality_id_party_id unique (municipality_id, party_id),
    constraint uq_contact_setting_setting_id unique (setting_id)
) engine = InnoDB;

create table if not exists contact_setting_channel (
    contact_setting_id varchar(36)                          not null,
    type               varchar(32)                          not null,
    value              varchar(255) collate utf8mb4_bin not null,
    primary key (contact_setting_id, type, value),
    constraint fk_contact_setting_channel_contact_setting_id foreign key (contact_setting_id) references contact_setting (id) on delete cascade
) engine = InnoDB;

create table if not exists note (
    id          varchar(36)  not null,
    customer_id varchar(36)  not null,
    namespace   varchar(32),
    subject     varchar(255),
    body        text         not null,
    created     datetime(6)  not null,
    created_by  varchar(255) not null,
    modified    datetime(6),
    modified_by varchar(255),
    version     bigint       not null,
    primary key (id),
    index idx_note_customer_id_created (customer_id, created),
    constraint fk_note_customer_id foreign key (customer_id) references customer (id) on delete cascade
) engine = InnoDB;

create table if not exists note_history (
    id                varchar(36)   not null,
    note_id           varchar(36)   not null,
    type              varchar(64)   not null,
    description       varchar(1024),
    performed_by_type varchar(32),
    performed_by      varchar(255),
    occurred          datetime(6)   not null,
    created           datetime(6)   not null,
    primary key (id),
    index idx_note_history_note_id_occurred (note_id, occurred),
    constraint fk_note_history_note_id foreign key (note_id) references note (id) on delete cascade
) engine = InnoDB;

create table if not exists note_participant (
    note_id varchar(36)                          not null,
    type    varchar(16)                          not null,
    value   varchar(255) collate utf8mb4_bin not null,
    primary key (note_id, type, value),
    constraint fk_note_participant_note_id foreign key (note_id) references note (id) on delete cascade
) engine = InnoDB;

create table if not exists note_attachment (
    id         varchar(36)  not null,
    note_id    varchar(36)  not null,
    file_name  varchar(255) not null,
    mime_type  varchar(255) not null,
    file_size  bigint       not null,
    created    datetime(6)  not null,
    created_by varchar(255) not null,
    primary key (id),
    index idx_note_attachment_note_id_created (note_id, created),
    constraint fk_note_attachment_note_id foreign key (note_id) references note (id) on delete cascade
) engine = InnoDB;

create table if not exists note_attachment_data (
    note_attachment_id varchar(36) not null,
    data               longblob    not null,
    created            datetime(6) not null,
    primary key (note_attachment_id),
    constraint fk_note_attachment_data_note_attachment_id foreign key (note_attachment_id) references note_attachment (id) on delete cascade
) engine = InnoDB;

create table if not exists label (
    id              varchar(36)  not null,
    municipality_id varchar(8)   not null,
    namespace       varchar(32),
    name            varchar(64)  not null,
    namespace_key   varchar(32) collate utf8mb4_bin as (lower(coalesce(namespace, ''))) persistent,
    name_key        varchar(64) collate utf8mb4_bin as (lower(name)) persistent,
    created         datetime(6)  not null,
    created_by      varchar(255) not null,
    primary key (id),
    constraint uq_label_municipality_id_namespace_key_name_key unique (municipality_id, namespace_key, name_key)
) engine = InnoDB;

create table if not exists customer_label (
    customer_id varchar(36)  not null,
    label_id    varchar(36)  not null,
    created     datetime(6)  not null,
    created_by  varchar(255) not null,
    primary key (customer_id, label_id),
    index idx_customer_label_label_id (label_id),
    constraint fk_customer_label_customer_id foreign key (customer_id) references customer (id) on delete cascade,
    constraint fk_customer_label_label_id foreign key (label_id) references label (id) on delete cascade
) engine = InnoDB;

create table if not exists source_object (
    id              varchar(36)  not null,
    municipality_id varchar(8)   not null,
    object_type     varchar(32)  not null,
    source          varchar(64)  not null,
    object_id       varchar(255) not null,
    version         bigint       not null,
    deleted         bit          not null,
    created         datetime(6)  not null,
    modified        datetime(6),
    primary key (id),
    constraint uq_source_object_municipality_id_object_type_object_id_source unique (municipality_id, object_type, object_id, source),
    index idx_source_object_object_type_deleted (object_type, deleted)
) engine = InnoDB;

create table if not exists technical_log (
    id               varchar(36)  not null,
    municipality_id  varchar(8)   not null,
    party_id         varchar(36)  not null,
    channel          varchar(16)  not null,
    message_id       varchar(36),
    request_id       varchar(255),
    source           varchar(64),
    object_type      varchar(32),
    object_id        varchar(255),
    operation        varchar(16),
    source_version   bigint,
    outcome          varchar(32)  not null,
    performed_by     varchar(255),
    protection_level varchar(32),
    created          datetime(6)  not null,
    primary key (id),
    index idx_technical_log_municipality_id_party_id_created (municipality_id, party_id, created),
    index idx_technical_log_municipality_id_created (municipality_id, created),
    index idx_technical_log_created (created)
) engine = InnoDB;

create table if not exists party_role (
    id              varchar(36)  not null,
    municipality_id varchar(8)   not null,
    source          varchar(64)  not null,
    namespace       varchar(32),
    role            varchar(64)  not null,
    namespace_key   varchar(32) collate utf8mb4_bin as (lower(coalesce(namespace, ''))) persistent,
    role_key        varchar(64) collate utf8mb4_bin as (lower(role)) persistent,
    classification  varchar(32)  not null,
    created         datetime(6)  not null,
    created_by      varchar(255),
    primary key (id),
    constraint uq_party_role_municipality_id_source_namespace_key_role_key unique (municipality_id, source, namespace_key, role_key)
) engine = InnoDB;

create table if not exists search_index_queue (
    customer_id varchar(36) not null,
    version     bigint      not null,
    attempts    int         default 0 not null,
    prioritized bit         not null,
    created     datetime(6) not null,
    primary key (customer_id),
    index idx_search_index_queue_prioritized_created_attempts (prioritized, created, attempts)
) engine = InnoDB;

create table if not exists search_reindex_job (
    id         varchar(36)  not null,
    status     varchar(16)  not null,
    heartbeat  datetime(6)  not null,
    finished   datetime(6),
    created_by varchar(255) not null,
    created    datetime(6)  not null,
    modified   datetime(6),
    primary key (id),
    index idx_search_reindex_job_created (created)
) engine = InnoDB;

create table if not exists shedlock (
    name       varchar(64)  not null,
    lock_until timestamp(3) not null,
    locked_at  timestamp(3) not null default current_timestamp(3),
    locked_by  varchar(255) not null,
    primary key (name)
) engine = InnoDB;
