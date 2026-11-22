alter table extraction_run add column source_lines jsonb;
alter table line_item add column source_box varchar(120);
