-- Consecutive sign-in attempts without success. Not tied to users by a foreign key, because unknown
-- logins are counted too; the key is a hash, so no login name or email is stored.
create table login_attempts (
    account_key varchar(64) primary key,
    attempts integer not null,
    locked_until timestamptz,
    created_at timestamptz not null,
    updated_at timestamptz not null
);

create index ix_login_attempts_updated on login_attempts (updated_at);
