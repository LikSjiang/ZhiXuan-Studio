create table auth_session (
    id uuid primary key,
    author_id uuid not null references author_account (id) on delete cascade,
    token_hash bytea not null,
    csrf_token_hash bytea not null,
    device_name varchar(128) not null,
    user_agent varchar(512),
    client_ip_hash bytea,
    created_at timestamptz not null default now(),
    last_seen_at timestamptz not null default now(),
    idle_expires_at timestamptz not null,
    absolute_expires_at timestamptz not null,
    revoked_at timestamptz,
    constraint auth_session_token_hash_len check (octet_length(token_hash) = 32),
    constraint auth_session_csrf_hash_len check (octet_length(csrf_token_hash) = 32),
    constraint auth_session_ip_hash_len check (
        client_ip_hash is null or octet_length(client_ip_hash) = 32
    ),
    constraint auth_session_expiry_order check (
        idle_expires_at <= absolute_expires_at
        and absolute_expires_at > created_at
    )
);

create unique index auth_session_token_hash_uq
    on auth_session (token_hash);

create index auth_session_author_active_idx
    on auth_session (author_id, last_seen_at desc)
    where revoked_at is null;

create index auth_session_expiry_idx
    on auth_session (idle_expires_at, absolute_expires_at)
    where revoked_at is null;
