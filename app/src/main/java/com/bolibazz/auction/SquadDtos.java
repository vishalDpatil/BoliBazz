package com.bolibazz.auction;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Squad-view API records for module 3 (LLD §B.5). */
public final class SquadDtos {

    private SquadDtos() {
    }

    public record SquadMemberView(UUID memberId, UUID applicantId, String name, String role, int price,
                                  String acquiredVia, String status, Integer round, UUID replacesMemberId,
                                  String jerseySize, String photoUrl) {
    }

    public record SquadView(UUID teamId, String teamName, int pointsStart, int topups, int spent, int refunded,
                            int pointsLeft, List<SquadMemberView> members) {
    }

    public record SquadPurseEntryView(String kind, int points, Instant at) {
    }

    public record SquadBlockedRole(String role, String reason) {
    }

    public record SquadReplacementCandidate(UUID applicantId, String name, boolean declaredBatting,
                                            boolean declaredBowling, List<String> allowedRoles,
                                            List<SquadBlockedRole> blockedRoles) {
    }

    public record SquadWithdrawRequest(String reason, Integer refundAmount) {
    }

    public record SquadReplaceRequest(UUID applicantId, String role) {
    }

    public record AssignCaptainRequest(UUID teamId, UUID applicantId) {
    }

    public record SquadAlreadyRecorded(boolean alreadyRecorded, SquadMemberView member) {
    }

    public record SquadReplaceResult(boolean alreadyRecorded, SquadView squad) {
    }
}
