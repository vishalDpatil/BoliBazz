-- Support server-side auction pause/resume status and audit events.
ALTER TABLE auction DROP CONSTRAINT IF EXISTS auction_status_check;
ALTER TABLE auction ADD CONSTRAINT auction_status_check
    CHECK (status IN ('RUNNING', 'PAUSED', 'FINISHED'));

ALTER TABLE auction_event DROP CONSTRAINT IF EXISTS auction_event_type_check;
ALTER TABLE auction_event ADD CONSTRAINT auction_event_type_check
    CHECK (type IN (
        'AUCTION_STARTED', 'SET_DRAWN', 'PLAYER_DRAWN', 'BID',
        'BID_BLOCKED', 'BID_UNDONE', 'SOLD', 'UNSOLD', 'PENDING',
        'AUTOMATIC_SALE', 'RANDOM_DRAW', 'TOPUP', 'ROUND_2_STARTED',
        'AUCTION_FINISHED', 'AUCTION_RESET', 'AUCTION_PAUSED', 'AUCTION_RESUMED',
        'PLAYER_WITHDRAWN', 'REPLACEMENT'
    ));
