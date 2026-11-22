alter table purchase_document
    add column supplier_id           bigint references supplier (id),
    add column source_format         varchar(20),
    add column progress_step         varchar(120),
    add column failure_message       text,
    add column duplicate_decision    varchar(20),
    add column auto_approved         boolean not null default false,
    add column referenced_document_id bigint references purchase_document (id);
create index purchase_document_supplier_number on purchase_document (supplier_id, document_number);

create table extraction_run (
    id             bigint generated always as identity primary key,
    document_id    bigint      not null references purchase_document (id),
    started_at     timestamptz not null,
    finished_at    timestamptz,
    source_format  varchar(20),
    model          varchar(80),
    prompt_version varchar(200),
    schema_version varchar(20),
    input_hash     varchar(64) not null,
    raw_response   text,
    result         jsonb,
    notices        text,
    error          text
);

create table document_revision (
    id                         bigint generated always as identity primary key,
    document_id                bigint      not null references purchase_document (id),
    number                     integer     not null,
    state                      varchar(20) not null,
    approved_at                timestamptz,
    approved_by                varchar(10),
    extraction_run_id          bigint references extraction_run (id),
    document_type              varchar(20),
    supplier_id                bigint references supplier (id),
    supplier_name              text,
    supplier_vat_id            varchar(30),
    supplier_iban              varchar(40),
    document_number            varchar(100),
    document_date              date,
    delivery_date              date,
    due_date                   date,
    payment_terms              text,
    currency                   varchar(3),
    total_net                  numeric(19, 4),
    total_tax                  numeric(19, 4),
    total_gross                numeric(19, 4),
    referenced_document_number varchar(100),
    multiple_documents         boolean     not null default false,
    suspicious_instructions    boolean     not null default false,
    notices                    text,
    edited                     boolean     not null default false,
    version                    bigint      not null default 0,
    unique (document_id, number)
);
create unique index document_revision_one_draft on document_revision (document_id) where state = 'DRAFT';

create table revision_tax (
    revision_id bigint        not null references document_revision (id) on delete cascade,
    position    integer       not null,
    rate        numeric(5, 2) not null,
    net         numeric(19, 4) not null,
    tax         numeric(19, 4) not null,
    primary key (revision_id, position)
);

create table line_item (
    id                         bigint generated always as identity primary key,
    revision_id                bigint        not null references document_revision (id) on delete cascade,
    position                   integer       not null,
    article_number             varchar(60),
    raw_description            text,
    quantity                   numeric(19, 6),
    raw_unit                   varchar(30),
    package_count              numeric(19, 6),
    package_content            numeric(19, 6),
    package_unit               varchar(10),
    net_unit_price             numeric(19, 6),
    net_total_price            numeric(19, 4),
    gross_unit_price           numeric(19, 6),
    gross_total_price          numeric(19, 4),
    tax_rate                   numeric(5, 2),
    net_derived                boolean       not null default false,
    kind                       varchar(20)   not null,
    discount_target_id         bigint,
    discount_target_confirmed  boolean       not null default false,
    ingredient_id              bigint references ingredient (id),
    assignment_source          varchar(20),
    new_ingredient_name        varchar(120),
    new_ingredient_base_unit   varchar(10),
    credit_kind                varchar(20),
    origin_line_item_id        bigint,
    source_line_ids            text,
    source_page                integer,
    source_text                text,
    source_verified            boolean       not null default true
);
create index line_item_revision on line_item (revision_id);
create index line_item_ingredient on line_item (ingredient_id);

create table acknowledgement (
    revision_id  bigint      not null references document_revision (id) on delete cascade,
    code         varchar(40) not null,
    line_item_id bigint,
    kind         varchar(30) not null,
    at           timestamptz not null
);
create unique index acknowledgement_unique on acknowledgement (revision_id, code, coalesce(line_item_id, 0));

create table ingredient_alias (
    id                     bigint generated always as identity primary key,
    supplier_id            bigint       not null references supplier (id),
    article_number         varchar(60),
    description            text         not null,
    normalized_description text         not null,
    ingredient_id          bigint       not null references ingredient (id),
    package_count          numeric(19, 6),
    package_content        numeric(19, 6),
    package_unit           varchar(10)
);
create unique index ingredient_alias_article on ingredient_alias (supplier_id, article_number) where article_number is not null;
create unique index ingredient_alias_description on ingredient_alias (supplier_id, normalized_description) where article_number is null;

create table purchase_price (
    id               bigint generated always as identity primary key,
    ingredient_id    bigint         not null references ingredient (id),
    supplier_id      bigint         not null references supplier (id),
    line_item_id     bigint         not null,
    revision_id      bigint         not null references document_revision (id),
    document_id      bigint         not null references purchase_document (id),
    price_date       date           not null,
    base_quantity    numeric(19, 6) not null,
    effective_amount numeric(19, 4) not null,
    normalized_price numeric(19, 6),
    superseded_at    timestamptz
);
create index purchase_price_ingredient_date on purchase_price (ingredient_id, price_date);
create index purchase_price_revision on purchase_price (revision_id);
