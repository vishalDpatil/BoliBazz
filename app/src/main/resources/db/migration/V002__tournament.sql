-- Module 1: tournaments, their rules and team rows (BR-ACC-01/02, BR-SET-01..08, C-60, C-63).

CREATE TABLE tournament (
    id                               uuid        PRIMARY KEY,
    owner_id                         uuid        NOT NULL REFERENCES app_user (id),
    name                             text        NOT NULL CHECK (char_length(name) BETWEEN 3 AND 60),
    status                           text        NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    viewer_code                      char(8)     NOT NULL CHECK (viewer_code ~ '^[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{8}$'),
    viewer_code_version              int         NOT NULL DEFAULT 1,
    registration_token               varchar(22) NOT NULL CHECK (registration_token ~ '^[A-Za-z0-9_-]{22}$'),
    auction_started_at               timestamptz NULL,
    first_toss_at                    timestamptz NULL,
    first_payment_verified_at        timestamptz NULL,
    first_official_league_result_at  timestamptz NULL,
    first_official_result_at         timestamptz NULL,
    copied_from_id                   uuid        NULL,
    created_at                       timestamptz NOT NULL DEFAULT now(),
    updated_at                       timestamptz NOT NULL DEFAULT now(),
    version                          int         NOT NULL DEFAULT 0,
    CONSTRAINT tournament_id_owner_uq UNIQUE (id, owner_id)
);
CREATE UNIQUE INDEX tournament_viewer_code_uq        ON tournament (viewer_code);
CREATE UNIQUE INDEX tournament_registration_token_uq ON tournament (registration_token);
CREATE UNIQUE INDEX tournament_owner_name_uq         ON tournament (owner_id, lower(name));
CREATE INDEX tournament_owner_ix                     ON tournament (owner_id, status);

CREATE TABLE tournament_rules (
    tournament_id              uuid    PRIMARY KEY REFERENCES tournament (id) ON DELETE CASCADE,
    format                     text    NOT NULL CHECK (format IN ('LEAGUE', 'KNOCKOUT', 'LEAGUE_PLAYOFFS')),
    team_count                 int     NOT NULL CHECK (team_count BETWEEN 2 AND 32),
    squad_size                 int     NOT NULL CHECK (squad_size BETWEEN 2 AND 25),
    playing_side               int     NOT NULL CHECK (playing_side BETWEEN 2 AND 25 AND playing_side <= squad_size),
    bat_min                    int     NOT NULL CHECK (bat_min >= 0),
    bat_max                    int     NOT NULL CHECK (bat_max >= bat_min),
    bowl_min                   int     NOT NULL CHECK (bowl_min >= 0),
    bowl_max                   int     NOT NULL CHECK (bowl_max >= bowl_min),
    ar_min                     int     NOT NULL CHECK (ar_min >= 0),
    ar_max                     int     NOT NULL CHECK (ar_max >= ar_min),
    purse                      int     NOT NULL CHECK (purse > 0),
    base_price                 int     NOT NULL CHECK (base_price > 0),
    min_increment              int     NOT NULL CHECK (min_increment > 0),
    topup_fee_inr              int     NOT NULL CHECK (topup_fee_inr >= 0),
    topup_points               int     NOT NULL CHECK (topup_points >= 0),
    topup_max                  int     NOT NULL CHECK (topup_max >= 0),
    overs_per_side             int     NOT NULL CHECK (overs_per_side BETWEEN 1 AND 50),
    bowling_pattern_type       text    NOT NULL CHECK (bowling_pattern_type IN ('FRESH_EVERY_OVER', 'CUSTOM')),
    bowling_pattern            int[]   NULL,
    last_batter_plays_alone    boolean NOT NULL,
    solo_run_counting          text    NOT NULL CHECK (solo_run_counting IN ('ALL', 'PAIRS_ONLY')),
    free_hit                   boolean NOT NULL,
    tie_policy                 text    NOT NULL CHECK (tie_policy IN ('LEAGUE_POINT_KNOCKOUT_SUPER_OVER', 'SUPER_OVER_ALWAYS')),
    points_win                 int     NOT NULL CHECK (points_win BETWEEN 0 AND 10),
    points_tie                 int     NOT NULL CHECK (points_tie BETWEEN 0 AND 10),
    points_no_result           int     NOT NULL CHECK (points_no_result BETWEEN 0 AND 10),
    points_loss                int     NOT NULL CHECK (points_loss BETWEEN 0 AND 10 AND points_loss < points_win),
    tie_breakers               text[]  NOT NULL,
    round_robin                text    NOT NULL CHECK (round_robin IN ('SINGLE', 'DOUBLE')),
    playoff_format             text    NOT NULL CHECK (playoff_format IN ('TOP4', 'IPL', 'TOP2')),
    registration_fee_inr       int     NOT NULL CHECK (registration_fee_inr >= 0),
    refund_before_auction      text    NOT NULL CHECK (refund_before_auction IN ('FULL', 'NONE')),
    refund_after_auction_start text    NOT NULL CHECK (refund_after_auction_start IN ('FULL', 'NONE')),
    refund_released_unapproved text    NOT NULL CHECK (refund_released_unapproved IN ('FULL', 'NONE')),
    photo_required             boolean NOT NULL,
    mvp_points_run             int     NOT NULL CHECK (mvp_points_run >= 0),
    mvp_points_wicket          int     NOT NULL CHECK (mvp_points_wicket >= 0),
    mvp_points_dot             int     NOT NULL CHECK (mvp_points_dot >= 0),
    outlook_threshold_pct      int     NOT NULL CHECK (outlook_threshold_pct BETWEEN 1 AND 100),
    version                    int     NOT NULL DEFAULT 0
);

CREATE TABLE team (
    id            uuid PRIMARY KEY,
    tournament_id uuid NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    position      int  NOT NULL CHECK (position BETWEEN 1 AND 32),
    name          text NOT NULL CHECK (char_length(name) BETWEEN 1 AND 30),
    short_code    text NOT NULL CHECK (short_code ~ '^[A-Z]{2,4}$'),
    version       int  NOT NULL DEFAULT 0,
    CONSTRAINT team_id_tournament_uq UNIQUE (id, tournament_id)
);
CREATE UNIQUE INDEX team_position_uq   ON team (tournament_id, position);
CREATE UNIQUE INDEX team_name_uq       ON team (tournament_id, lower(name));
CREATE UNIQUE INDEX team_short_code_uq ON team (tournament_id, short_code);
