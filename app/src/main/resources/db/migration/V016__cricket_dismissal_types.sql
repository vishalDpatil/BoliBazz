-- Align dismissal_type constraint with all supported cricket & box-cricket dismissals.
ALTER TABLE delivery DROP CONSTRAINT IF EXISTS delivery_dismissal_type_check;
ALTER TABLE delivery ADD CONSTRAINT delivery_dismissal_type_check
    CHECK (dismissal_type IS NULL OR dismissal_type IN ('BOWLED', 'BOX_OUT', 'RUN_OUT', 'STUMPED', 'STUMPED_WIDE', 'RETIRED_HURT'));
