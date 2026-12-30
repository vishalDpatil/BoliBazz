-- Per-tournament setting: allow friendly leagues to auto-confirm submitted scorecards straight to OFFICIAL.
-- Defaults to true to preserve confirmed rule C-09 for competitive/prize tournaments.
ALTER TABLE tournament_rules
    ADD COLUMN require_organizer_result_approval boolean NOT NULL DEFAULT true;
