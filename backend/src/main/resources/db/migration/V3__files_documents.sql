create table stored_file (
    sha256        varchar(64) primary key,
    original_name text        not null,
    media_type    varchar(100) not null,
    size          bigint      not null,
    uploaded_at   timestamptz not null
);

create table purchase_document (
    id            bigint generated always as identity primary key,
    file_sha256   varchar(64)    not null unique references stored_file (sha256),
    status        varchar(20) not null,
    document_type varchar(20),
    document_number varchar(100),
    document_date date,
    supplier_name text,
    total_gross   numeric(19, 4),
    uploaded_at   timestamptz not null,
    version       bigint      not null default 0
);
create index purchase_document_status on purchase_document (status);
