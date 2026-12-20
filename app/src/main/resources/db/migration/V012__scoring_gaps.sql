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
