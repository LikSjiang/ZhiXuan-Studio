create table idempotency_record (
    author_id uuid not null references author_account (id) on delete cascade,
    idempotency_key uuid not null,
    method varchar(8) not null,
    path varchar(512) not null,
    request_hash bytea not null,
    response_status smallint not null default 0,
    response_body jsonb,
    created_at timestamptz not null default now(),
    expires_at timestamptz not null,
    constraint idempotency_request_hash_len check (octet_length(request_hash) = 32),
    primary key (author_id, idempotency_key)
);

create index idempotency_expiry_idx on idempotency_record (expires_at);
