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
