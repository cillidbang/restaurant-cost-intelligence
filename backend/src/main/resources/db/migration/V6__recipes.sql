create table recipe (
    id         bigint generated always as identity primary key,
    name       varchar(120) not null,
    created_at timestamptz  not null,
    version    bigint       not null default 0
);
create unique index recipe_name_unique on recipe (lower(name));

create table recipe_version (
    id             bigint generated always as identity primary key,
    recipe_id      bigint         not null references recipe (id) on delete cascade,
    number         integer        not null,
    valid_from     timestamptz    not null,
    yield_quantity numeric(19, 6) not null,
    yield_unit     varchar(10)    not null,
    unique (recipe_id, number)
);

create table recipe_component (
    version_id     bigint         not null references recipe_version (id) on delete cascade,
    position       integer        not null,
    ingredient_id  bigint references ingredient (id),
    base_recipe_id bigint references recipe (id),
    quantity       numeric(19, 6) not null,
    unit           varchar(10)    not null,
    usable_percent numeric(5, 2),
    primary key (version_id, position),
    check ((ingredient_id is null) <> (base_recipe_id is null))
);
create index recipe_component_ingredient on recipe_component (ingredient_id);
create index recipe_component_base on recipe_component (base_recipe_id);

create table dish (
    id                bigint generated always as identity primary key,
    name              varchar(120)   not null,
    recipe_id         bigint         not null unique references recipe (id),
    category          varchar(10)    not null,
    gross_price       numeric(19, 4) not null,
    vat_rate          numeric(5, 2)  not null,
    target_cost_ratio numeric(5, 4),
    version           bigint         not null default 0
);
create unique index dish_name_unique on dish (lower(name));
