create index if not exists idx_registry_person_checked_created on registry_person (checked, created);
create index if not exists idx_source_object_object_type_deleted on source_object (object_type, deleted);
