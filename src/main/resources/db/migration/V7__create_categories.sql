create table categories (
    id uuid primary key,
    name varchar(100) not null,
    slug varchar(100) not null,
    description varchar(500),
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint uq_categories_slug unique (slug),
    constraint ck_categories_slug check (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$')
);

-- Two categories must not differ only in the case of their names.
create unique index uq_categories_name on categories (lower(name));

-- A post needs a category, so there is one from the start.
insert into categories (id, name, slug, created_at, updated_at)
values (gen_random_uuid(), 'Uncategorized', 'uncategorized', now(), now());
