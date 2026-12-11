alter table workspace
    add column switching boolean not null default false;

create table backup_job (
    id uuid primary key default gen_random_uuid(),
    workspace_id uuid not null references workspace (id) on delete cascade,
    requested_by uuid not null references author_account (id),
    device_id uuid,
    status varchar(16) not null check (status in ('pending', 'generating', 'ready', 'failed')),
    retention_days integer not null check (retention_days between 1 and 30),
    snapshot_at timestamptz,
    book_count integer,
    includes_unsynced_devices boolean not null default false,
    email_requested boolean not null default false,
    email_status varchar(32) not null default 'not_requested',
    email_failure_reason text,
    email_attempted_at timestamptz,
    error_code varchar(64),
    error_message text,
    created_at timestamptz not null default now(),
    completed_at timestamptz,
    expires_at timestamptz
);
create index backup_job_workspace_idx on backup_job (workspace_id, created_at desc);

create table backup_package (
    backup_id uuid primary key references backup_job (id) on delete cascade,
    storage_path text not null,
    size_bytes bigint not null,
    checksum varchar(64) not null,
    created_at timestamptz not null default now()
);

create table restore_job (
    id uuid primary key default gen_random_uuid(),
    workspace_id uuid not null references workspace (id) on delete cascade,
    target_workspace_id uuid references workspace (id),
    status varchar(16) not null check (status in ('verifying', 'importing', 'ready', 'failed')),
    verify_only boolean not null default false,
    backup_schema_version integer,
    backup_created_at timestamptz,
    verification jsonb not null default '{}'::jsonb,
    checks jsonb not null default '[]'::jsonb,
    error_code varchar(64),
    error_message text,
    created_at timestamptz not null default now(),
    completed_at timestamptz
);
create index restore_job_workspace_idx on restore_job (workspace_id, created_at desc);

create table restore_switch_preview (
    id uuid primary key default gen_random_uuid(),
    workspace_id uuid not null references workspace (id) on delete cascade,
    restore_id uuid not null references restore_job (id) on delete cascade,
    target_workspace_id uuid not null references workspace (id),
    fingerprint varchar(64) not null,
    changes jsonb not null default '[]'::jsonb,
    issues jsonb not null default '[]'::jsonb,
    created_at timestamptz not null default now(),
    expires_at timestamptz not null
);
