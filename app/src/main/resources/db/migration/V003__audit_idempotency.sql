-- Module 1 shared foundations: append-only audit log and idempotency keys.

CREATE TABLE audit_log (
    id            uuid        PRIMARY KEY,
    tournament_id uuid        NULL,
    actor_type    text        NOT NULL CHECK (actor_type IN ('ADMIN', 'ORGANIZER', 'SCORER', 'SYSTEM')),
    actor_id      uuid        NULL,
    action        text        NOT NULL,
    entity        text        NOT NULL,
    entity_id     uuid        NULL,
    before        jsonb       NULL,
    after         jsonb       NULL,
    at            timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX audit_log_tournament_ix ON audit_log (tournament_id, at);

-- Append-only: block UPDATE and DELETE at the database level, whichever database user is used.
CREATE FUNCTION audit_log_block_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'audit_log is append-only';
END;
$$;
CREATE TRIGGER audit_log_append_only BEFORE UPDATE OR DELETE ON audit_log
    FOR EACH ROW EXECUTE FUNCTION audit_log_block_change();

CREATE TABLE idempotency_key (
    actor_id        uuid        NOT NULL REFERENCES app_user (id),
    key             uuid        NOT NULL,
    tournament_id   uuid        NULL,
    request_hash    text        NOT NULL,
    response_status int         NULL,
    response_body   jsonb       NULL,
    created_at      timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT idempotency_key_pk PRIMARY KEY (actor_id, key)
);
CREATE INDEX idempotency_key_created_ix ON idempotency_key (created_at);
