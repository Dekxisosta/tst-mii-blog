create table users (
    id uuid primary key,
    username varchar(30) not null,
    email varchar(254) not null,
    password_hash varchar(255) not null,
    display_name varchar(80) not null,
    bio varchar(500),
    role varchar(20) not null,
    enabled boolean not null default true,
    email_verified boolean not null default false,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint uq_users_username unique (username),
    constraint uq_users_email unique (email),
    constraint ck_users_username_lower check (username = lower(username)),
    constraint ck_users_email_lower check (email = lower(email)),
    constraint ck_users_role check (role in ('USER', 'AUTHOR', 'EDITOR', 'ADMIN'))
);
