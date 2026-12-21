create table posts (
    id uuid primary key,
    author_id uuid not null,
    category_id uuid not null,
    title varchar(200) not null,
    slug varchar(100) not null,
    excerpt varchar(500),
    content_md text not null,
    content_html text not null,
    -- Worked out from the HTML when it is saved, so that lists need not load the content.
    reading_time_minutes integer not null,
    -- No foreign key until media exists (M3).
    cover_media_id uuid,
    status varchar(20) not null,
    publish_at timestamptz,
    published_at timestamptz,
    view_count bigint not null default 0,
    deleted_at timestamptz,
    version bigint not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint fk_posts_author foreign key (author_id) references users (id),
    -- Also covers deleted posts, so their category cannot be deleted either.
    constraint fk_posts_category foreign key (category_id) references categories (id),
    constraint uq_posts_slug unique (slug),
    constraint ck_posts_slug check (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    constraint ck_posts_content_md check (char_length(content_md) <= 100000),
    constraint ck_posts_status check (status in ('DRAFT', 'SCHEDULED', 'PUBLISHED', 'ARCHIVED')),
    constraint ck_posts_reading_time check (reading_time_minutes >= 1),
    constraint ck_posts_view_count check (view_count >= 0)
);

create index ix_posts_status_published_at on posts (status, published_at desc);
create index ix_posts_author on posts (author_id);
create index ix_posts_category on posts (category_id);

create table post_tags (
    post_id uuid not null,
    tag_id uuid not null,
    constraint pk_post_tags primary key (post_id, tag_id),
    constraint fk_post_tags_post foreign key (post_id) references posts (id) on delete cascade,
    constraint fk_post_tags_tag foreign key (tag_id) references tags (id)
);

create index ix_post_tags_tag on post_tags (tag_id);
