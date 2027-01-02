package com.bolibazz.standings.rules;

import com.bolibazz.scoring.rules.Ball;
import com.bolibazz.scoring.rules.Control;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Pure-Java tournament leaderboards and match-level player scorecards (BR-LDR-01 to 05, C-48, P-18, P-19, A-07).
 * No Spring or SQL.
 */
public final class LeaderboardCalculator {

    private LeaderboardCalculator() {
    }

    public record MvpConfig(int pointsPerRun, int pointsPerWicket, int pointsPerDot) {
        public static MvpConfig defaults() {
            return new MvpConfig(1, 12, 1);
        }
    }

    public record PlayerIdentity(UUID squadMemberId, String name, UUID teamId, String teamName, String photoUrl) {
        public PlayerIdentity(UUID squadMemberId, String name, UUID teamId, String teamName) {
            this(squadMemberId, name, teamId, teamName, null);
        }
    }

    public record MatchBallInput(
            UUID matchId,
            String matchLabel,
            String stage,
            String resultType,
            List<Ball> mainInningsDeliveries
    ) {
    }

    public record PlayerMatchLine(
            UUID matchId,
            String matchLabel,
            int runs,
            int ballsFaced,
            int ones,
            int twos,
            int fours,
            int runningFours,
            boolean out,
            String dismissalSummary,
            int legalBallsBowled,
            int runsConceded,
            int wickets,
            int dots,
            int wides,
            int noBalls,
            int mvpPoints
    ) {
    }

    public record BattingLeaderRow(
            int rank,
            UUID squadMemberId,
            String playerName,
            UUID teamId,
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
        public BattingLeaderRow(int rank, UUID squadMemberId, String playerName, UUID teamId, String teamName,
                                int matches, int runs, int ballsFaced, int ones, int twos, int fours,
                                int runningFours, double strikeRate, List<PlayerMatchLine> matchLines) {
            this(rank, squadMemberId, playerName, teamId, teamName, matches, runs, ballsFaced, ones, twos,
                    fours, runningFours, strikeRate, matchLines, null);
        }
    }

    public record BowlingLeaderRow(
            int rank,
            UUID squadMemberId,
            String playerName,
            UUID teamId,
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
        public BowlingLeaderRow(int rank, UUID squadMemberId, String playerName, UUID teamId, String teamName,
                                int matches, int wickets, int legalBalls, int runsConceded, int dots,
                                int wides, int noBalls, double economy, List<PlayerMatchLine> matchLines) {
            this(rank, squadMemberId, playerName, teamId, teamName, matches, wickets, legalBalls, runsConceded,
                    dots, wides, noBalls, economy, matchLines, null);
        }
    }

    public record MvpLeaderRow(
            int rank,
            UUID squadMemberId,
            String playerName,
            UUID teamId,
            String teamName,
            int matches,
            int mvpPoints,
            int runs,
            int wickets,
            int dots,
            List<PlayerMatchLine> matchLines,
            String photoUrl
    ) {
        public MvpLeaderRow(int rank, UUID squadMemberId, String playerName, UUID teamId, String teamName,
                            int matches, int mvpPoints, int runs, int wickets, int dots,
                            List<PlayerMatchLine> matchLines) {
            this(rank, squadMemberId, playerName, teamId, teamName, matches, mvpPoints, runs, wickets, dots,
                    matchLines, null);
        }
    }

    public record TopPerformer(UUID squadMemberId, String playerName, UUID teamId, String teamName,
                               int mvpPoints, int runs, int wickets, int dots, boolean manual, String photoUrl) {
        public TopPerformer(UUID squadMemberId, String playerName, UUID teamId, String teamName,
                            int mvpPoints, int runs, int wickets, int dots, boolean manual) {
            this(squadMemberId, playerName, teamId, teamName, mvpPoints, runs, wickets, dots, manual, null);
        }

        public TopPerformer(UUID squadMemberId, String playerName, UUID teamId, String teamName,
                            int mvpPoints, int runs, int wickets, int dots) {
            this(squadMemberId, playerName, teamId, teamName, mvpPoints, runs, wickets, dots, false, null);
        }
    }

    public record MatchPlayerCards(
            List<MatchBatterLine> batters,
            List<MatchBowlerLine> bowlers,
            TopPerformer topPerformer
    ) {
    }

    public record MatchBatterLine(UUID squadMemberId, String playerName, UUID teamId, int runs, int ballsFaced,
                                  int ones, int twos, int fours, int runningFours, boolean out, String dismissalSummary) {
    }

    public record MatchBowlerLine(UUID squadMemberId, String playerName, UUID teamId, int legalBalls,
                                  int runsConceded, int wickets, int wides, int noBalls, int dots) {
    }

    public record Leaderboards(
            List<BattingLeaderRow> mostRuns,
            List<BowlingLeaderRow> mostWickets,
            List<MvpLeaderRow> mvp
    ) {
    }

    public static Leaderboards calculate(
            List<MatchBallInput> officialMatches,
            Map<UUID, PlayerIdentity> players,
            MvpConfig mvpConfig) {
        Map<UUID, List<PlayerMatchLine>> linesByPlayer = new HashMap<>();

        for (MatchBallInput match : officialMatches) {
            // BR-LDR-03: walkovers and both-absent abandonments have no ball figures; Super Overs excluded.
            if ("WALKOVER".equals(match.resultType())) {
                continue;
            }
            Map<UUID, PlayerMatchAccumulator> perPlayer = accumulateMatch(match.mainInningsDeliveries(), mvpConfig);
            for (Map.Entry<UUID, PlayerMatchAccumulator> e : perPlayer.entrySet()) {
                linesByPlayer.computeIfAbsent(e.getKey(), k -> new ArrayList<>())
                        .add(e.getValue().toLine(match.matchId(), match.matchLabel()));
            }
        }

        List<BattingLeaderRow> batting = new ArrayList<>();
        List<BowlingLeaderRow> bowling = new ArrayList<>();
        List<MvpLeaderRow> mvp = new ArrayList<>();

        for (Map.Entry<UUID, List<PlayerMatchLine>> e : linesByPlayer.entrySet()) {
            UUID pid = e.getKey();
            PlayerIdentity id = players.get(pid);
            if (id == null) {
                continue;
            }
            List<PlayerMatchLine> lines = List.copyOf(e.getValue());
            int runs = lines.stream().mapToInt(PlayerMatchLine::runs).sum();
            int balls = lines.stream().mapToInt(PlayerMatchLine::ballsFaced).sum();
            int ones = lines.stream().mapToInt(PlayerMatchLine::ones).sum();
            int twos = lines.stream().mapToInt(PlayerMatchLine::twos).sum();
            int fours = lines.stream().mapToInt(PlayerMatchLine::fours).sum();
            int runningFours = lines.stream().mapToInt(PlayerMatchLine::runningFours).sum();
            int bowledBalls = lines.stream().mapToInt(PlayerMatchLine::legalBallsBowled).sum();
            int conceded = lines.stream().mapToInt(PlayerMatchLine::runsConceded).sum();
            int wickets = lines.stream().mapToInt(PlayerMatchLine::wickets).sum();
            int dots = lines.stream().mapToInt(PlayerMatchLine::dots).sum();
            int wides = lines.stream().mapToInt(PlayerMatchLine::wides).sum();
            int noBalls = lines.stream().mapToInt(PlayerMatchLine::noBalls).sum();
            int mvpPts = lines.stream().mapToInt(PlayerMatchLine::mvpPoints).sum();
            double sr = balls == 0 ? 0.0 : (runs * 100.0) / balls;
            double econ = bowledBalls == 0 ? Double.MAX_VALUE : conceded / (bowledBalls / 6.0);

            if (runs > 0 || balls > 0) {
                batting.add(new BattingLeaderRow(0, pid, id.name(), id.teamId(), id.teamName(),
                        lines.size(), runs, balls, ones, twos, fours, runningFours, sr, lines, id.photoUrl()));
            }
            if (wickets > 0 || bowledBalls > 0 || wides > 0 || noBalls > 0) {
                bowling.add(new BowlingLeaderRow(0, pid, id.name(), id.teamId(), id.teamName(),
                        lines.size(), wickets, bowledBalls, conceded, dots, wides, noBalls,
                        bowledBalls == 0 ? 0.0 : econ, lines, id.photoUrl()));
            }
            if (mvpPts > 0 || runs > 0 || wickets > 0 || dots > 0) {
                mvp.add(new MvpLeaderRow(0, pid, id.name(), id.teamId(), id.teamName(),
                        lines.size(), mvpPts, runs, wickets, dots, lines, id.photoUrl()));
            }
        }

        // P-18: Most runs ties -> higher strike rate, then fewer balls faced.
        batting.sort(Comparator.comparingInt(BattingLeaderRow::runs).reversed()
                .thenComparing(Comparator.comparingDouble(BattingLeaderRow::strikeRate).reversed())
                .thenComparingInt(BattingLeaderRow::ballsFaced)
                .thenComparing(BattingLeaderRow::playerName, String.CASE_INSENSITIVE_ORDER));
        List<BattingLeaderRow> rankedBatting = new ArrayList<>(batting.size());
        for (int i = 0; i < batting.size(); i++) {
            BattingLeaderRow r = batting.get(i);
            rankedBatting.add(new BattingLeaderRow(i + 1, r.squadMemberId(), r.playerName(), r.teamId(),
                    r.teamName(), r.matches(), r.runs(), r.ballsFaced(), r.ones(), r.twos(), r.fours(),
                    r.runningFours(), r.strikeRate(), r.matchLines(), r.photoUrl()));
        }

        // P-18: Most wickets ties -> lower economy (among bowlers who bowled legal balls), then fewer runs conceded.
        bowling.sort(Comparator.comparingInt(BowlingLeaderRow::wickets).reversed()
                .thenComparingDouble(r -> r.legalBalls() == 0 ? Double.MAX_VALUE : r.economy())
                .thenComparingInt(BowlingLeaderRow::runsConceded)
                .thenComparing(BowlingLeaderRow::playerName, String.CASE_INSENSITIVE_ORDER));
        List<BowlingLeaderRow> rankedBowling = new ArrayList<>(bowling.size());
        for (int i = 0; i < bowling.size(); i++) {
            BowlingLeaderRow r = bowling.get(i);
            rankedBowling.add(new BowlingLeaderRow(i + 1, r.squadMemberId(), r.playerName(), r.teamId(),
                    r.teamName(), r.matches(), r.wickets(), r.legalBalls(), r.runsConceded(), r.dots(),
                    r.wides(), r.noBalls(), r.economy(), r.matchLines(), r.photoUrl()));
        }

        // P-18: Equal MVP points share a rank (1, 1, 3, ...).
        mvp.sort(Comparator.comparingInt(MvpLeaderRow::mvpPoints).reversed()
                .thenComparing(MvpLeaderRow::playerName, String.CASE_INSENSITIVE_ORDER));
        List<MvpLeaderRow> rankedMvp = new ArrayList<>(mvp.size());
        int currentRank = 1;
        for (int i = 0; i < mvp.size(); i++) {
            if (i > 0 && mvp.get(i).mvpPoints() < mvp.get(i - 1).mvpPoints()) {
                currentRank = i + 1;
            }
            MvpLeaderRow r = mvp.get(i);
            rankedMvp.add(new MvpLeaderRow(currentRank, r.squadMemberId(), r.playerName(), r.teamId(),
                    r.teamName(), r.matches(), r.mvpPoints(), r.runs(), r.wickets(), r.dots(), r.matchLines(),
                    r.photoUrl()));
        }

        return new Leaderboards(rankedBatting, rankedBowling, rankedMvp);
    }

    /** Full batting/bowling card (A-07) + Top performer (P-19/AC-LDR-06) for a single match. */
    public static MatchPlayerCards matchCards(
            List<Ball> mainInningsDeliveries,
            Map<UUID, PlayerIdentity> players,
            MvpConfig mvpConfig,
            boolean includeTopPerformer) {
        return matchCards(mainInningsDeliveries, players, mvpConfig, includeTopPerformer, null);
    }

    /** Full batting/bowling card + Man of the Match (auto MVP or explicit organizer override, C-79). */
    public static MatchPlayerCards matchCards(
            List<Ball> mainInningsDeliveries,
            Map<UUID, PlayerIdentity> players,
            MvpConfig mvpConfig,
            boolean includeTopPerformer,
            UUID manualManOfTheMatchId) {
        Map<UUID, PlayerMatchAccumulator> acc = accumulateMatch(mainInningsDeliveries, mvpConfig);
        List<MatchBatterLine> batters = new ArrayList<>();
        List<MatchBowlerLine> bowlers = new ArrayList<>();
        TopPerformer top = null;

        for (Map.Entry<UUID, PlayerMatchAccumulator> e : acc.entrySet()) {
            UUID pid = e.getKey();
            PlayerIdentity id = players.get(pid);
            String name = id != null ? id.name() : "";
            UUID teamId = id != null ? id.teamId() : null;
            String teamName = id != null ? id.teamName() : "";
            PlayerMatchAccumulator a = e.getValue();

            if (a.batted) {
                batters.add(new MatchBatterLine(pid, name, teamId, a.runs, a.ballsFaced, a.ones, a.twos,
                        a.fours, a.runningFours, a.out, a.dismissalSummary));
            }
            if (a.bowledBalls > 0 || a.wides > 0 || a.noBalls > 0 || a.wickets > 0) {
                bowlers.add(new MatchBowlerLine(pid, name, teamId, a.bowledBalls, a.runsConceded, a.wickets,
                        a.wides, a.noBalls, a.dots));
            }
            if (includeTopPerformer && manualManOfTheMatchId == null && a.mvpPoints(mvpConfig) > 0) {
                int pts = a.mvpPoints(mvpConfig);
                if (top == null || pts > top.mvpPoints()
                        || (pts == top.mvpPoints() && a.runs > top.runs())) {
                    top = new TopPerformer(pid, name, teamId, teamName, pts, a.runs, a.wickets, a.dots, false,
                            id != null ? id.photoUrl() : null);
                }
            }
        }
        if (includeTopPerformer && manualManOfTheMatchId != null) {
            PlayerIdentity id = players.get(manualManOfTheMatchId);
            if (id != null) {
                PlayerMatchAccumulator a = acc.get(manualManOfTheMatchId);
                int runs = a == null ? 0 : a.runs;
                int wickets = a == null ? 0 : a.wickets;
                int dots = a == null ? 0 : a.dots;
                int pts = a == null ? 0 : a.mvpPoints(mvpConfig);
                top = new TopPerformer(id.squadMemberId(), id.name(), id.teamId(), id.teamName(),
                        pts, runs, wickets, dots, true, id.photoUrl());
            }
        }
        return new MatchPlayerCards(batters, bowlers, top);
    }

    private static Map<UUID, PlayerMatchAccumulator> accumulateMatch(List<Ball> deliveries, MvpConfig mvpConfig) {
        List<Ball> sorted = deliveries.stream()
                .filter(b -> !b.voided())
                .filter(b -> "1".equals(b.innings()) || "2".equals(b.innings()))
                .sorted(Comparator.comparing(Ball::innings).thenComparingInt(Ball::sequence))
                .toList();

        Map<UUID, PlayerMatchAccumulator> map = new LinkedHashMap<>();
        for (Ball b : sorted) {
            if (b.strikerId() != null) {
                PlayerMatchAccumulator striker = map.computeIfAbsent(b.strikerId(), k -> new PlayerMatchAccumulator());
                striker.batted = true;
                striker.runs += b.runsBatter();
                if (b.control() != Control.WIDE && b.control() != Control.RETIRED_HURT) {
                    striker.ballsFaced++;
                }
                if (b.control() == Control.ONE && b.runsBatter() == 1) {
                    striker.ones++;
                } else if (b.control() == Control.TWO && b.runsBatter() == 2) {
                    striker.twos++;
                } else if (b.control() == Control.FOUR && b.runsBatter() == 4) {
                    striker.fours++;
                } else if (b.control() == Control.RUNS && b.runsBatter() == 4) {
                    striker.runningFours++;
                }
            }
            if (b.nonStrikerId() != null) {
                map.computeIfAbsent(b.nonStrikerId(), k -> new PlayerMatchAccumulator()).batted = true;
            }
            if (b.isWicket() && b.dismissedSquadMemberId() != null) {
                PlayerMatchAccumulator dismissed = map.computeIfAbsent(
                        b.dismissedSquadMemberId(), k -> new PlayerMatchAccumulator());
                dismissed.batted = true;
                dismissed.out = true;
                dismissed.dismissalSummary = b.control() == Control.BOX_OUT && b.dismissalType() == null
                        ? "Box out"
                        : formatDismissal(b.dismissalType());
            }
            if (b.bowlerId() != null) {
                PlayerMatchAccumulator bowler = map.computeIfAbsent(b.bowlerId(), k -> new PlayerMatchAccumulator());
                if (b.legal()) {
                    bowler.bowledBalls++;
                }
                bowler.runsConceded += b.totalRuns();
                if (b.control() == Control.DOT) {
                    bowler.dots++;
                } else if (b.control() == Control.WIDE) {
                    bowler.wides++;
                } else if (b.control() == Control.NO_BALL) {
                    bowler.noBalls++;
                }
                if (b.isWicket() && !"RUN_OUT".equals(b.dismissalType())) {
                    bowler.wickets++;
                }
            }
        }
        for (PlayerMatchAccumulator a : map.values()) {
            a.cachedMvp = a.mvpPoints(mvpConfig);
        }
        return map;
    }

    public record FieldingLine(PlayerIdentity player, int catches, int stumpings, int caughtAndBowled) {
        public int dismissals() {
            return catches + stumpings;
        }
    }

    /** Rebuild credits from the same official deliveries as the three cap boards. */
    public static List<FieldingLine> fielding(List<MatchBallInput> matches, Map<UUID, PlayerIdentity> players) {
        Map<UUID, FieldingLine> totals = new HashMap<>();
        for (var match : matches) {
            if ("WALKOVER".equals(match.resultType())) continue;
            for (Ball ball : match.mainInningsDeliveries()) {
                UUID id = ball.fielderSquadMemberId();
                if (id == null || !players.containsKey(id) || ball.voided() || !ball.isWicket()
                        || !("1".equals(ball.innings()) || "2".equals(ball.innings()))) continue;
                boolean caught = "CAUGHT".equals(ball.dismissalType());
                if (!caught && !"STUMPED".equals(ball.dismissalType()) && !"STUMPED_WIDE".equals(ball.dismissalType())) continue;
                FieldingLine row = totals.getOrDefault(id, new FieldingLine(players.get(id), 0, 0, 0));
                totals.put(id, new FieldingLine(row.player(), row.catches() + (caught ? 1 : 0),
                        row.stumpings() + (caught ? 0 : 1),
                        row.caughtAndBowled() + (caught && id.equals(ball.bowlerId()) ? 1 : 0)));
            }
        }
        return totals.values().stream().sorted(Comparator.comparingInt(FieldingLine::dismissals).reversed()
                .thenComparing(r -> r.player().name()).thenComparing(r -> r.player().squadMemberId())).toList();
    }

    private static String formatDismissal(String type) {
        if (type == null) {
            return "Out";
        }
        return switch (type) {
            case "BOWLED" -> "Bowled";
            case "CAUGHT" -> "Caught";
            case "BOX_OUT" -> "Box out";
            case "RUN_OUT" -> "Run out";
            case "STUMPED", "STUMPED_WIDE" -> "Stumped";
            default -> type;
        };
    }

    private static final class PlayerMatchAccumulator {
        boolean batted;
        int runs;
        int ballsFaced;
        int ones;
        int twos;
        int fours;
        int runningFours;
        boolean out;
        String dismissalSummary;
        int bowledBalls;
        int runsConceded;
        int wickets;
        int dots;
        int wides;
        int noBalls;
        int cachedMvp;

        int mvpPoints(MvpConfig c) {
            return runs * c.pointsPerRun() + wickets * c.pointsPerWicket() + dots * c.pointsPerDot();
        }

        PlayerMatchLine toLine(UUID matchId, String matchLabel) {
            return new PlayerMatchLine(matchId, matchLabel, runs, ballsFaced, ones, twos, fours, runningFours, out, dismissalSummary,
                    bowledBalls, runsConceded, wickets, dots, wides, noBalls, cachedMvp);
        }
    }
}
