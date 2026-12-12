create table workbench_project (
    id uuid primary key,
    workspace_id uuid not null references workspace (id) on delete cascade,
    title varchar(200) not null,
    author_name varchar(128) not null default '',
    status varchar(16) not null default 'active',
    revision bigint not null default 1,
    schema_version integer not null default 1,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint workbench_project_title_not_blank check (btrim(title) <> ''),
    constraint workbench_project_status_check check (status in ('active', 'archived')),
    constraint workbench_project_revision_check check (revision >= 1),
    constraint workbench_project_schema_version_check check (schema_version >= 1)
);

create index workbench_project_workspace_updated_idx
    on workbench_project (workspace_id, status, updated_at desc);

create table workbench_document (
    project_id uuid primary key references workbench_project (id) on delete cascade,
    payload jsonb not null,
    payload_bytes integer not null,
    updated_at timestamptz not null default now(),
    constraint workbench_document_object_check check (jsonb_typeof(payload) = 'object'),
    constraint workbench_document_size_check check (
        payload_bytes > 0 and payload_bytes <= 8388608
    )
);

create table workbench_snapshot (
    id uuid primary key,
    project_id uuid not null references workbench_project (id) on delete cascade,
    project_revision bigint not null,
    reason varchar(24) not null,
    label varchar(120) not null default '',
    payload jsonb not null,
    payload_bytes integer not null,
    created_at timestamptz not null default now(),
    constraint workbench_snapshot_revision_check check (project_revision >= 1),
    constraint workbench_snapshot_reason_check check (
        reason in ('manual', 'auto', 'pre_restore', 'pre_import')
    ),
    constraint workbench_snapshot_size_check check (
        payload_bytes > 0 and payload_bytes <= 8388608
    )
);

create index workbench_snapshot_project_created_idx
    on workbench_snapshot (project_id, created_at desc);
