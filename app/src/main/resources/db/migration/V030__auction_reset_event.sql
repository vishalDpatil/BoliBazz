-- Allow AUCTION_RESET events when an organizer stops and resets an auction.
ALTER TABLE auction_event DROP CONSTRAINT IF EXISTS auction_event_type_check;
ALTER TABLE auction_event ADD CONSTRAINT auction_event_type_check
    CHECK (type IN (
        'AUCTION_STARTED', 'SET_DRAWN', 'PLAYER_DRAWN', 'BID',
        'BID_BLOCKED', 'BID_UNDONE', 'SOLD', 'UNSOLD', 'PENDING',
        'AUTOMATIC_SALE', 'RANDOM_DRAW', 'TOPUP', 'ROUND_2_STARTED',
        'AUCTION_FINISHED', 'PLAYER_WITHDRAWN', 'REPLACEMENT', 'AUCTION_RESET'
    ));
