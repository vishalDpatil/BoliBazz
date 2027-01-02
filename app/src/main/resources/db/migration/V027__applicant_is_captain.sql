-- Track Excel/designated captains so the Chitthi draw can show only captain candidates.
-- Captains still keep approved_role = 'ALL_ROUNDER' for auction/squad rules.
ALTER TABLE applicant ADD COLUMN IF NOT EXISTS is_captain boolean NOT NULL DEFAULT false;
