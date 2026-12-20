# Backend resources (config + Flyway migrations)

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/main/resources/application.properties` | 43 |
| `app/src/main/resources/db/migration/V001__identity.sql` | 44 |
| `app/src/main/resources/db/migration/V002__tournament.sql` | 82 |
| `app/src/main/resources/db/migration/V003__audit_idempotency.sql` | 36 |
| `app/src/main/resources/db/migration/V004__module1_rest.sql` | 70 |
| `app/src/main/resources/db/migration/V005__per_device_lockout.sql` | 4 |
| `app/src/main/resources/db/migration/V006__applicants_and_refunds.sql` | 60 |
| `app/src/main/resources/db/migration/V007__auction.sql` | 179 |
| `app/src/main/resources/db/migration/V008__fixtures_and_lineups.sql` | 53 |
| `app/src/main/resources/db/migration/V009__scoring_and_corrections.sql` | 100 |
| `app/src/main/resources/db/migration/V010__module6_viewer_standings.sql` | 32 |
| `app/src/main/resources/db/migration/V011__applicant_jersey_size.sql` | 1 |
| `app/src/main/resources/db/migration/V012__scoring_gaps.sql` | 13 |

<!-- FILE: app/src/main/resources/application.properties -->
### `app/src/main/resources/application.properties`
```properties
spring.application.name=bolibazz
spring.datasource.url=${BOLIBAZZ_DB_URL:jdbc:postgresql://localhost:5432/bolibazz}
spring.datasource.username=${BOLIBAZZ_DB_USER:bolibazz}
spring.datasource.password=${BOLIBAZZ_DB_PASSWORD:}
spring.flyway.locations=classpath:db/migration

# Server-side sessions in PostgreSQL (LLD 2). Tables are created by Flyway V001.
spring.session.jdbc.initialize-schema=never
spring.session.timeout=12h
server.servlet.session.timeout=12h
server.servlet.session.cookie.name=SESSION
server.servlet.session.cookie.http-only=true
server.servlet.session.cookie.same-site=lax
server.servlet.session.cookie.secure=${BOLIBAZZ_SECURE_COOKIES:true}

server.error.include-stacktrace=never
spring.jackson.default-property-inclusion=always

bolibazz.public-base-url=${BOLIBAZZ_PUBLIC_BASE_URL:http://localhost:8080}
bolibazz.viewer.max-failures-per-minute=20
bolibazz.auth.max-sign-ins-per-minute=20

# Swagger UI for testing the API without the screens (C-54). Set BOLIBAZZ_SWAGGER_ENABLED=false in production.
springdoc.api-docs.enabled=${BOLIBAZZ_SWAGGER_ENABLED:true}
springdoc.swagger-ui.enabled=${BOLIBAZZ_SWAGGER_ENABLED:true}
springdoc.api-docs.path=/v3/api-docs
springdoc.swagger-ui.path=/swagger-ui
# Stable order, so web/openapi.json (the contract the screens are generated from) only changes when the API does.
springdoc.writer-with-order-by-keys=true

# Accounts live in app_user; turn off Spring Boot's generated in-memory "user" account.
spring.autoconfigure.exclude=org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration

# Where permanent-delete exports and backups are written (C-64).
bolibazz.export-dir=${BOLIBAZZ_EXPORT_DIR:exports}
bolibazz.backup-dir=${BOLIBAZZ_BACKUP_DIR:backups}
spring.servlet.multipart.max-file-size=6MB
spring.servlet.multipart.max-request-size=6MB
# Allow Tomcat to drain slightly oversized uploads so clients receive 422 LOGO_TOO_BIG instead of a reset socket.
server.tomcat.max-swallow-size=10MB

# Screens: browsers re-check index.html, manifest and icons on each load (cheap 304s), so a new release shows at once.
spring.web.resources.cache.cachecontrol.no-cache=true
```

<!-- FILE: app/src/main/resources/db/migration/V001__identity.sql -->
### `app/src/main/resources/db/migration/V001__identity.sql`
```sql
-- Module 1: accounts (C-51) and server-side sessions (Spring Session JDBC).

CREATE TABLE app_user (
    id                   uuid        PRIMARY KEY,
    username             text        NOT NULL CHECK (username ~ '^[a-z0-9._-]{3,30}$'),
    display_name         text        NOT NULL CHECK (char_length(display_name) BETWEEN 1 AND 60),
    phone                text        NULL,
    password_hash        text        NOT NULL,
    is_platform_admin    boolean     NOT NULL DEFAULT false,
    must_change_password boolean     NOT NULL DEFAULT true,
    status               text        NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DISABLED')),
    failed_attempts      int         NOT NULL DEFAULT 0,
    locked_until         timestamptz NULL,
    credential_version   int         NOT NULL DEFAULT 1,
    last_sign_in_at      timestamptz NULL,
    created_at           timestamptz NOT NULL DEFAULT now(),
    updated_at           timestamptz NOT NULL DEFAULT now(),
    version              int         NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX app_user_username_uq ON app_user (lower(username));

-- Spring Session JDBC (PostgreSQL schema from spring-session-jdbc).
CREATE TABLE spring_session (
    primary_id            char(36)     NOT NULL,
    session_id            char(36)     NOT NULL,
    creation_time         bigint       NOT NULL,
    last_access_time      bigint       NOT NULL,
    max_inactive_interval int          NOT NULL,
    expiry_time           bigint       NOT NULL,
    principal_name        varchar(100),
    CONSTRAINT spring_session_pk PRIMARY KEY (primary_id)
);
CREATE UNIQUE INDEX spring_session_ix1 ON spring_session (session_id);
CREATE INDEX spring_session_ix2 ON spring_session (expiry_time);
CREATE INDEX spring_session_ix3 ON spring_session (principal_name);

CREATE TABLE spring_session_attributes (
    session_primary_id char(36)     NOT NULL,
    attribute_name     varchar(200) NOT NULL,
    attribute_bytes    bytea        NOT NULL,
    CONSTRAINT spring_session_attributes_pk PRIMARY KEY (session_primary_id, attribute_name),
    CONSTRAINT spring_session_attributes_fk FOREIGN KEY (session_primary_id)
        REFERENCES spring_session (primary_id) ON DELETE CASCADE
);
```

<!-- FILE: app/src/main/resources/db/migration/V002__tournament.sql -->
### `app/src/main/resources/db/migration/V002__tournament.sql`
```sql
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
```

<!-- FILE: app/src/main/resources/db/migration/V003__audit_idempotency.sql -->
### `app/src/main/resources/db/migration/V003__audit_idempotency.sql`
```sql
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
```

<!-- FILE: app/src/main/resources/db/migration/V004__module1_rest.sql -->
### `app/src/main/resources/db/migration/V004__module1_rest.sql`
```sql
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
```

<!-- FILE: app/src/main/resources/db/migration/V005__per_device_lockout.sql -->
### `app/src/main/resources/db/migration/V005__per_device_lockout.sql`
```sql
-- C-65: wrong passwords lock sign-in for that username from that device only, so the counters
-- moved from the account rows into the server's memory.
ALTER TABLE app_user DROP COLUMN failed_attempts, DROP COLUMN locked_until;
ALTER TABLE scorer_login DROP COLUMN failed_attempts, DROP COLUMN locked_until;
```

<!-- FILE: app/src/main/resources/db/migration/V006__applicants_and_refunds.sql -->
### `app/src/main/resources/db/migration/V006__applicants_and_refunds.sql`
```sql
-- Module 2: registration, payment verification, approval and refunds
-- (LLD docs/architecture/07-module-2-registration-and-payments-lld.md §3, C-26 to C-30, C-43, C-47, C-62, C-67).

-- price_group needed no composite unique key until a second table (applicant) had to reference it by
-- (id, tournament_id), the same isolation pattern as team.logo_image_id -> image (V004).
ALTER TABLE price_group ADD CONSTRAINT price_group_id_tournament_uq UNIQUE (id, tournament_id);

CREATE TABLE applicant (
    id                   uuid        PRIMARY KEY,
    tournament_id        uuid        NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    name                 text        NOT NULL CHECK (char_length(name) BETWEEN 2 AND 60),
    phone                text        NOT NULL CHECK (phone ~ '^[0-9]{6,15}$'),
    declared_batting     boolean     NOT NULL,
    declared_bowling     boolean     NOT NULL,
    submitted_by         text        NOT NULL CHECK (submitted_by IN ('SELF', 'HELPER')),
    photo_image_id       uuid        NULL,
    status               text        NOT NULL DEFAULT 'SUBMITTED'
                                      CHECK (status IN ('SUBMITTED', 'PAYMENT_VERIFIED', 'APPROVED', 'REJECTED',
                                                         'RELEASED', 'WITHDRAWN')),
    payment_verified_at  timestamptz NULL,
    payment_verified_by  uuid        NULL REFERENCES app_user (id),
    approved_role        text        NULL CHECK (approved_role IN ('BATSMAN', 'BOWLER', 'ALL_ROUNDER')),
    approved_at          timestamptz NULL,
    approved_by          uuid        NULL REFERENCES app_user (id),
    price_group_id       uuid        NULL,
    closed_at            timestamptz NULL,
    closed_by            uuid        NULL REFERENCES app_user (id),
    closed_reason        text        NULL,
    created_at           timestamptz NOT NULL DEFAULT now(),
    updated_at           timestamptz NOT NULL DEFAULT now(),
    version              int         NOT NULL DEFAULT 0,
    -- At least one declared skill (V2-01); an approved player always has a role and a payment-verified time.
    CHECK (declared_batting OR declared_bowling),
    CHECK (approved_role IS NULL OR payment_verified_at IS NOT NULL),
    CONSTRAINT applicant_id_tournament_uq UNIQUE (id, tournament_id)
);
CREATE INDEX applicant_tournament_status_ix ON applicant (tournament_id, status);

-- A player's photo belongs to the same tournament (BR-ACC-02 pattern, same as team.logo_image_id -> image).
ALTER TABLE applicant ADD CONSTRAINT applicant_photo_same_tournament_fk
    FOREIGN KEY (photo_image_id, tournament_id) REFERENCES image (id, tournament_id);
ALTER TABLE applicant ADD CONSTRAINT applicant_price_group_same_tournament_fk
    FOREIGN KEY (price_group_id, tournament_id) REFERENCES price_group (id, tournament_id);

-- One refund per applicant (BR-FEE-03): the applicant can only be closed once (P-35), so this is also
-- the de-duplication guard against a second refund for the same close event.
CREATE TABLE refund (
    id               uuid        PRIMARY KEY,
    tournament_id    uuid        NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    applicant_id     uuid        NOT NULL UNIQUE,
    reason_code      text        NOT NULL CHECK (reason_code IN ('WITHDRAWAL_BEFORE_AUCTION', 'RELEASED_UNAPPROVED',
                                                                  'ORGANIZER_OVERRIDE')),
    proposed_amount  int         NOT NULL CHECK (proposed_amount >= 0),
    recorded_amount  int         NOT NULL CHECK (recorded_amount >= 0),
    reason_text      text        NULL,
    recorded_by      uuid        NOT NULL REFERENCES app_user (id),
    recorded_at      timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT refund_applicant_same_tournament_fk FOREIGN KEY (applicant_id, tournament_id)
        REFERENCES applicant (id, tournament_id)
);
```

<!-- FILE: app/src/main/resources/db/migration/V007__auction.sql -->
### `app/src/main/resources/db/migration/V007__auction.sql`
```sql
-- Module 3: auction and squads (LLD docs/architecture/09-module-3-auction-and-squads-lld.md §B.2).
-- Per C-68 (superseding the original BR-TOP-02 wording): a top-up credits and charges one named team only.

CREATE TABLE auction (
    tournament_id uuid        PRIMARY KEY REFERENCES tournament (id) ON DELETE CASCADE,
    status        text        NOT NULL DEFAULT 'RUNNING' CHECK (status IN ('RUNNING', 'FINISHED')),
    round         int         NOT NULL DEFAULT 1 CHECK (round IN (1, 2)),
    set_order     text[]      NOT NULL DEFAULT '{}',
    current_role_name text    NULL,
    current_lot_id uuid       NULL,
    topups_used   int         NOT NULL DEFAULT 0,
    started_at    timestamptz NOT NULL DEFAULT now(),
    finished_at   timestamptz NULL,
    version       int         NOT NULL DEFAULT 0
);

CREATE TABLE auction_lot (
    id               uuid        PRIMARY KEY,
    tournament_id    uuid        NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    applicant_id     uuid        NOT NULL,
    round            int         NOT NULL CHECK (round IN (1, 2)),
    role             text        NOT NULL CHECK (role IN ('BATSMAN', 'BOWLER', 'ALL_ROUNDER')),
    opening_price    int         NOT NULL CHECK (opening_price > 0),
    price_group_name text        NULL,
    draw_seq         int         NOT NULL,
    status           text        NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'SOLD', 'UNSOLD', 'PENDING')),
    closed_at        timestamptz NULL,
    CONSTRAINT auction_lot_id_tournament_uq UNIQUE (id, tournament_id),
    CONSTRAINT auction_lot_applicant_fk FOREIGN KEY (applicant_id, tournament_id) REFERENCES applicant (id, tournament_id),
    -- One opportunity per player per round (BR-RND-03).
    CONSTRAINT auction_lot_applicant_round_uq UNIQUE (tournament_id, applicant_id, round)
);
-- At most one open lot per tournament (BR-AUC-07).
CREATE UNIQUE INDEX auction_lot_one_open_uq ON auction_lot (tournament_id) WHERE status = 'OPEN';
CREATE INDEX auction_lot_tournament_round_ix ON auction_lot (tournament_id, round, draw_seq);

ALTER TABLE auction ADD CONSTRAINT auction_current_lot_fk
    FOREIGN KEY (current_lot_id, tournament_id) REFERENCES auction_lot (id, tournament_id);

CREATE TABLE auction_bid (
    id          uuid        PRIMARY KEY,
    tournament_id uuid      NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    lot_id      uuid        NOT NULL,
    team_id     uuid        NOT NULL,
    amount      int         NOT NULL CHECK (amount > 0),
    seq         int         NOT NULL,
    status      text        NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'UNDONE')),
    created_by  uuid        NOT NULL,
    created_at  timestamptz NOT NULL DEFAULT now(),
    undone_at   timestamptz NULL,
    undone_by   uuid        NULL,
    CONSTRAINT auction_bid_lot_fk FOREIGN KEY (lot_id, tournament_id) REFERENCES auction_lot (id, tournament_id),
    CONSTRAINT auction_bid_team_fk FOREIGN KEY (team_id, tournament_id) REFERENCES team (id, tournament_id),
    CONSTRAINT auction_bid_lot_seq_uq UNIQUE (lot_id, seq)
);
CREATE INDEX auction_bid_lot_ix ON auction_bid (lot_id, seq);

CREATE TABLE squad_member (
    id                 uuid        PRIMARY KEY,
    tournament_id      uuid        NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    team_id            uuid        NOT NULL,
    applicant_id       uuid        NOT NULL,
    role               text        NOT NULL CHECK (role IN ('BATSMAN', 'BOWLER', 'ALL_ROUNDER')),
    price              int         NOT NULL CHECK (price > 0),
    acquired_via       text        NOT NULL CHECK (acquired_via IN ('BID', 'AUTOMATIC', 'REPLACEMENT')),
    round              int         NULL CHECK (round IN (1, 2)),
    lot_id             uuid        NULL,
    status             text        NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'WITHDRAWN')),
    acquired_at        timestamptz NOT NULL DEFAULT now(),
    withdrawn_at       timestamptz NULL,
    withdrawn_reason   text        NULL,
    replaces_member_id uuid        NULL UNIQUE,
    CONSTRAINT squad_member_id_tournament_uq UNIQUE (id, tournament_id),
    CONSTRAINT squad_member_team_fk FOREIGN KEY (team_id, tournament_id) REFERENCES team (id, tournament_id),
    CONSTRAINT squad_member_applicant_fk FOREIGN KEY (applicant_id, tournament_id) REFERENCES applicant (id, tournament_id),
    CONSTRAINT squad_member_lot_fk FOREIGN KEY (lot_id, tournament_id) REFERENCES auction_lot (id, tournament_id),
    CONSTRAINT squad_member_replaces_fk FOREIGN KEY (replaces_member_id, tournament_id) REFERENCES squad_member (id, tournament_id),
    -- A player can be sold only once (BR-AUC-07, AC-AUC-08), enforced at the database level.
    CONSTRAINT squad_member_applicant_uq UNIQUE (applicant_id)
);
CREATE INDEX squad_member_team_ix ON squad_member (tournament_id, team_id);

CREATE TABLE purse_entry (
    id              uuid        PRIMARY KEY,
    tournament_id   uuid        NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    team_id         uuid        NOT NULL,
    kind            text        NOT NULL CHECK (kind IN ('START', 'SALE', 'AUTOMATIC_SALE', 'TOPUP',
                                                           'REPLACEMENT_REFUND', 'REPLACEMENT_CHARGE')),
    points          int         NOT NULL,
    squad_member_id uuid        NULL,
    topup_id        uuid        NULL,
    at              timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT purse_entry_team_fk FOREIGN KEY (team_id, tournament_id) REFERENCES team (id, tournament_id),
    CONSTRAINT purse_entry_squad_member_fk FOREIGN KEY (squad_member_id, tournament_id) REFERENCES squad_member (id, tournament_id),
    -- One SALE/AUTOMATIC_SALE/REPLACEMENT_* entry per squad member per kind (BR-TOP-02 style double-charge guard).
    CONSTRAINT purse_entry_squad_member_kind_uq UNIQUE (squad_member_id, kind),
    CONSTRAINT purse_entry_topup_team_uq UNIQUE (topup_id, team_id)
);
CREATE INDEX purse_entry_team_ix ON purse_entry (tournament_id, team_id, at);

-- Per-team top-up activation (C-68): one named team is credited and charged, not every team.
CREATE TABLE topup_activation (
    id            uuid        PRIMARY KEY,
    tournament_id uuid        NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    team_id       uuid        NOT NULL,
    seq           int         NOT NULL CHECK (seq >= 1),
    round         int         NOT NULL CHECK (round IN (1, 2)),
    points        int         NOT NULL CHECK (points >= 0),
    fee_inr       int         NOT NULL CHECK (fee_inr >= 0),
    activated_by  uuid        NOT NULL,
    activated_at  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT topup_activation_team_fk FOREIGN KEY (team_id, tournament_id) REFERENCES team (id, tournament_id),
    -- Counted across the whole tournament regardless of team; the cap is enforced by seq <= topup_max as well.
    CONSTRAINT topup_activation_seq_uq UNIQUE (tournament_id, seq),
    CONSTRAINT topup_activation_id_tournament_uq UNIQUE (id, tournament_id)
);

ALTER TABLE purse_entry ADD CONSTRAINT purse_entry_topup_fk
    FOREIGN KEY (topup_id, tournament_id) REFERENCES topup_activation (id, tournament_id);

-- Append-only history (BR-AUC-09). seq is also the future SSE replay cursor (P-41).
CREATE TABLE auction_event (
    id              uuid        PRIMARY KEY,
    tournament_id   uuid        NOT NULL REFERENCES tournament (id) ON DELETE CASCADE,
    seq             bigint      NOT NULL,
    type            text        NOT NULL CHECK (type IN ('AUCTION_STARTED', 'SET_DRAWN', 'PLAYER_DRAWN', 'BID',
                                                           'BID_BLOCKED', 'BID_UNDONE', 'SOLD', 'UNSOLD', 'PENDING',
                                                           'AUTOMATIC_SALE', 'RANDOM_DRAW', 'TOPUP', 'ROUND_2_STARTED',
                                                           'AUCTION_FINISHED', 'PLAYER_WITHDRAWN', 'REPLACEMENT')),
    round           int         NULL,
    lot_id          uuid        NULL,
    applicant_id    uuid        NULL,
    team_id         uuid        NULL,
    amount          int         NULL,
    reason_code     text        NULL,
    message         text        NULL,
    public          boolean     NOT NULL DEFAULT true,
    actor_type      text        NOT NULL CHECK (actor_type IN ('ADMIN', 'ORGANIZER', 'SCORER', 'SYSTEM')),
    actor_id        uuid        NULL,
    idempotency_key uuid        NULL,
    at              timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT auction_event_seq_uq UNIQUE (tournament_id, seq),
    CONSTRAINT auction_event_idempotency_uq UNIQUE (tournament_id, idempotency_key)
);
CREATE INDEX auction_event_tournament_seq_ix ON auction_event (tournament_id, seq);

-- Append-only: UPDATE is always blocked. DELETE is blocked only outside a tournament-delete cascade.
--
-- Verified against LifecycleService (deleteByOrganizer/deleteByAdmin both just issue a plain
-- `DELETE FROM tournament`, relying on the ON DELETE CASCADE FKs above; there is no explicit delete of
-- auction_event rows anywhere in the app). audit_log has no FK to tournament at all, so it never faced
-- this problem; auction_event does need the FK (it must disappear with its tournament), so it needs this
-- escape hatch.
--
-- A direct `DELETE FROM auction_event` issued by application code is not running inside any trigger, so
-- when this BEFORE DELETE trigger itself fires, pg_trigger_depth() = 1 (this trigger's own invocation):
-- 1 < 2, blocked, as intended.
-- A cascade from `DELETE FROM tournament` fires the FK's internal action trigger first (depth 1), which
-- issues the internal `DELETE FROM auction_event ...`; when that in turn fires this BEFORE DELETE trigger,
-- we are nested two triggers deep, so pg_trigger_depth() = 2: 2 < 2 is false, so the delete is allowed.
CREATE FUNCTION auction_event_block_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'UPDATE' THEN
        RAISE EXCEPTION 'auction_event is append-only';
    END IF;
    IF pg_trigger_depth() < 2 THEN
        RAISE EXCEPTION 'auction_event is append-only';
    END IF;
    RETURN OLD;
END;
$$;
CREATE TRIGGER auction_event_append_only BEFORE UPDATE OR DELETE ON auction_event
    FOR EACH ROW EXECUTE FUNCTION auction_event_block_change();

-- A post-auction withdrawal's refund reason (BR-WDR-03); default amount from refund_after_auction_start (C-30, ₹0).
ALTER TABLE refund DROP CONSTRAINT refund_reason_code_check;
ALTER TABLE refund ADD CONSTRAINT refund_reason_code_check
    CHECK (reason_code IN ('WITHDRAWAL_BEFORE_AUCTION', 'RELEASED_UNAPPROVED', 'ORGANIZER_OVERRIDE',
                            'WITHDRAWAL_AFTER_AUCTION'));
```

<!-- FILE: app/src/main/resources/db/migration/V008__fixtures_and_lineups.sql -->
### `app/src/main/resources/db/migration/V008__fixtures_and_lineups.sql`
```sql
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
```

<!-- FILE: app/src/main/resources/db/migration/V009__scoring_and_corrections.sql -->
### `app/src/main/resources/db/migration/V009__scoring_and_corrections.sql`
```sql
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
```

<!-- FILE: app/src/main/resources/db/migration/V010__module6_viewer_standings.sql -->
### `app/src/main/resources/db/migration/V010__module6_viewer_standings.sql`
```sql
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
```

<!-- FILE: app/src/main/resources/db/migration/V011__applicant_jersey_size.sql -->
### `app/src/main/resources/db/migration/V011__applicant_jersey_size.sql`
```sql
ALTER TABLE applicant ADD COLUMN jersey_size VARCHAR(8) NULL DEFAULT 'M';
```

<!-- FILE: app/src/main/resources/db/migration/V012__scoring_gaps.sql -->
### `app/src/main/resources/db/migration/V012__scoring_gaps.sql`
```sql
-- Scoring gaps: per-match reduced overs (BR-MAT-06), one-device scoring claim (BR-ACC-03a),
-- organizer-entered delivery label (BR-ACC-03b), and a "RUNS" control for completed runs on a non-zone legal ball (BR-SCO-02a).
ALTER TABLE match
    ADD COLUMN overs_override int NULL CHECK (overs_override BETWEEN 1 AND 50),
    ADD COLUMN scoring_session_id text NULL,
    ADD COLUMN scoring_credential_version int NULL;

ALTER TABLE delivery
    ADD COLUMN entered_by text NOT NULL DEFAULT 'SCORER' CHECK (entered_by IN ('SCORER', 'ORGANIZER'));

ALTER TABLE delivery DROP CONSTRAINT delivery_outcome_check;
ALTER TABLE delivery ADD CONSTRAINT delivery_outcome_check
    CHECK (outcome IN ('ONE', 'TWO', 'DOT', 'BOX_OUT', 'NO_BALL', 'WIDE', 'WICKET', 'RUNS'));
```
