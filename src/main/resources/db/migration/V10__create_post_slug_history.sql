-- The slugs a post had before, so that old links can be redirected and are not given away.
create table post_slug_history (
    id uuid primary key,
    post_id uuid not null,
    old_slug varchar(100) not null,
    created_at timestamptz not null,
    constraint fk_post_slug_history_post foreign key (post_id) references posts (id)
        on delete cascade,
    constraint uq_post_slug_history_old_slug unique (old_slug),
    constraint ck_post_slug_history_slug check (old_slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$')
);

create index ix_post_slug_history_post on post_slug_history (post_id);
