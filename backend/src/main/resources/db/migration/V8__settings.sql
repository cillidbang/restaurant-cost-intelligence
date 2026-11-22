create table setting (
    key        varchar(60) primary key,
    value      varchar(200) not null,
    updated_at timestamptz  not null
);
