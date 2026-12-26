-- Prevent duplicate pending forgot-password requests per user under concurrent submissions (C-75).
CREATE UNIQUE INDEX password_reset_request_pending_user_uq
    ON password_reset_request (user_id)
    WHERE status = 'PENDING';
