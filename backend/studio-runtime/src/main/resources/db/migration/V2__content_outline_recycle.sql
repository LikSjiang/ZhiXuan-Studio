alter table book
    add column description text not null default '',
    add column cover_attachment_id uuid,
    add column data_schema_version integer not null default 1;

alter table book
    add constraint book_workspace_id_id unique (workspace_id, id);

alter table chapter
    add constraint chapter_book_id_id unique (book_id, id);

alter table chapter drop constraint chapter_book_id_position_key;
create unique index chapter_active_position_key on chapter (book_id, position) where deleted_at is null;

do $$
begin
    if exists (select 1 from chapter where content_html <> '') then
        raise exception 'V2 cannot migrate non-empty chapter.content_html automatically; export or convert the content before retrying';
    end if;
end $$;

alter table chapter drop column content_html;

create table document (
    id uuid primary key default gen_random_uuid(),
    workspace_id uuid not null,
    book_id uuid not null,
    chapter_id uuid not null unique,
    canonical_doc jsonb not null,
    plain_text text not null default '',
    version bigint not null default 1,
    current_revision_id uuid,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    unique (workspace_id, id),
    unique (book_id, id),
    foreign key (workspace_id, book_id) references book (workspace_id, id) on delete cascade,
    foreign key (book_id, chapter_id) references chapter (book_id, id) on delete cascade
);
create index document_book_idx on document (book_id);

create table document_revision (
    id uuid primary key default gen_random_uuid(),
    workspace_id uuid not null,
    book_id uuid not null,
    chapter_id uuid not null,
    document_id uuid not null,
    parent_revision_id uuid,
    canonical_doc jsonb not null,
    plain_text text not null default '',
    content_hash varchar(64) not null,
    byte_size integer not null,
    pinned boolean not null default false,
    save_reason varchar(16) not null check (save_reason in ('autosave', 'manual', 'switch', 'restore')),
    purge_after timestamptz,
    created_at timestamptz not null default now(),
    unique (workspace_id, id),
    unique (book_id, id),
    foreign key (workspace_id, book_id) references book (workspace_id, id) on delete cascade,
    foreign key (book_id, chapter_id) references chapter (book_id, id) on delete cascade,
    foreign key (document_id) references document (id) on delete cascade,
    foreign key (parent_revision_id) references document_revision (id)
);
create index document_revision_chapter_idx on document_revision (chapter_id, created_at desc);
create index document_revision_purge_idx on document_revision (purge_after) where pinned = false;

alter table document
    add constraint document_current_revision_fk
    foreign key (current_revision_id) references document_revision (id);

insert into document (workspace_id, book_id, chapter_id, canonical_doc)
select b.workspace_id, c.book_id, c.id, '{"format":"zx-canonical","formatVersion":1,"blocks":[]}'::jsonb
from chapter c
join book b on b.id = c.book_id
where not exists (select 1 from document d where d.chapter_id = c.id);

create table chapter_delete_preview (
    id uuid primary key default gen_random_uuid(),
    workspace_id uuid not null,
    book_id uuid not null,
    chapter_id uuid not null,
    fingerprint varchar(64) not null,
    base_timeline_revision bigint not null,
    status varchar(16) not null check (status in ('READY', 'BLOCKED', 'PENDING', 'FAILED', 'STALE')),
    changes jsonb not null default '[]'::jsonb,
    issues jsonb not null default '[]'::jsonb,
    created_at timestamptz not null default now(),
    expires_at timestamptz not null,
    foreign key (workspace_id, book_id) references book (workspace_id, id) on delete cascade,
    foreign key (book_id, chapter_id) references chapter (book_id, id) on delete cascade
);

create table recycle_entry (
    id uuid primary key default gen_random_uuid(),
    workspace_id uuid not null,
    book_id uuid not null,
    entity_type varchar(24) not null check (entity_type in ('chapter', 'outlineNode')),
    entity_id uuid not null,
    title varchar(200) not null,
    deleted_at timestamptz not null default now(),
    purge_at timestamptz not null,
    restorable boolean not null default true,
    restored_at timestamptz,
    snapshot jsonb not null default '{}'::jsonb,
    unique (book_id, entity_type, entity_id),
    foreign key (workspace_id, book_id) references book (workspace_id, id) on delete cascade
);
create index recycle_entry_book_idx on recycle_entry (book_id, deleted_at desc);

create table outline_node (
    id uuid primary key default gen_random_uuid(),
    workspace_id uuid not null,
    book_id uuid not null,
    parent_id uuid,
    type varchar(16) not null check (type in ('overview', 'arc', 'volume', 'detail')),
    title varchar(200) not null,
    content text,
    status varchar(16) not null default 'planned' check (status in ('planned', 'in_progress', 'done', 'dropped')),
    pacing_tags jsonb not null default '[]'::jsonb,
    chapter_id uuid,
    position integer not null default 0,
    version bigint not null default 1,
    deleted_at timestamptz,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    unique (book_id, id),
    foreign key (workspace_id, book_id) references book (workspace_id, id) on delete cascade,
    foreign key (book_id, parent_id) references outline_node (book_id, id),
    foreign key (book_id, chapter_id) references chapter (book_id, id)
);
create index outline_node_book_idx on outline_node (book_id, position) where deleted_at is null;

create table idempotency_record (
    id uuid primary key default gen_random_uuid(),
    workspace_id uuid not null references workspace (id) on delete cascade,
    idempotency_key uuid not null,
    request_hash varchar(64) not null,
    response_status integer,
    response_body jsonb,
    created_at timestamptz not null default now(),
    expires_at timestamptz not null,
    unique (workspace_id, idempotency_key)
);
create index idempotency_record_expiry_idx on idempotency_record (expires_at);
