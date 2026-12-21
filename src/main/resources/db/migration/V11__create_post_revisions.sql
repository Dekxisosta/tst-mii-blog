create table post_revisions (
    id uuid primary key,
    -- The order they were saved in: two revisions can carry the same time.
    sequence_number bigint generated always as identity,
    post_id uuid not null,
    editor_id uuid not null,
    title varchar(200) not null,
    content_md text not null,
    created_at timestamptz not null,
    constraint fk_post_revisions_post foreign key (post_id) references posts (id)
        on delete cascade,
    constraint fk_post_revisions_editor foreign key (editor_id) references users (id),
    constraint ck_post_revisions_content_md check (char_length(content_md) <= 100000)
);

create index ix_post_revisions_post on post_revisions (post_id, sequence_number desc);
create index ix_post_revisions_editor on post_revisions (editor_id);
