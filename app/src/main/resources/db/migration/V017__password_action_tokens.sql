-- One-time setup/reset link tokens and organizer forgot-password requests (C-51 update).

CREATE TABLE password_action_token (
    id          uuid        PRIMARY KEY,
    user_id     uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    token_hash  text        NOT NULL UNIQUE,
    purpose     text        NOT NULL CHECK (purpose IN ('SETUP', 'RESET')),
    expires_at  timestamptz NOT NULL,
    used_at     timestamptz NULL,
    created_by  uuid        NULL REFERENCES app_user (id) ON DELETE SET NULL,
    created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX password_action_token_open_user_ix
    ON password_action_token (user_id)
    WHERE used_at IS NULL;

CREATE TABLE password_reset_request (
    id                 uuid        PRIMARY KEY,
    user_id            uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    username_submitted text        NOT NULL,
    status             text        NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'RESOLVED', 'DISMISSED')),
    created_at         timestamptz NOT NULL DEFAULT now(),
    resolved_at        timestamptz NULL,
    resolved_by        uuid        NULL REFERENCES app_user (id) ON DELETE SET NULL
);
CREATE INDEX password_reset_request_pending_ix
    ON password_reset_request (status, created_at DESC);
