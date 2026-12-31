-- Standalone tournament owners (not tied to a team until Chitthi draw assigns them).
CREATE TABLE tournament_owner (
    id             uuid        PRIMARY KEY,
    tournament_id  uuid        NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    name           text        NOT NULL CHECK (char_length(name) BETWEEN 1 AND 80),
    photo_image_id uuid        NULL,
    created_at     timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT tournament_owner_photo_same_tournament_fk
        FOREIGN KEY (photo_image_id, tournament_id) REFERENCES image (id, tournament_id)
);
CREATE UNIQUE INDEX tournament_owner_tid_name_uq ON tournament_owner (tournament_id, lower(name));
