-- Add FOUR outcome: 4-run boundary on a legal ball (distinct from RUNS=4 running between wickets).
ALTER TABLE delivery DROP CONSTRAINT delivery_outcome_check;
ALTER TABLE delivery ADD CONSTRAINT delivery_outcome_check
    CHECK (outcome IN ('ONE', 'TWO', 'FOUR', 'DOT', 'BOX_OUT', 'NO_BALL', 'WIDE', 'WICKET', 'RUNS', 'RETIRED_HURT'));
