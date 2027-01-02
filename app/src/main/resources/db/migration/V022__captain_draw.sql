-- Organizer-only snapshots, serialized by the existing tournament row lock.
CREATE TABLE captain_draw (
    tournament_id uuid NOT NULL REFERENCES tournament(id) ON DELETE CASCADE,
    version integer NOT NULL CHECK (version > 0),
    request_key uuid NOT NULL,
    active boolean NOT NULL,
    snapshot jsonb NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (tournament_id, version),
    UNIQUE (tournament_id, request_key)
);
