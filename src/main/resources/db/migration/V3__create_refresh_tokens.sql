create table refresh_tokens (
    id uuid primary key,
    user_id uuid not null,
    family_id uuid not null,
    token_hash varchar(64) not null,
    expires_at timestamptz not null,
    revoked_at timestamptz,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint fk_refresh_tokens_user foreign key (user_id) references users (id) on delete cascade,
    constraint uq_refresh_tokens_hash unique (token_hash)
);

create index ix_refresh_tokens_user on refresh_tokens (user_id);
create index ix_refresh_tokens_family on refresh_tokens (family_id);
