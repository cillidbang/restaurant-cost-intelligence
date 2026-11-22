create table ingredient (
    id               bigint generated always as identity primary key,
    name             varchar(120) not null,
    base_unit        varchar(10)  not null,
    density_kg_per_l numeric(19, 6),
    piece_weight_kg  numeric(19, 6),
    version          bigint       not null default 0
);
create unique index ingredient_name_unique on ingredient (lower(name));

create table supplier (
    id              bigint generated always as identity primary key,
    name            varchar(200) not null,
    normalized_name varchar(200) not null,
    vat_id          varchar(20),
    tax_number      varchar(30),
    address         varchar(500),
    version         bigint       not null default 0
);
create unique index supplier_vat_id_unique on supplier (vat_id) where vat_id is not null;

create table supplier_iban (
    supplier_id bigint      not null references supplier (id) on delete cascade,
    position    integer     not null,
    iban        varchar(40) not null,
    primary key (supplier_id, position)
);
create index supplier_iban_iban on supplier_iban (iban);
