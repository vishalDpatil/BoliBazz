-- Add RETIRED_HURT outcome: non-wicket, non-legal delivery replacing a batter who can return later.
ALTER TABLE delivery DROP CONSTRAINT delivery_outcome_check;
ALTER TABLE delivery ADD CONSTRAINT delivery_outcome_check
    CHECK (outcome IN ('ONE', 'TWO', 'DOT', 'BOX_OUT', 'NO_BALL', 'WIDE', 'WICKET', 'RUNS', 'RETIRED_HURT'));
