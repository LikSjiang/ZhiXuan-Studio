create table workbench_asset (
    id uuid primary key,
    project_id uuid not null references workbench_project (id) on delete cascade,
    kind varchar(32) not null,
    original_name varchar(255) not null,
    media_type varchar(100) not null,
    byte_size integer not null,
    sha256 bytea not null,
    storage_key varchar(512) not null,
    width integer,
    height integer,
    created_at timestamptz not null default now(),
    constraint workbench_asset_kind_check check (kind in ('map_background')),
    constraint workbench_asset_media_type_check check (
        media_type in ('image/png', 'image/jpeg', 'image/webp')
    ),
    constraint workbench_asset_size_check check (
        byte_size > 0 and byte_size <= 10485760
    ),
    constraint workbench_asset_sha256_len check (octet_length(sha256) = 32),
    constraint workbench_asset_dimensions_check check (
        (width is null and height is null)
        or (width > 0 and height > 0)
    )
);

create unique index workbench_asset_storage_key_uq
    on workbench_asset (storage_key);

create unique index workbench_asset_project_digest_uq
    on workbench_asset (project_id, kind, sha256);

create index workbench_asset_project_created_idx
    on workbench_asset (project_id, created_at desc);
