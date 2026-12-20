create table verification_tokens (
    id uuid primary key,
    user_id uuid not null,
    type varchar(20) not null,
    token_hash varchar(64) not null,
    expires_at timestamptz not null,
    used_at timestamptz,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint fk_verification_tokens_user foreign key (user_id) references users (id) on delete cascade,
    constraint uq_verification_tokens_hash unique (token_hash),
    constraint ck_verification_tokens_type check (type in ('EMAIL', 'PASSWORD_RESET'))
);

create index ix_verification_tokens_user_type on verification_tokens (user_id, type);
