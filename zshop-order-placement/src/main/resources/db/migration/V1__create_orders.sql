create sequence orders_seq start with 1 increment by 1;

create table orders (
    id bigint primary key,
    checkout_id uuid not null unique,
    customer_id varchar(255) not null,
    total_amount numeric(19, 2) not null,
    status varchar(50) not null,
    rejection_reason varchar(1024),
    created_at timestamp with time zone not null,
    updated_at timestamp with time zone not null,
    version bigint
);