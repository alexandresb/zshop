create schema if not exists eventuate;

create sequence if not exists eventuate.message_table_id_sequence start 1;

select setval(
   'eventuate.message_table_id_sequence',
   greatest(
           1,
           (round(extract(epoch from current_timestamp) * 1000))::bigint
   ),
   false
);

create table if not exists eventuate.message (
    dbid bigint not null default nextval('eventuate.message_table_id_sequence') primary key,
    id varchar(1000),
    destination text not null,
    headers text not null,
    payload text not null,
    published smallint default 0,
    message_partition smallint,
    creation_time bigint
    );

alter sequence eventuate.message_table_id_sequence owned by eventuate.message.dbid;

create index if not exists message_published_idx on eventuate.message(published, dbid);
