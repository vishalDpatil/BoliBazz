package com.bolibazz.auction;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Organizer-facing API records for module 3 (LLD §B.5). Entities never leave the service layer. */
public final class AuctionDtos {

    private AuctionDtos() {
    }

    public record AuctionRoleLimit(int min, int max) {
    }

    public record AuctionSetProgress(String role, int left, int total) {
    }

    public record AuctionHighestBid(UUID teamId, String teamName, int amount) {
    }

    public record AuctionBidView(UUID bidId, UUID teamId, String teamName, int amount, String status, Instant createdAt) {
    }

    public record AuctionLotView(UUID lotId, UUID applicantId, String name, String photoUrl, String role,
                                 String priceGroup, int openingPrice, AuctionHighestBid highestBid,
                                 List<AuctionBidView> bids, int nextValidBid) {
    }

    /** {@code blockedCode} is null when the team can bid on the current lot's next valid amount; otherwise
     * one of {@code BidRules.teamFit}'s violation codes (TEAM_FULL, ROLE_MAXIMUM, CATEGORY_PRICE_TAKEN,
     * PURSE_EXCEEDED) or ALLOCATION_INFEASIBLE, for the "Tap a team" screen to show a short reason on the
     * tile. Always null when there is no open lot. */
    public record AuctionTeamView(UUID teamId, String name, String logoUrl, int pointsLeft, int filled, int squadSize,
                                  Map<String, Integer> roleCounts, Map<String, AuctionRoleLimit> roleLimits,
                                  String blockedCode, String blockedMessage) {
    }

    public record AuctionTopupsView(int used, int max, int pointsPerTeam) {
    }

    public record AuctionStateView(String status, int round, String currentRole, AuctionSetProgress setProgress,
                                   AuctionLotView lot, List<AuctionTeamView> teams, AuctionTopupsView topups,
                                   int version, List<UUID> unsoldApplicantIds) {
        public AuctionStateView(String status, int round, String currentRole, AuctionSetProgress setProgress,
                                AuctionLotView lot, List<AuctionTeamView> teams, AuctionTopupsView topups,
                                int version) {
            this(status, round, currentRole, setProgress, lot, teams, topups, version, List.of());
        }

        public AuctionStateView {
            unsoldApplicantIds = unsoldApplicantIds == null ? List.of() : List.copyOf(unsoldApplicantIds);
        }
    }

    public record AuctionAutomaticSale(UUID applicantId, String applicantName, UUID teamId, String teamName, int price) {
    }

    public record AuctionCloseResult(AuctionStateView state, List<AuctionAutomaticSale> automaticSales) {
    }

    public record AuctionBidResult(boolean blocked, com.bolibazz.shared.Violation violation, AuctionStateView state) {
    }

    public record AuctionEventView(long seq, String type, Integer round, UUID lotId, UUID applicantId, String applicantName,
                                   UUID teamId, String teamName, Integer amount, String reasonCode, String message,
                                   String actorType, UUID actorId, Instant at) {
    }

    public record AuctionTopupActivationView(UUID teamId, String teamName, int seq, int round, int points, int feeInr,
                                             Instant activatedAt) {
    }

    public record AuctionBidRequest(UUID teamId, Integer amount) {
    }

    public record AuctionTopupRequest(UUID teamId) {
    }

    public record AuctionNextRequest(String role, Integer basePrice) {
    }

    public record ResetAuctionRequest(String reason, String confirmText) {
    }
}
