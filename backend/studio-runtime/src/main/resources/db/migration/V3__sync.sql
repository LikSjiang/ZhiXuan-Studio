create table sync_change (
    seq bigserial primary key,
    workspace_id uuid not null references workspace (id) on delete cascade,
    book_id uuid not null,
    object_type varchar(32) not null,
    object_id uuid not null,
    change_type varchar(16) not null check (change_type in ('upsert', 'delete')),
    version bigint not null,
    payload jsonb,
    created_at timestamptz not null default now(),
    foreign key (workspace_id, book_id) references book (workspace_id, id) on delete cascade
);
create index sync_change_book_seq_idx on sync_change (book_id, seq);

create table sync_operation_receipt (
    id uuid primary key default gen_random_uuid(),
    workspace_id uuid not null references workspace (id) on delete cascade,
    book_id uuid not null,
    mutation_id uuid not null,
    object_type varchar(32) not null,
    object_id uuid not null,
    operation varchar(16) not null,
    base_version bigint,
    applied_version bigint,
    status varchar(16) not null,
    result jsonb,
    created_at timestamptz not null default now(),
    unique (workspace_id, mutation_id),
    foreign key (workspace_id, book_id) references book (workspace_id, id) on delete cascade
);

create table sync_cursor (
    workspace_id uuid not null references workspace (id) on delete cascade,
    device_id uuid not null,
    book_id uuid not null,
    cursor bigint not null default 0,
    updated_at timestamptz not null default now(),
    primary key (workspace_id, device_id, book_id),
    foreign key (workspace_id, book_id) references book (workspace_id, id) on delete cascade
);

create table sync_conflict (
    id uuid primary key default gen_random_uuid(),
    workspace_id uuid not null references workspace (id) on delete cascade,
    book_id uuid not null,
    object_type varchar(32) not null,
    object_id uuid not null,
    mutation_id uuid,
    base_version bigint,
    server_version bigint,
    local_payload jsonb,
    server_payload jsonb,
    conflict_kind varchar(32) not null,
    status varchar(16) not null default 'open',
    created_at timestamptz not null default now(),
    resolved_at timestamptz,
    foreign key (workspace_id, book_id) references book (workspace_id, id) on delete cascade
);
create index sync_conflict_open_idx on sync_conflict (workspace_id, book_id, status);
