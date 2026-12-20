-- Append-only. The target can be of several types, so it has no foreign key.
create table audit_log (
    id uuid primary key,
    actor_id uuid not null,
    action varchar(60) not null,
    target_type varchar(30) not null,
    target_id uuid not null,
    created_at timestamptz not null,
    constraint fk_audit_log_actor foreign key (actor_id) references users (id)
);

create index ix_audit_log_target on audit_log (target_type, target_id);
create index ix_audit_log_actor on audit_log (actor_id);
