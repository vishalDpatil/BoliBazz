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
