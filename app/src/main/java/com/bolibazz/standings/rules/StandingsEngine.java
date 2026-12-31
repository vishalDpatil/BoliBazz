package com.bolibazz.standings.rules;

import com.bolibazz.scoring.rules.OfficialMatchResult;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * League standings and NRR (BR-STD-01 to 06, C-10, C-12, C-13, C-74) and playoff-placeholder filling
 * (BR-FIX-03/04, C-74). Points always rank first; {@code tieBreakerOrder} is then applied in order, among
 * only the teams still level at each step (BR-STD-03); an unresolved level after every criterion (including a
 * trailing {@code "RANDOM_DRAW"}) is returned in a stable order - BR-STD-06 leaves that to the organizer's
 * recorded draw, which this pure engine doesn't perform.
 */
public final class StandingsEngine {

    private StandingsEngine() {
    }

    public record PointsConfig(int win, int tie, int noResult, int loss) {
    }

    /** Per-match NRR contribution for a team (BR-STD-05, AC-STD-06). */
    public record MatchNrrDetail(
            UUID matchId,
            UUID opponentId,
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

    /** Rich standings row adding shared rank, (SO)/(WO) counts, tie-group metadata, and per-match NRR detail. */
    public record DetailedTeamRow(
            TeamStandingsRow summary,
            int rank,
            int soWins,
            int soLosses,
            int woWins,
            int woLosses,
            String tiedGroupKey,
            boolean drawApplied,
            List<MatchNrrDetail> nrrDetails
    ) {
    }

    public record DetailedStandings(
            List<DetailedTeamRow> rows,
            boolean hasUnresolvedTie,
            Map<String, List<UUID>> unresolvedTiedGroups
    ) {
    }

    private static final double NRR_EPS = 1e-9;

    public static List<TeamStandingsRow> table(
            List<OfficialMatchResult> results, PointsConfig config, List<String> tieBreakerOrder) {
        return detailedTable(List.of(), results, config, tieBreakerOrder, Map.of())
                .rows().stream().map(DetailedTeamRow::summary).toList();
    }

    /**
     * Full standings calculation (BR-STD-01 to 06, C-10, C-12, C-13, C-74): seeds all participating teams,
     * tracks (SO)/(WO) flags and per-match NRR breakdowns, detects unresolved ties after all criteria, and
     * applies organizer-recorded draws when supplied.
     */
    public static DetailedStandings detailedTable(
            List<UUID> allTeamIds,
            List<OfficialMatchResult> results,
            PointsConfig config,
            List<String> tieBreakerOrder,
            Map<String, List<UUID>> recordedDraws) {
        Set<UUID> teamIds = new LinkedHashSet<>(allTeamIds);
        for (OfficialMatchResult r : results) {
            teamIds.add(r.teamAId());
            teamIds.add(r.teamBId());
        }

        Map<UUID, int[]> stats = new HashMap<>(); // played, won, lost, tied, noResult, points, soW, soL, woW, woL
        Map<UUID, int[]> runs = new HashMap<>(); // runsFor, runsAgainst
        Map<UUID, double[]> balls = new HashMap<>(); // ballsFor, ballsAgainst
        Map<UUID, List<MatchNrrDetail>> details = new HashMap<>();
        for (UUID id : teamIds) {
            stats.put(id, new int[10]);
            runs.put(id, new int[2]);
            balls.put(id, new double[2]);
            details.put(id, new ArrayList<>());
        }

        for (OfficialMatchResult r : results) {
            int[] a = stats.get(r.teamAId());
            int[] b = stats.get(r.teamBId());
            a[0]++;
            b[0]++;

            String codeA;
            String codeB;
            if (r.bothTeamsAbsent()) {
                a[4]++;
                b[4]++;
                codeA = "NR (both absent)";
                codeB = "NR (both absent)";
            } else if ("ABANDONED".equals(r.resultType())) {
                a[4]++;
                b[4]++;
                a[5] += config.noResult();
                b[5] += config.noResult();
                codeA = "NR";
                codeB = "NR";
            } else if ("SHARED_POINT".equals(r.resultType())) {
                a[3]++;
                b[3]++;
                a[5] += config.tie();
                b[5] += config.tie();
                codeA = "T";
                codeB = "T";
            } else {
                if (r.winnerTeamId() == null) {
                    // Defensive fallback for legacy/incomplete snapshots without a winner: treat as no result.
                    a[4]++;
                    b[4]++;
                    codeA = "NR";
                    codeB = "NR";
                } else {
                    boolean aWon = r.winnerTeamId().equals(r.teamAId());
                    int[] winner = aWon ? a : b;
                    int[] loser = aWon ? b : a;
                    winner[1]++;
                    winner[5] += config.win();
                    loser[2]++;
                    loser[5] += config.loss();
                    if ("SUPER_OVER".equals(r.resultType())) {
                        winner[6]++;
                        loser[7]++;
                        codeA = aWon ? "W (SO)" : "L (SO)";
                        codeB = aWon ? "L (SO)" : "W (SO)";
                    } else if ("WALKOVER".equals(r.resultType())) {
                        winner[8]++;
                        loser[9]++;
                        codeA = aWon ? "W (WO)" : "L (WO)";
                        codeB = aWon ? "L (WO)" : "W (WO)";
                    } else {
                        codeA = aWon ? "W" : "L";
                        codeB = aWon ? "L" : "W";
                    }
                }
            }

            boolean excl = r.excludedFromNrr();
            double nrrBallsA = excl ? 0.0 : r.nrrBalls(true);
            double nrrBallsB = excl ? 0.0 : r.nrrBalls(false);
            if (!excl) {
                int[] runsA = runs.get(r.teamAId());
                int[] runsB = runs.get(r.teamBId());
                double[] ballsA = balls.get(r.teamAId());
                double[] ballsB = balls.get(r.teamBId());
                runsA[0] += r.teamARuns();
                runsA[1] += r.teamBRuns();
                runsB[0] += r.teamBRuns();
                runsB[1] += r.teamARuns();
                ballsA[0] += nrrBallsA;
                ballsA[1] += nrrBallsB;
                ballsB[0] += nrrBallsB;
                ballsB[1] += nrrBallsA;
            }
            details.get(r.teamAId()).add(new MatchNrrDetail(r.matchId(), r.teamBId(), r.resultType(), codeA,
                    r.teamARuns(), nrrBallsA, r.teamAAllOut(), r.teamBRuns(), nrrBallsB, excl));
            details.get(r.teamBId()).add(new MatchNrrDetail(r.matchId(), r.teamAId(), r.resultType(), codeB,
                    r.teamBRuns(), nrrBallsB, r.teamBAllOut(), r.teamARuns(), nrrBallsA, excl));
        }

        List<TeamStandingsRow> rows = new ArrayList<>();
        for (UUID id : teamIds) {
            int[] s = stats.get(id);
            int[] rn = runs.get(id);
            double[] bl = balls.get(id);
            double nrr = runRate(rn[0], bl[0]) - runRate(rn[1], bl[1]);
            rows.add(new TeamStandingsRow(id, s[0], s[1], s[2], s[3], s[4], s[5], nrr, rn[0], bl[0], rn[1], bl[1]));
        }

        rows.sort((x, y) -> Integer.compare(y.points(), x.points()));
        List<DetailedTeamRow> ranked = new ArrayList<>();
        Map<String, List<UUID>> unresolvedGroups = new LinkedHashMap<>();
        int currentRank = 1;
        int i = 0;
        while (i < rows.size()) {
            int j = i + 1;
            while (j < rows.size() && rows.get(j).points() == rows.get(i).points()) {
                j++;
            }
            List<List<TeamStandingsRow>> levelBuckets = partitionByTieBreakers(
                    rows.subList(i, j), tieBreakerOrder, results);
            for (List<TeamStandingsRow> bucket : levelBuckets) {
                if (bucket.size() == 1) {
                    TeamStandingsRow r = bucket.get(0);
                    int[] s = stats.get(r.teamId());
                    ranked.add(new DetailedTeamRow(r, currentRank, s[6], s[7], s[8], s[9], null, false,
                            List.copyOf(details.get(r.teamId()))));
                    currentRank++;
                } else {
                    String key = tiedGroupKey(bucket);
                    List<UUID> drawOrder = recordedDraws == null ? null : recordedDraws.get(key);
                    Set<UUID> bucketIds = bucket.stream().map(TeamStandingsRow::teamId).collect(Collectors.toSet());
                    boolean drawValid = drawOrder != null && drawOrder.size() == bucket.size()
                            && Set.copyOf(drawOrder).equals(bucketIds);
                    if (drawValid) {
                        Map<UUID, TeamStandingsRow> byId = bucket.stream()
                                .collect(Collectors.toMap(TeamStandingsRow::teamId, x -> x));
                        for (UUID id : drawOrder) {
                            TeamStandingsRow r = byId.get(id);
                            int[] s = stats.get(id);
                            ranked.add(new DetailedTeamRow(r, currentRank, s[6], s[7], s[8], s[9], key, true,
                                    List.copyOf(details.get(id))));
                            currentRank++;
                        }
                    } else {
                        List<UUID> sortedIds = bucket.stream().map(TeamStandingsRow::teamId)
                                .sorted(Comparator.comparing(UUID::toString)).toList();
                        unresolvedGroups.put(key, sortedIds);
                        Map<UUID, TeamStandingsRow> byId = bucket.stream()
                                .collect(Collectors.toMap(TeamStandingsRow::teamId, x -> x));
                        for (UUID id : sortedIds) {
                            TeamStandingsRow r = byId.get(id);
                            int[] s = stats.get(id);
                            ranked.add(new DetailedTeamRow(r, currentRank, s[6], s[7], s[8], s[9], key, false,
                                    List.copyOf(details.get(id))));
                        }
                        currentRank += bucket.size();
                    }
                }
            }
            i = j;
        }
        return new DetailedStandings(ranked, !unresolvedGroups.isEmpty(), unresolvedGroups);
    }

    /** True if any unresolved tie prevents unambiguous assignment of the top {@code cutoff} seeded slots. */
    public static boolean hasUnresolvedCutoffTie(DetailedStandings standings, int cutoff) {
        if (!standings.hasUnresolvedTie() || standings.rows().isEmpty()) {
            return false;
        }
        int limit = Math.min(cutoff, standings.rows().size());
        for (int i = 0; i < limit; i++) {
            if (standings.rows().get(i).tiedGroupKey() != null && !standings.rows().get(i).drawApplied()) {
                return true;
            }
        }
        return false;
    }

    public static String tiedGroupKey(List<TeamStandingsRow> bucket) {
        int pts = bucket.get(0).points();
        String ids = bucket.stream().map(r -> r.teamId().toString()).sorted().collect(Collectors.joining(","));
        return pts + ":" + ids;
    }

    /**
     * Maps the higher seed to its opponent for each not-yet-played playoff slot (BR-FIX-03/04, BR-FIX-06).
     * {@code playoffFormat} is {@code Rules.PlayoffFormat}'s name: {@code "TOP4"}, {@code "IPL"} or
     * {@code "TOP2"}.
     */
    public static Map<UUID, UUID> fillPlayoffPlaceholders(List<TeamStandingsRow> table, String playoffFormat) {
        List<UUID> seed = table.stream().map(TeamStandingsRow::teamId).toList();
        Map<UUID, UUID> pairings = new LinkedHashMap<>();
        switch (playoffFormat) {
            case "TOP4" -> {
                pairings.put(seed.get(0), seed.get(3)); // SF1
                pairings.put(seed.get(1), seed.get(2)); // SF2
            }
            case "IPL" -> {
                pairings.put(seed.get(0), seed.get(1)); // Q1
                pairings.put(seed.get(2), seed.get(3)); // Eliminator
            }
            case "TOP2" -> pairings.put(seed.get(0), seed.get(1)); // Final
            default -> throw new IllegalArgumentException("Unknown playoff format: " + playoffFormat);
        }
        return pairings;
    }

    private static double runRate(int runsTotal, double ballsTotal) {
        return ballsTotal == 0 ? 0.0 : runsTotal / (ballsTotal / 6.0);
    }

    private static List<List<TeamStandingsRow>> partitionByTieBreakers(
            List<TeamStandingsRow> group, List<String> criteria, List<OfficialMatchResult> results) {
        if (group.size() <= 1 || criteria.isEmpty()) {
            return List.of(new ArrayList<>(group));
        }
        String criterion = criteria.get(0);
        List<String> rest = criteria.subList(1, criteria.size());
        if ("POINTS".equals(criterion)) {
            return partitionByTieBreakers(group, rest, results);
        }
        if ("RANDOM_DRAW".equals(criterion) || "DRAW".equals(criterion)) {
            return List.of(new ArrayList<>(group));
        }

        Map<UUID, Double> metric = new HashMap<>();
        for (TeamStandingsRow r : group) {
            metric.put(r.teamId(), switch (criterion) {
                case "WINS" -> (double) r.won();
                case "NRR" -> r.nrr();
                case "HEAD_TO_HEAD" -> (double) headToHeadWins(r.teamId(), group, results);
                default -> throw new IllegalArgumentException("Unknown tie-breaker: " + criterion);
            });
        }

        List<TeamStandingsRow> sorted = new ArrayList<>(group);
        sorted.sort((x, y) -> Double.compare(metric.get(y.teamId()), metric.get(x.teamId())));

        List<List<TeamStandingsRow>> out = new ArrayList<>();
        int i = 0;
        while (i < sorted.size()) {
            int j = i + 1;
            double v = metric.get(sorted.get(i).teamId());
            while (j < sorted.size() && Math.abs(metric.get(sorted.get(j).teamId()) - v) < NRR_EPS) {
                j++;
            }
            out.addAll(partitionByTieBreakers(sorted.subList(i, j), rest, results));
            i = j;
        }
        return out;
    }

    private static int headToHeadWins(UUID teamId, List<TeamStandingsRow> group, List<OfficialMatchResult> results) {
        Set<UUID> groupIds = new LinkedHashSet<>();
        for (TeamStandingsRow r : group) {
            groupIds.add(r.teamId());
        }
        int wins = 0;
        for (OfficialMatchResult r : results) {
            boolean involvesTeam = r.teamAId().equals(teamId) || r.teamBId().equals(teamId);
            boolean bothInGroup = groupIds.contains(r.teamAId()) && groupIds.contains(r.teamBId());
            if (involvesTeam && bothInGroup && teamId.equals(r.winnerTeamId())) {
                wins++;
            }
        }
        return wins;
    }
}
