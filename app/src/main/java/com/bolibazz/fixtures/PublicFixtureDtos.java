package com.bolibazz.fixtures;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Viewer-facing API records for module 4 (LLD §B.5), an explicit allow-list (AGENTS rule 3): schedule,
 * pairing or placeholder, court, status - no squad member IDs, no organizer-only fields.
 */
public final class PublicFixtureDtos {

    private PublicFixtureDtos() {
    }

    public record PublicMatchTeamRef(String name) {
    }

    public record PublicManOfTheMatch(String playerName, String teamName, int mvpPoints,
                                      int runs, int wickets, int dots, boolean manual, String photoUrl) {
        public PublicManOfTheMatch(String playerName, String teamName, int mvpPoints,
                                   int runs, int wickets, int dots, boolean manual) {
            this(playerName, teamName, mvpPoints, runs, wickets, dots, manual, null);
        }
    }

    public record PublicMatchView(UUID id, String stage, Integer round, String slotLabel, PublicMatchTeamRef homeTeam,
                                  String homePlaceholder, PublicMatchTeamRef awayTeam, String awayPlaceholder,
                                  boolean bye, LocalDate date, LocalTime time, String court, String status,
                                  PublicMatchTeamRef winnerTeam, String walkoverReason, boolean lineupSet,
                                  Integer matchOrder, boolean rescheduled, String rescheduleReason,
                                  PublicManOfTheMatch manOfTheMatch) {
        public PublicMatchView(UUID id, String stage, Integer round, String slotLabel, PublicMatchTeamRef homeTeam,
                               String homePlaceholder, PublicMatchTeamRef awayTeam, String awayPlaceholder,
                               boolean bye, LocalDate date, LocalTime time, String court, String status,
                               PublicMatchTeamRef winnerTeam, String walkoverReason, boolean lineupSet,
                               Integer matchOrder, boolean rescheduled, String rescheduleReason) {
            this(id, stage, round, slotLabel, homeTeam, homePlaceholder, awayTeam, awayPlaceholder,
                    bye, date, time, court, status, winnerTeam, walkoverReason, lineupSet,
                    matchOrder, rescheduled, rescheduleReason, null);
        }
    }

    public record PublicFixturesView(List<PublicMatchView> matches) {
    }
}
