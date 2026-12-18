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
