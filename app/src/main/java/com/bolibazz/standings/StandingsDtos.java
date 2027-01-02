package com.bolibazz.standings;

import com.bolibazz.standings.rules.LeaderboardCalculator.PlayerMatchLine;
import com.bolibazz.standings.rules.QualificationOutlookEngine.NrrMarginHint;
import java.util.List;
import java.util.UUID;

/** API DTOs for detailed standings, recorded draws, qualification outlook, and leaderboards (Module 6 LLD §B.5). */
public final class StandingsDtos {

    private StandingsDtos() {
    }

    public record StandingsMatchNrrView(
            UUID matchId,
            String opponentName,
            String resultType,
            String outcomeCode,
            int runsScored,
            double ballsFaced,
            boolean allOutQuotaApplied,
            int runsConceded,
            double ballsBowled,
            boolean excludedFromNrr
    ) {
    }

    public record StandingsDetailedRowView(
            int rank,
            UUID teamId,
            String teamName,
            String shortCode,
            String logoUrl,
            int played,
            int won,
            int lost,
            int tied,
            int noResult,
            int points,
            double nrr,
            int soWins,
            int soLosses,
            int woWins,
            int woLosses,
            String tiedGroupKey,
            boolean drawApplied,
            List<StandingsMatchNrrView> nrrDetails
    ) {
    }

    public record StandingsTiedGroupView(String tiedGroupKey, List<UUID> teamIds, List<String> teamNames) {
    }

    public record StandingsDetailView(
            List<StandingsDetailedRowView> rows,
            boolean hasUnresolvedTie,
            boolean hasUnresolvedCutoffTie,
            List<StandingsTiedGroupView> unresolvedTiedGroups
    ) {
    }

    public record RecordDrawRequest(String tiedGroupKey, List<UUID> orderedTeamIds, String reason) {
    }

    public record TeamOutlookView(
            UUID teamId,
            String teamName,
            String shortCode,
            String status,
            String statusLabel,
            int currentPoints,
            int remainingMatches,
            int maxPossiblePoints,
            Integer winsNeededToGuarantee,
            boolean mayComeDownToNrr,
            String summary,
            List<String> dependencies,
            NrrMarginHint nrrMarginHint
    ) {
    }

    public record QualificationOutlookView(
            boolean active,
            String inactiveReason,
            int officialMatches,
            int totalMatches,
            int requiredMatches,
            int cutoff,
            List<TeamOutlookView> teams
    ) {
    }

    public record BattingLeaderView(
            int rank,
            UUID squadMemberId,
            String playerName,
            String teamName,
            int matches,
            int runs,
            int ballsFaced,
            int ones,
            int twos,
            int fours,
            int runningFours,
            double strikeRate,
            List<PlayerMatchLine> matchLines,
            String photoUrl
    ) {
        public BattingLeaderView(int rank, UUID squadMemberId, String playerName, String teamName,
                                 int matches, int runs, int ballsFaced, int ones, int twos,
                                 int fours, int runningFours, double strikeRate, List<PlayerMatchLine> matchLines) {
            this(rank, squadMemberId, playerName, teamName, matches, runs, ballsFaced, ones, twos,
                    fours, runningFours, strikeRate, matchLines, null);
        }

        public BattingLeaderView(int rank, UUID squadMemberId, String playerName, String teamName,
                                 int matches, int runs, int ballsFaced, int ones, int twos,
                                 double strikeRate, List<PlayerMatchLine> matchLines) {
            this(rank, squadMemberId, playerName, teamName, matches, runs, ballsFaced, ones, twos,
                    0, 0, strikeRate, matchLines, null);
        }
    }

    public record BowlingLeaderView(
            int rank,
            UUID squadMemberId,
            String playerName,
            String teamName,
            int matches,
            int wickets,
            int legalBalls,
            int runsConceded,
            int dots,
            int wides,
            int noBalls,
            double economy,
            List<PlayerMatchLine> matchLines,
            String photoUrl
    ) {
        public BowlingLeaderView(int rank, UUID squadMemberId, String playerName, String teamName,
                                 int matches, int wickets, int legalBalls, int runsConceded, int dots,
                                 int wides, int noBalls, double economy, List<PlayerMatchLine> matchLines) {
            this(rank, squadMemberId, playerName, teamName, matches, wickets, legalBalls, runsConceded,
                    dots, wides, noBalls, economy, matchLines, null);
        }
    }

    public record MvpLeaderView(
            int rank,
            UUID squadMemberId,
            String playerName,
            String teamName,
            int matches,
            int mvpPoints,
            int runs,
            int wickets,
            int dots,
            List<PlayerMatchLine> matchLines,
            String photoUrl
    ) {
        public MvpLeaderView(int rank, UUID squadMemberId, String playerName, String teamName,
                             int matches, int mvpPoints, int runs, int wickets, int dots,
                             List<PlayerMatchLine> matchLines) {
            this(rank, squadMemberId, playerName, teamName, matches, mvpPoints, runs, wickets, dots,
                    matchLines, null);
        }
    }

    public record FieldingLeaderView(String playerName, String teamName, int catches, int stumpings,
                                     int caughtAndBowled, int dismissals, String photoUrl) {
        public FieldingLeaderView(String playerName, String teamName, int catches, int stumpings,
                                  int caughtAndBowled, int dismissals) {
            this(playerName, teamName, catches, stumpings, caughtAndBowled, dismissals, null);
        }
    }

    public record LeaderboardsView(
            List<BattingLeaderView> mostRuns,
            List<BowlingLeaderView> mostWickets,
            List<MvpLeaderView> mvp,
            List<FieldingLeaderView> fielding
    ) {
    }
}
