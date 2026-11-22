create table audit_event (
    id          bigint generated always as identity primary key,
    at          timestamptz  not null,
    action      varchar(80)  not null,
    object_type varchar(60)  not null,
    object_id   varchar(100),
    before      jsonb,
    after       jsonb,
    actor       varchar(10)  not null,
    reason      text
);
create index audit_event_object on audit_event (object_type, object_id);

-- append-only: Änderungen und Löschungen werden auf Datenbankebene verhindert
create function audit_event_immutable() returns trigger language plpgsql as $$
begin
    raise exception 'audit_event ist append-only';
end $$;
create trigger audit_event_no_update before update or delete on audit_event
    for each row execute function audit_event_immutable();
