alter table content_item add column language varchar(2) default 'vi' not null;
alter table content_item add constraint ck_content_item_language check (language in ('vi', 'en'));
