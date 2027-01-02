CREATE TABLE captain_draw_invite (
    tournament_id uuid NOT NULL REFERENCES tournament(id) ON DELETE CASCADE,
    draw_version integer NOT NULL,
    request_key uuid NOT NULL,
    token uuid NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL DEFAULT (now() + interval '5 minutes'),
    used_at timestamptz,
    PRIMARY KEY (tournament_id, request_key),
    FOREIGN KEY (tournament_id, draw_version) REFERENCES captain_draw(tournament_id, version)
);
