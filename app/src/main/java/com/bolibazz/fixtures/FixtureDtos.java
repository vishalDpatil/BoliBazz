package com.bolibazz.fixtures;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/** Organizer-facing API records for module 4 (LLD §B.5). Entities never leave the service layer. */
public final class FixtureDtos {

    private FixtureDtos() {
    }

    public record MatchTeamRef(UUID teamId, String name) {
    }

    public record MatchView(UUID id, String stage, Integer round, String slotLabel, MatchTeamRef homeTeam,
                            String homePlaceholder, MatchTeamRef awayTeam, String awayPlaceholder, boolean bye,
                            LocalDate date, LocalTime time, String court, String status, MatchTeamRef winnerTeam,
                            String walkoverReason, MatchTeamRef repeatBowlerTeam, int version,
                            Integer matchOrder, boolean rescheduled, String rescheduleReason,
                            String pendingReason, PublicFixtureDtos.PublicManOfTheMatch manOfTheMatch) {
        public MatchView(UUID id, String stage, Integer round, String slotLabel, MatchTeamRef homeTeam,
                         String homePlaceholder, MatchTeamRef awayTeam, String awayPlaceholder, boolean bye,
                         LocalDate date, LocalTime time, String court, String status, MatchTeamRef winnerTeam,
                         String walkoverReason, MatchTeamRef repeatBowlerTeam, int version,
                         Integer matchOrder, boolean rescheduled, String rescheduleReason,
                         String pendingReason) {
            this(id, stage, round, slotLabel, homeTeam, homePlaceholder, awayTeam, awayPlaceholder, bye,
                    date, time, court, status, winnerTeam, walkoverReason, repeatBowlerTeam, version,
                    matchOrder, rescheduled, rescheduleReason, pendingReason, null);
        }

        public MatchView withManOfTheMatch(PublicFixtureDtos.PublicManOfTheMatch mom) {
            return new MatchView(id, stage, round, slotLabel, homeTeam, homePlaceholder, awayTeam, awayPlaceholder,
                    bye, date, time, court, status, winnerTeam, walkoverReason, repeatBowlerTeam, version,
                    matchOrder, rescheduled, rescheduleReason, pendingReason, mom);
        }
    }

    public record RegenerateResult(List<MatchView> matches, int added, int removed) {
    }

    public record MatchScheduleRequest(LocalDate date, LocalTime time, String court) {
    }

    public record RescheduleRequest(LocalDate date, LocalTime time, String court, String reason, String move) {
    }

    public record WalkoverRequest(UUID presentTeamId, String reason) {
    }

    public record EligiblePlayerView(UUID squadMemberId, String name, String role, String photoUrl) {
    }

    public record LineupSubmitRequest(List<UUID> squadMemberIds) {
    }

    public record LineupSubmitResult(MatchView match, int accepted, int requiredSize, boolean repeatBowlerNeeded) {
    }
}
