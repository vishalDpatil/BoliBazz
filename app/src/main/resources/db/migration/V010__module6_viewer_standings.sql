-- Module 6: viewer portal, standings completion, recorded tie-break draws, official snapshots, and SSE events
-- (docs/architecture/13-module-6-viewer-portal-and-standings-lld.md v0.1 §B.2).

ALTER TABLE match ADD COLUMN official_snapshot jsonb NULL;

ALTER TABLE tournament ADD COLUMN event_seq bigint NOT NULL DEFAULT 0;

CREATE TABLE standings_draw (
    id                  uuid        PRIMARY KEY,
    tournament_id       uuid        NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    tied_group_key      text        NOT NULL,
    ordered_team_ids    jsonb       NOT NULL,
    results_fingerprint text        NOT NULL,
    reason              text        NOT NULL,
    recorded_by         uuid        NOT NULL,
    recorded_at         timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT standings_draw_id_tournament_uq UNIQUE (id, tournament_id),
    CONSTRAINT standings_draw_group_uq UNIQUE (tournament_id, tied_group_key)
);

CREATE TABLE tournament_event (
    id            uuid        PRIMARY KEY,
    tournament_id uuid        NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    seq           bigint      NOT NULL,
    scope         text        NOT NULL CHECK (scope IN ('AUCTION', 'FIXTURES', 'MATCH', 'STANDINGS', 'SQUADS')),
    match_id      uuid        NULL,
    event_type    text        NOT NULL,
    payload       jsonb       NOT NULL DEFAULT '{}'::jsonb,
    created_at    timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT tournament_event_seq_uq UNIQUE (tournament_id, seq)
);
CREATE INDEX tournament_event_tid_seq_ix ON tournament_event (tournament_id, seq);
