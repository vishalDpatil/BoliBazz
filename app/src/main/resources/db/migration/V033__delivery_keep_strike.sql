-- Keeps striker at the crease for zone/boundary no-balls (No + 1D, No + 2D, No + 4 boundary)
-- while running no-balls (No + 1/2/3/4 run) rotate strike on odd runs.
ALTER TABLE delivery
    ADD COLUMN keep_strike boolean NOT NULL DEFAULT false;
