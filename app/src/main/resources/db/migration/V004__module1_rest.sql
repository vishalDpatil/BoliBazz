-- Module 1, rest: images and logos, price groups, scorer login, settings templates, tombstones
-- (LLD 3.4, C-39, C-59, C-64).

CREATE TABLE image (
    id            uuid        PRIMARY KEY,
    tournament_id uuid        NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    kind          text        NOT NULL CHECK (kind IN ('LOGO', 'PHOTO')),
    content       bytea       NOT NULL,
    mime          text        NOT NULL,
    width         int         NOT NULL,
    height        int         NOT NULL,
    sha256        text        NOT NULL,
    created_at    timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT image_id_tournament_uq UNIQUE (id, tournament_id)
);

-- A team's logo must belong to the same tournament (BR-ACC-02).
ALTER TABLE team ADD COLUMN logo_image_id uuid NULL;
ALTER TABLE team ADD CONSTRAINT team_logo_same_tournament_fk
    FOREIGN KEY (logo_image_id, tournament_id) REFERENCES image (id, tournament_id);

CREATE TABLE price_group (
    id            uuid PRIMARY KEY,
    tournament_id uuid NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    name          text NOT NULL CHECK (char_length(name) BETWEEN 1 AND 30),
    price         int  NOT NULL CHECK (price > 0),
    version       int  NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX price_group_name_uq ON price_group (tournament_id, lower(name));

CREATE TABLE scorer_login (
    id                   uuid        PRIMARY KEY,
    tournament_id        uuid        NOT NULL UNIQUE REFERENCES tournament (id) ON DELETE CASCADE,
    username             text        NOT NULL CHECK (username ~ '^[a-z0-9._-]{3,30}$'),
    password_hash        text        NOT NULL,
    must_change_password boolean     NOT NULL DEFAULT true,
    status               text        NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DISABLED')),
    credential_version   int         NOT NULL DEFAULT 1,
    failed_attempts      int         NOT NULL DEFAULT 0,
    locked_until         timestamptz NULL,
    created_at           timestamptz NOT NULL DEFAULT now(),
    version              int         NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX scorer_login_username_uq ON scorer_login (lower(username));

-- Owned by the organizer, not a tournament, so it survives tournament deletion (C-59).
CREATE TABLE settings_template (
    id           uuid        PRIMARY KEY,
    owner_id     uuid        NOT NULL REFERENCES app_user (id),
    name         text        NOT NULL CHECK (char_length(name) BETWEEN 3 AND 60),
    rules        jsonb       NOT NULL,
    price_groups jsonb       NOT NULL,
    teams        jsonb       NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    version      int         NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX settings_template_name_uq ON settings_template (owner_id, lower(name));

-- Kept forever; no player or payment data (C-64).
CREATE TABLE tournament_tombstone (
    tournament_id uuid        PRIMARY KEY,
    name          text        NOT NULL,
    owner_id      uuid        NOT NULL,
    deleted_by    uuid        NOT NULL,
    deleted_at    timestamptz NOT NULL DEFAULT now(),
    reason        text        NULL,
    export_file   text        NULL,
    backup_file   text        NULL
);
