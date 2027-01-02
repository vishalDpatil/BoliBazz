-- Add optional FIELDER player role across registration, auction lots, and squads.
-- Both declared_batting and declared_bowling may be false to represent a Fielder.

ALTER TABLE applicant DROP CONSTRAINT IF EXISTS applicant_check;
ALTER TABLE applicant DROP CONSTRAINT IF EXISTS applicant_declared_batting_declared_bowling_check;
DO $$
DECLARE
    con_name text;
BEGIN
    SELECT c.conname INTO con_name
    FROM pg_constraint c
    JOIN pg_class t ON c.conrelid = t.oid
    WHERE t.relname = 'applicant'
      AND c.contype = 'c'
      AND pg_get_constraintdef(c.oid) ILIKE '%declared_batting%'
      AND pg_get_constraintdef(c.oid) ILIKE '%declared_bowling%';
    IF con_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE applicant DROP CONSTRAINT %I', con_name);
    END IF;
END $$;

ALTER TABLE applicant DROP CONSTRAINT IF EXISTS applicant_approved_role_check;
ALTER TABLE applicant ADD CONSTRAINT applicant_approved_role_check
    CHECK (approved_role IS NULL OR approved_role IN ('BATSMAN', 'BOWLER', 'ALL_ROUNDER', 'FIELDER'));

ALTER TABLE auction_lot DROP CONSTRAINT IF EXISTS auction_lot_role_check;
ALTER TABLE auction_lot ADD CONSTRAINT auction_lot_role_check
    CHECK (role IN ('BATSMAN', 'BOWLER', 'ALL_ROUNDER', 'FIELDER'));

ALTER TABLE squad_member DROP CONSTRAINT IF EXISTS squad_member_role_check;
ALTER TABLE squad_member ADD CONSTRAINT squad_member_role_check
    CHECK (role IN ('BATSMAN', 'BOWLER', 'ALL_ROUNDER', 'FIELDER'));
