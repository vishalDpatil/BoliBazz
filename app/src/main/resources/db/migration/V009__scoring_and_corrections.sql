-- Module 5: scoring and corrections (docs/architecture/12-module-5-scoring-and-corrections-lld.md v0.2 §B.2,
-- .swarm-contract.md §1/§6). Same isolation pattern as V002-V008: tournament_id on every row, composite
-- UNIQUE (id, tournament_id), composite FKs to (id, tournament_id).

CREATE TABLE delivery (
    id                             uuid        PRIMARY KEY,
    tournament_id                  uuid        NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    match_id                       uuid        NOT NULL,
    innings                        text        NOT NULL,
    over_number                    int         NOT NULL,
    ball_in_over                   int         NOT NULL,
    sequence                       int         NOT NULL,
    bowler_squad_member_id         uuid        NULL,
    striker_squad_member_id        uuid        NULL,
    non_striker_squad_member_id    uuid        NULL,
    outcome                        text        NOT NULL CHECK (outcome IN ('ONE', 'TWO', 'DOT', 'BOX_OUT', 'NO_BALL', 'WIDE', 'WICKET')),
    runs_batter                    int         NOT NULL DEFAULT 0,
    runs_extra                     int         NOT NULL DEFAULT 0,
    is_legal                       boolean     NOT NULL,
    free_hit                       boolean     NOT NULL DEFAULT false,
    dismissed_squad_member_id      uuid        NULL,
    dismissal_type                 text        NULL CHECK (dismissal_type IN ('BOX_OUT', 'RUN_OUT', 'STUMPED_WIDE')),
    repeat_bowler_confirmed        boolean     NOT NULL DEFAULT false,
    voided                         boolean     NOT NULL DEFAULT false,
    created_at                     timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT delivery_id_tournament_uq UNIQUE (id, tournament_id),
    CONSTRAINT delivery_match_innings_seq_uq UNIQUE (match_id, innings, sequence),
    CONSTRAINT delivery_match_fk FOREIGN KEY (match_id, tournament_id) REFERENCES match (id, tournament_id),
    CONSTRAINT delivery_bowler_fk FOREIGN KEY (bowler_squad_member_id, tournament_id) REFERENCES squad_member (id, tournament_id),
    CONSTRAINT delivery_striker_fk FOREIGN KEY (striker_squad_member_id, tournament_id) REFERENCES squad_member (id, tournament_id),
    CONSTRAINT delivery_non_striker_fk FOREIGN KEY (non_striker_squad_member_id, tournament_id) REFERENCES squad_member (id, tournament_id),
    CONSTRAINT delivery_dismissed_fk FOREIGN KEY (dismissed_squad_member_id, tournament_id) REFERENCES squad_member (id, tournament_id)
);
CREATE INDEX delivery_match_ix ON delivery (tournament_id, match_id);

CREATE TABLE correction_request (
    id                      uuid        PRIMARY KEY,
    tournament_id           uuid        NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    match_id                uuid        NOT NULL,
    delivery_id             uuid        NOT NULL,
    original_snapshot       jsonb       NOT NULL,
    proposed_change         jsonb       NOT NULL,
    reason                  text        NOT NULL,
    proposed_by             text        NOT NULL CHECK (proposed_by IN ('SCORER', 'ORGANIZER')),
    status                  text        NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    requires_void_approval  boolean     NOT NULL DEFAULT false,
    void_approved           boolean     NULL,
    decided_by              uuid        NULL,
    decided_at              timestamptz NULL,
    created_at              timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT correction_request_id_tournament_uq UNIQUE (id, tournament_id),
    CONSTRAINT correction_request_match_fk FOREIGN KEY (match_id, tournament_id) REFERENCES match (id, tournament_id),
    CONSTRAINT correction_request_delivery_fk FOREIGN KEY (delivery_id, tournament_id) REFERENCES delivery (id, tournament_id)
);
-- "One pending correction per match" is a live-play rule enforced in CorrectionService, not a hard DB
-- constraint (LLD §B.2); this index just makes that lookup cheap.
CREATE INDEX correction_request_pending_ix ON correction_request (tournament_id, match_id) WHERE status = 'PENDING';

CREATE TABLE super_over (
    id              uuid    PRIMARY KEY,
    tournament_id   uuid    NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    match_id        uuid    NOT NULL,
    round_number    int     NOT NULL,
    team_a_batters  jsonb   NOT NULL,
    team_b_batters  jsonb   NOT NULL,
    team_a_bowler   uuid    NOT NULL,
    team_b_bowler   uuid    NOT NULL,
    winner_team_id  uuid    NULL,
    CONSTRAINT super_over_id_tournament_uq UNIQUE (id, tournament_id),
    CONSTRAINT super_over_match_round_uq UNIQUE (match_id, round_number),
    CONSTRAINT super_over_match_fk FOREIGN KEY (match_id, tournament_id) REFERENCES match (id, tournament_id),
    CONSTRAINT super_over_team_a_bowler_fk FOREIGN KEY (team_a_bowler, tournament_id) REFERENCES squad_member (id, tournament_id),
    CONSTRAINT super_over_team_b_bowler_fk FOREIGN KEY (team_b_bowler, tournament_id) REFERENCES squad_member (id, tournament_id),
    CONSTRAINT super_over_winner_team_fk FOREIGN KEY (winner_team_id, tournament_id) REFERENCES team (id, tournament_id)
);

-- `match` additions (LLD §B.2 / contract §6 R3, R6): drop-and-re-add the status CHECK, same pattern module 4
-- flagged for this column.
ALTER TABLE match DROP CONSTRAINT match_status_check;
ALTER TABLE match ADD CONSTRAINT match_status_check CHECK (status IN (
    'SCHEDULED', 'LINEUPS_SET', 'WALKOVER', 'ABANDONED_BOTH_ABSENT',
    'LIVE', 'SUSPENDED', 'INNINGS2_SUSPENDED', 'AWAITING_CONFIRMATION', 'RETURNED', 'OFFICIAL',
    'UNDER_CORRECTION', 'SUPER_OVER'));

ALTER TABLE match ADD COLUMN toss_won_by_team_id uuid NULL;
ALTER TABLE match ADD CONSTRAINT match_toss_won_by_team_fk FOREIGN KEY (toss_won_by_team_id, tournament_id) REFERENCES team (id, tournament_id);
ALTER TABLE match ADD COLUMN toss_decision text NULL;
ALTER TABLE match ADD COLUMN current_innings text NULL;
ALTER TABLE match ADD COLUMN free_hit_pending boolean NOT NULL DEFAULT false;
ALTER TABLE match ADD COLUMN tie_resolution text NULL;
-- R3: the repeat-bowler confirmation happens before the over's first ball, so there's no delivery row yet to
-- attach it to; stored on the match and copied onto each delivery of that over for the record.
ALTER TABLE match ADD COLUMN repeat_bowler_confirmed_over int NULL;
-- R6 (owner-approved schema delta): lets StandingsService tell a plain win from an abandonment/walkover/shared
-- point/Super-Over result for BR-INT-03/05/06.
ALTER TABLE match ADD COLUMN result_type text NULL
    CHECK (result_type IN ('NORMAL', 'ABANDONED', 'SUPER_OVER', 'SHARED_POINT', 'WALKOVER'));

-- R2: scorer ids live in scorer_login, not app_user, so a scorer's Idempotency-Key header would violate this FK.
ALTER TABLE idempotency_key DROP CONSTRAINT idempotency_key_actor_id_fkey;
