create table tags (
    id uuid primary key,
    name varchar(50) not null,
    slug varchar(100) not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint uq_tags_slug unique (slug),
    constraint ck_tags_slug check (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$')
);
