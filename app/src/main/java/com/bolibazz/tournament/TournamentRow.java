package com.bolibazz.tournament;

import java.time.Instant;
import java.util.UUID;

public record TournamentRow(UUID id, UUID ownerId, String name, String status, String viewerCode,
                            int viewerCodeVersion, String registrationToken, Instant auctionStartedAt,
                            Instant firstTossAt, Instant firstPaymentVerifiedAt, Instant firstOfficialLeagueResultAt,
                            Instant firstOfficialResultAt, Instant createdAt, int version) {

    public boolean archived() {
        return "ARCHIVED".equals(status);
    }

    public String stage() {
        if (firstTossAt != null || firstOfficialLeagueResultAt != null || firstOfficialResultAt != null) {
            return "MATCHES";
        }
        if (auctionStartedAt != null) {
            return "AUCTION";
        }
        return "SETUP";
    }
}
