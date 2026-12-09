create table author_account (
    id uuid primary key default gen_random_uuid(),
    username varchar(64) not null unique,
    display_name varchar(128) not null,
    password_hash varchar(255) not null,
    password_updated_at timestamptz not null default now(),
    created_at timestamptz not null default now()
);

create table workspace (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null references author_account (id),
    name varchar(128) not null default '我的工作区',
    is_active boolean not null default true,
    created_at timestamptz not null default now()
);
create unique index workspace_one_active on workspace (owner_id) where is_active;

create table book (
    id uuid primary key default gen_random_uuid(),
    workspace_id uuid not null references workspace (id) on delete cascade,
    title varchar(200) not null,
    status varchar(16) not null check (status in ('active', 'archived')),
    version bigint not null default 1,
    timeline_revision bigint not null default 1,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
create index book_workspace_idx on book (workspace_id, updated_at desc);

create table chapter (
    id uuid primary key default gen_random_uuid(),
    book_id uuid not null references book (id) on delete cascade,
    title varchar(200) not null,
    position integer not null,
    word_count integer not null default 0,
    content_html text not null default '',
    version bigint not null default 1,
    deleted_at timestamptz,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    unique (book_id, position)
);
create index chapter_book_idx on chapter (book_id) where deleted_at is null;
