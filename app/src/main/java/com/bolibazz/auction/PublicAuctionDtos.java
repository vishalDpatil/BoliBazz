package com.bolibazz.auction;

import com.bolibazz.auction.AuctionDtos.AuctionRoleLimit;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Viewer-facing API records for module 3 (LLD §B.5), an explicit allow-list (AGENTS rule 3, P-46): no
 * fee_inr, no applicant IDs, no contact details, no blocked bids.
 */
public final class PublicAuctionDtos {

    private PublicAuctionDtos() {
    }

    public record PublicAuctionSetProgress(String role, int left, int total) {
    }

    public record PublicAuctionHighestBid(String teamName, int amount) {
    }

    public record PublicAuctionBid(String teamName, int amount) {
    }

    public record PublicAuctionLotView(String name, String photoUrl, String role, String priceGroup, int openingPrice,
                                       PublicAuctionHighestBid highestBid) {
    }

    public record PublicAuctionTeamView(String name, String logoUrl, int pointsLeft, int filled, int squadSize,
                                        Map<String, Integer> roleCounts, Map<String, AuctionRoleLimit> roleLimits) {
    }

    public record PublicAuctionEventView(long seq, String type, String message, String teamName, String applicantName,
                                         Integer amount, Instant at) {
    }

    public record PublicAuctionView(String status, int round, PublicAuctionSetProgress setProgress,
                                    PublicAuctionLotView lot, List<PublicAuctionBid> lastBids,
                                    List<PublicAuctionTeamView> teams, List<PublicAuctionEventView> events,
                                    long latestSeq) {
    }

    public record PublicSquadMemberView(String name, String role, int price, String acquiredVia, String status,
                                        String shareCardPath, String photoUrl) {
    }

    public record PublicSquadView(String teamName, String logoUrl, String teamCardPath,
                                  List<PublicSquadMemberView> members) {
    }
}
