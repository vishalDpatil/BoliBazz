-- C-65: wrong passwords lock sign-in for that username from that device only, so the counters
-- moved from the account rows into the server's memory.
ALTER TABLE app_user DROP COLUMN failed_attempts, DROP COLUMN locked_until;
ALTER TABLE scorer_login DROP COLUMN failed_attempts, DROP COLUMN locked_until;
