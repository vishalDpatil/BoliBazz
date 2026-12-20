-- Module 4: fixtures and lineups (LLD docs/architecture/11-module-4-fixtures-and-lineups-lld.md §B.2).
-- Same isolation pattern as V002-V007: tournament_id on every row, composite UNIQUE/FK to (id, tournament_id).

CREATE TABLE match (
    id                    uuid        PRIMARY KEY,
    tournament_id         uuid        NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    stage                 text        NOT NULL CHECK (stage IN ('LEAGUE', 'KNOCKOUT', 'PLAYOFF')),
    round_robin_round     int         NULL,
    knockout_round        int         NULL,
    slot_label            text        NULL,
    home_team_id          uuid        NULL,
    away_team_id          uuid        NULL,
    home_placeholder      text        NULL,
    away_placeholder      text        NULL,
    bye                   boolean     NOT NULL DEFAULT false,
    scheduled_date        date        NULL,
    scheduled_time        time        NULL,
    court                 text        NULL,
    status                text        NOT NULL DEFAULT 'SCHEDULED'
                                      CHECK (status IN ('SCHEDULED', 'LINEUPS_SET', 'WALKOVER', 'ABANDONED_BOTH_ABSENT')),
    winner_team_id        uuid        NULL,
    walkover_reason       text        NULL,
    repeat_bowler_team_id uuid        NULL,
    lineup_locked_at      timestamptz NULL,
    created_at            timestamptz NOT NULL DEFAULT now(),
    updated_at            timestamptz NOT NULL DEFAULT now(),
    version               int         NOT NULL DEFAULT 0,
    CONSTRAINT match_id_tournament_uq UNIQUE (id, tournament_id),
    CONSTRAINT match_home_team_fk FOREIGN KEY (home_team_id, tournament_id) REFERENCES team (id, tournament_id),
    CONSTRAINT match_away_team_fk FOREIGN KEY (away_team_id, tournament_id) REFERENCES team (id, tournament_id),
    CONSTRAINT match_winner_team_fk FOREIGN KEY (winner_team_id, tournament_id) REFERENCES team (id, tournament_id),
    CONSTRAINT match_repeat_bowler_team_fk FOREIGN KEY (repeat_bowler_team_id, tournament_id) REFERENCES team (id, tournament_id)
);
-- A regeneration bug producing a duplicate league pairing is a cheap backstop (AC-FIX-01's generator correctness
-- is primarily checked by tests); doesn't apply to knockout/playoff rows, which may share labels across stages.
CREATE UNIQUE INDEX match_league_pairing_uq ON match (tournament_id, round_robin_round, home_team_id, away_team_id)
    WHERE stage = 'LEAGUE';
CREATE INDEX match_tournament_ix ON match (tournament_id);

CREATE TABLE match_lineup (
    id              uuid        PRIMARY KEY,
    tournament_id   uuid        NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    match_id        uuid        NOT NULL,
    team_id         uuid        NOT NULL,
    squad_member_id uuid        NOT NULL,
    submitted_at    timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT match_lineup_match_fk FOREIGN KEY (match_id, tournament_id) REFERENCES match (id, tournament_id),
    CONSTRAINT match_lineup_team_fk FOREIGN KEY (team_id, tournament_id) REFERENCES team (id, tournament_id),
    CONSTRAINT match_lineup_squad_member_fk FOREIGN KEY (squad_member_id, tournament_id) REFERENCES squad_member (id, tournament_id),
    -- No player twice in one team's lineup (trivially true since squad_member_id already implies one team).
    CONSTRAINT match_lineup_match_member_uq UNIQUE (match_id, squad_member_id)
);
CREATE INDEX match_lineup_match_ix ON match_lineup (tournament_id, match_id);
