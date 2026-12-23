-- Fixed match sequence order and single-match reschedule support.
ALTER TABLE match
    ADD COLUMN match_order int NULL,
    ADD COLUMN rescheduled boolean NOT NULL DEFAULT false,
    ADD COLUMN reschedule_reason text NULL;

-- Backfill sequence order for existing fixtures by stage, round, slot_label, id.
WITH ordered AS (
    SELECT id,
           ROW_NUMBER() OVER (
               PARTITION BY tournament_id
               ORDER BY
                   CASE stage WHEN 'LEAGUE' THEN 1 WHEN 'KNOCKOUT' THEN 2 WHEN 'PLAYOFF' THEN 3 ELSE 4 END,
                   round_robin_round NULLS LAST,
                   knockout_round NULLS LAST,
                   slot_label NULLS LAST,
                   id
           ) AS rn
    FROM match
)
UPDATE match m
SET match_order = ordered.rn
FROM ordered
WHERE m.id = ordered.id AND m.match_order IS NULL;
