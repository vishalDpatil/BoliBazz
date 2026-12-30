-- Allow pre-auction captain assignment (chosen offline at the tournament's default base price).
ALTER TABLE squad_member DROP CONSTRAINT squad_member_acquired_via_check;
ALTER TABLE squad_member ADD CONSTRAINT squad_member_acquired_via_check
    CHECK (acquired_via IN ('BID', 'AUTOMATIC', 'REPLACEMENT', 'CAPTAIN'));
