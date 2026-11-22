-- Spring Modulith: Event Publication Registry (Events zwischen Modulen werden erst nach Commit zugestellt
-- und bei Fehlern erneut versucht).
create table event_publication (
    id                     uuid primary key,
    listener_id            text        not null,
    event_type             text        not null,
    serialized_event       text        not null,
    publication_date       timestamptz not null,
    completion_date        timestamptz,
    status                 varchar(20),
    completion_attempts    integer     not null default 0,
    last_resubmission_date timestamptz
);
create index event_publication_incomplete on event_publication (completion_date) where completion_date is null;
