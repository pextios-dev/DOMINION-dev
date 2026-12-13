-- DOMINION core schema: players, sessions, audit trail.
create table player (
    uuid             uuid primary key,
    last_name        varchar(32) not null,
    first_seen       timestamptz not null,
    last_seen        timestamptz not null,
    playtime_seconds bigint      not null default 0 check (playtime_seconds >= 0)
);

create table player_session (
    id             uuid primary key,
    player_uuid    uuid        not null references player (uuid),
    started_at     timestamptz not null,
    last_heartbeat timestamptz not null,
    ended_at       timestamptz,
    check (ended_at is null or ended_at >= started_at)
);

create unique index player_session_one_open on player_session (player_uuid) where ended_at is null;

create table audit_log (
    id          bigint generated always as identity primary key,
    occurred_at timestamptz not null default now(),
    actor       varchar(64) not null,
    action      varchar(64) not null,
    details     text        not null default ''
);

create function audit_log_append_only() returns trigger language plpgsql as $$
begin
    raise exception 'audit_log is append-only';
end
$$;

create trigger audit_log_no_change before update or delete on audit_log
    for each row execute function audit_log_append_only();

create trigger audit_log_no_truncate before truncate on audit_log
    for each statement execute function audit_log_append_only();
