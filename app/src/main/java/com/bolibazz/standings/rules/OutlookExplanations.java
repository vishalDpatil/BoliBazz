package com.bolibazz.standings.rules;

import com.bolibazz.standings.rules.QualificationOutlookEngine.NrrMarginHint;
import com.bolibazz.standings.rules.StandingsEngine.DetailedTeamRow;
import com.bolibazz.standings.rules.StandingsEngine.PointsConfig;
import com.bolibazz.tournament.rules.Rules.Format;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Human-readable explanations, other-match dependencies, and P-20 NRR margin hints for {@link QualificationOutlookEngine}. */
final class OutlookExplanations {

    private OutlookExplanations() {
    }

    static Integer computeWinsNeeded(
            int x, int n, int cutoff, int[] curPts, int[] curWins, int[] rank, String[] tiedGroup,
            int[] remCount, List<int[]> edges, PointsConfig cfg, List<String> tieBreakers) {
        int rem = remCount[x];
        for (int w = 1; w <= rem; w++) {
            if (QualificationOutlookEngine.isTeamGuaranteedWithFixedResults(x, w, rem - w, n, cutoff, curPts, curWins,
                    rank, tiedGroup, remCount, edges, cfg, tieBreakers)) {
                return w;
            }
        }
        return null;
    }

    static boolean isNrrRelevant(int x, int n, int[] curPts, int[] remCount, PointsConfig cfg, List<String> tieBreakers) {
        if (!tieBreakers.contains("NRR")) {
            return false;
        }
        int xMax = curPts[x] + remCount[x] * cfg.win();
        int xMin = curPts[x] + remCount[x] * cfg.loss();
        for (int y = 0; y < n; y++) {
            if (y == x) {
                continue;
            }
            int yMin = curPts[y] + remCount[y] * cfg.loss();
            int yMax = curPts[y] + remCount[y] * cfg.win();
            if (Math.max(xMin, yMin) <= Math.min(xMax, yMax)) {
                return true;
            }
        }
        return false;
    }

    static List<String> computeDependencies(
            int x, int n, int cutoff, int[] curPts, int[] curWins, int[] rank, String[] tiedGroup,
            int[] remCount, List<int[]> edges, PointsConfig cfg, List<String> tieBreakers,
            List<DetailedTeamRow> rows, Map<UUID, String> teamNames) {
        List<String> deps = new ArrayList<>();
        if (edges.size() <= 10) {
            for (int mIdx = 0; mIdx < edges.size(); mIdx++) {
                int[] e = edges.get(mIdx);
                if (e[0] == x || e[1] == x) {
                    continue;
                }
                String nameA = nameOf(rows.get(e[0]).summary().teamId(), teamNames);
                String nameB = nameOf(rows.get(e[1]).summary().teamId(), teamNames);

                int[] ptsA = Arrays.copyOf(curPts, n);
                int[] winsA = Arrays.copyOf(curWins, n);
                ptsA[e[0]] += cfg.win();
                ptsA[e[1]] += cfg.loss();
                winsA[e[0]]++;

                int[] ptsB = Arrays.copyOf(curPts, n);
                int[] winsB = Arrays.copyOf(curWins, n);
                ptsB[e[1]] += cfg.win();
                ptsB[e[0]] += cfg.loss();
                winsB[e[1]]++;

                List<int[]> rest = new ArrayList<>(edges.size() - 1);
                int[] remRest = Arrays.copyOf(remCount, n);
                remRest[e[0]]--;
                remRest[e[1]]--;
                for (int k = 0; k < edges.size(); k++) {
                    if (k != mIdx) {
                        rest.add(edges.get(k));
                    }
                }
                boolean aCan = QualificationOutlookEngine.canTeamQualify(x, n, cutoff, ptsA, winsA, rank, tiedGroup,
                        remRest, rest, cfg, tieBreakers);
                boolean bCan = QualificationOutlookEngine.canTeamQualify(x, n, cutoff, ptsB, winsB, rank, tiedGroup,
                        remRest, rest, cfg, tieBreakers);
                boolean aGuar = QualificationOutlookEngine.isTeamGuaranteed(x, n, cutoff, ptsA, winsA, rank, tiedGroup,
                        remRest, rest, cfg, tieBreakers);
                boolean bGuar = QualificationOutlookEngine.isTeamGuaranteed(x, n, cutoff, ptsB, winsB, rank, tiedGroup,
                        remRest, rest, cfg, tieBreakers);

                if (aCan && !bCan) {
                    deps.add("Needs " + nameA + " to beat " + nameB);
                } else if (bCan && !aCan) {
                    deps.add("Needs " + nameB + " to beat " + nameA);
                } else if (aGuar && !bGuar) {
                    deps.add("Benefits if " + nameA + " beats " + nameB);
                } else if (bGuar && !aGuar) {
                    deps.add("Benefits if " + nameB + " beats " + nameA);
                }
            }
        }
        return deps;
    }

    /**
     * P-20 / AC-QUA-07: computes the margin needed in team {@code x}'s next match against a standard reference
     * score ({@code 10 * oversPerSide}, e.g. 50 runs in 5 overs) to pass the current cut-off rival's NRR.
     */
    static NrrMarginHint computeNrrHint(int x, List<DetailedTeamRow> rows, int oversPerSide, int cutoff) {
        if (oversPerSide <= 0) {
            return null;
        }
        TeamStandingsRow team = rows.get(x).summary();
        int maxBalls = oversPerSide * 6;
        int refScore = 10 * oversPerSide;

        double targetNrr = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < rows.size(); i++) {
            if (i == x) {
                continue;
            }
            TeamStandingsRow other = rows.get(i).summary();
            if (rows.get(i).rank() <= cutoff + 1 && other.nrr() > team.nrr()) {
                targetNrr = Math.max(targetNrr, other.nrr());
            }
        }
        if (targetNrr == Double.NEGATIVE_INFINITY) {
            return null;
        }

        int minMargin = -1;
        for (int margin = 1; margin <= refScore; margin++) {
            int conceded = refScore - margin;
            double newNrr = nrrWithAdded(team, refScore, maxBalls, conceded, maxBalls);
            if (newNrr > targetNrr) {
                minMargin = margin;
                break;
            }
        }
        if (minMargin == -1) {
            minMargin = refScore;
        }

        int maxChaseBalls = -1;
        for (int balls = maxBalls; balls >= 1; balls--) {
            double newNrr = nrrWithAdded(team, refScore + 1, balls, refScore, maxBalls);
            if (newNrr > targetNrr) {
                maxChaseBalls = balls;
                break;
            }
        }
        String chaseOvers = maxChaseBalls <= 0 ? "0.1" : (maxChaseBalls / 6) + "." + (maxChaseBalls % 6);
        return new NrrMarginHint(refScore, minMargin, chaseOvers);
    }

    private static double nrrWithAdded(
            TeamStandingsRow t, int addForRuns, int addForBalls, int addAgainstRuns, int addAgainstBalls) {
        double forRate = (t.runsFor() + addForRuns) / ((t.ballsFor() + addForBalls) / 6.0);
        double againstRate = (t.runsAgainst() + addAgainstRuns) / ((t.ballsAgainst() + addAgainstBalls) / 6.0);
        return forRate - againstRate;
    }

    static String buildSummary(
            Format format, int cutoff, int rem, Integer winsNeeded, boolean mayComeDownToNrr,
            List<String> dependencies) {
        List<String> parts = new ArrayList<>();
        if (winsNeeded != null) {
            parts.add("Win " + winsNeeded + " of " + rem + " remaining to "
                    + (format == Format.LEAGUE ? "win the league." : "qualify for sure."));
        } else {
            parts.add("Cannot guarantee top " + cutoff + " on points alone.");
        }
        if (!dependencies.isEmpty()) {
            parts.add(String.join("; ", dependencies) + ".");
        }
        if (mayComeDownToNrr) {
            parts.add("May come down to NRR.");
        }
        return String.join(" ", parts);
    }

    private static String nameOf(UUID id, Map<UUID, String> names) {
        return names == null ? id.toString() : names.getOrDefault(id, id.toString());
    }
}
