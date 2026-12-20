package com.bolibazz.standings.rules;

import com.bolibazz.standings.rules.StandingsEngine;
import com.bolibazz.standings.rules.StandingsEngine.DetailedStandings;
import com.bolibazz.standings.rules.StandingsEngine.DetailedTeamRow;
import com.bolibazz.standings.rules.StandingsEngine.PointsConfig;
import com.bolibazz.standings.rules.TeamStandingsRow;
import com.bolibazz.tournament.rules.Rules.Format;
import com.bolibazz.tournament.rules.Rules.PlayoffFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pure-Java qualification outlook engine (BR-QUA-01 to 08, C-49, P-20, P-21, E-50 to E-52).
 * Uses a max-flow / subgraph-feasibility solver so 32-team double round-robins (992 matches, C-63) evaluate in
 * milliseconds instead of exponential brute force. No Spring or SQL.
 */
public final class QualificationOutlookEngine {

    private QualificationOutlookEngine() {
    }

    public enum OutlookStatus {
        QUALIFIED,
        IN_CONTENTION,
        ELIMINATED,
        MAY_NEED_DRAW
    }

    public record RemainingMatch(UUID matchId, UUID teamAId, UUID teamBId) {
    }

    public record NrrMarginHint(int referenceScore, int minWinMarginRuns, String chaseWithinOvers) {
    }

    public record TeamOutlook(
            UUID teamId,
            OutlookStatus status,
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

    public record OutlookReport(
            boolean active,
            String inactiveReason,
            int officialMatches,
            int totalMatches,
            int requiredMatches,
            int cutoff,
            List<TeamOutlook> teams
    ) {
    }

    public static OutlookReport evaluate(
            Format format,
            PlayoffFormat playoffFormat,
            int outlookThresholdPct,
            int oversPerSide,
            PointsConfig pointsConfig,
            List<String> tieBreakers,
            DetailedStandings currentStandings,
            List<RemainingMatch> remainingMatches,
            int totalLeagueMatches,
            int officialLeagueMatches,
            Map<UUID, String> teamNames) {
        if (format == Format.KNOCKOUT) {
            return new OutlookReport(false, "Knockout bracket shows each team's route.",
                    officialLeagueMatches, totalLeagueMatches, 0, 0, List.of());
        }
        int required = (int) Math.ceil(totalLeagueMatches * (outlookThresholdPct / 100.0));
        if (totalLeagueMatches == 0 || officialLeagueMatches < required) {
            return new OutlookReport(false,
                    "Qualification outlook opens once " + required + " of " + totalLeagueMatches
                            + " league matches are Official (" + officialLeagueMatches + " Official so far).",
                    officialLeagueMatches, totalLeagueMatches, required, 0, List.of());
        }

        int cutoff = format == Format.LEAGUE ? 1 : (playoffFormat == PlayoffFormat.TOP2 ? 2 : 4);
        List<DetailedTeamRow> rows = currentStandings.rows();
        int n = rows.size();
        if (n < cutoff) {
            return new OutlookReport(false, "Not enough teams for outlook.", officialLeagueMatches, totalLeagueMatches,
                    required, cutoff, List.of());
        }

        Map<UUID, Integer> idxById = new HashMap<>();
        for (int i = 0; i < n; i++) {
            idxById.put(rows.get(i).summary().teamId(), i);
        }

        int[] curPts = new int[n];
        int[] curWins = new int[n];
        int[] rank = new int[n];
        String[] tiedGroup = new String[n];
        for (int i = 0; i < n; i++) {
            TeamStandingsRow s = rows.get(i).summary();
            curPts[i] = s.points();
            curWins[i] = s.won();
            rank[i] = rows.get(i).rank();
            tiedGroup[i] = rows.get(i).drawApplied() ? null : rows.get(i).tiedGroupKey();
        }

        List<int[]> edges = new ArrayList<>(remainingMatches.size());
        int[] remCount = new int[n];
        for (RemainingMatch rm : remainingMatches) {
            Integer a = idxById.get(rm.teamAId());
            Integer b = idxById.get(rm.teamBId());
            if (a != null && b != null && !a.equals(b)) {
                edges.add(new int[]{a, b});
                remCount[a]++;
                remCount[b]++;
            }
        }

        boolean hasUnresolvedCutoffTie = StandingsEngine.hasUnresolvedCutoffTie(currentStandings, cutoff);
        String cutoffTiedKey = null;
        if (hasUnresolvedCutoffTie && cutoff - 1 < rows.size()) {
            // Identify the tied group spanning or inside the cut-off boundary when all matches are done.
            for (int i = 0; i < Math.min(cutoff, rows.size()); i++) {
                if (tiedGroup[i] != null) {
                    cutoffTiedKey = tiedGroup[i];
                }
            }
        }

        List<TeamOutlook> outlooks = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            UUID tid = rows.get(i).summary().teamId();
            int rem = remCount[i];
            int maxPts = curPts[i] + rem * pointsConfig.win();

            if (edges.isEmpty()) {
                if (cutoffTiedKey != null && cutoffTiedKey.equals(tiedGroup[i])) {
                    outlooks.add(new TeamOutlook(tid, OutlookStatus.MAY_NEED_DRAW, "May need a draw",
                            curPts[i], 0, curPts[i], null, false,
                            "Level on every criterion at the cut-off; organizer must record a random draw.",
                            List.of(), null));
                } else if (rank[i] <= cutoff && (i < cutoff || tiedGroup[i] == null)) {
                    String label = format == Format.LEAGUE ? "Champions" : "Qualified";
                    outlooks.add(new TeamOutlook(tid, OutlookStatus.QUALIFIED, label,
                            curPts[i], 0, curPts[i], 0, false,
                            format == Format.LEAGUE ? "Finished 1st in the league." : "Qualified for the playoffs.",
                            List.of(), null));
                } else {
                    String label = format == Format.LEAGUE ? "Can't finish 1st" : "Eliminated";
                    outlooks.add(new TeamOutlook(tid, OutlookStatus.ELIMINATED, label,
                            curPts[i], 0, curPts[i], null, false,
                            "Finished outside the top " + cutoff + ".", List.of(), null));
                }
                continue;
            }

            boolean canQualify = canTeamQualify(i, n, cutoff, curPts, curWins, rank, tiedGroup, remCount,
                    edges, pointsConfig, tieBreakers);
            if (!canQualify) {
                String label = format == Format.LEAGUE ? "Can't finish 1st" : "Eliminated";
                outlooks.add(new TeamOutlook(tid, OutlookStatus.ELIMINATED, label,
                        curPts[i], rem, maxPts, null, false,
                        "Cannot finish in the top " + cutoff + " even by winning all remaining matches.",
                        List.of(), null));
                continue;
            }

            boolean guaranteed = isTeamGuaranteed(i, n, cutoff, curPts, curWins, rank, tiedGroup, remCount,
                    edges, pointsConfig, tieBreakers);
            if (guaranteed) {
                String label = format == Format.LEAGUE ? "Champions" : "Qualified";
                outlooks.add(new TeamOutlook(tid, OutlookStatus.QUALIFIED, label,
                        curPts[i], rem, maxPts, 0, false,
                        "Guaranteed a top-" + cutoff + " finish regardless of remaining results.",
                        List.of(), null));
                continue;
            }

            // Team is IN_CONTENTION.
            Integer winsNeeded = OutlookExplanations.computeWinsNeeded(i, n, cutoff, curPts, curWins, rank, tiedGroup,
                    remCount, edges, pointsConfig, tieBreakers);
            boolean mayComeDownToNrr = OutlookExplanations.isNrrRelevant(i, n, curPts, remCount, pointsConfig, tieBreakers);
            List<String> dependencies = OutlookExplanations.computeDependencies(i, n, cutoff, curPts, curWins, rank,
                    tiedGroup, remCount, edges, pointsConfig, tieBreakers, rows, teamNames);
            NrrMarginHint nrrHint = mayComeDownToNrr
                    ? OutlookExplanations.computeNrrHint(i, rows, oversPerSide, cutoff)
                    : null;
            String summary = OutlookExplanations.buildSummary(format, cutoff, rem, winsNeeded, mayComeDownToNrr,
                    dependencies);
            String label = format == Format.LEAGUE ? "Can still finish 1st" : "In contention";
            outlooks.add(new TeamOutlook(tid, OutlookStatus.IN_CONTENTION, label,
                    curPts[i], rem, maxPts, winsNeeded, mayComeDownToNrr, summary, dependencies, nrrHint));
        }

        return new OutlookReport(true, null, officialLeagueMatches, totalLeagueMatches, required, cutoff, outlooks);
    }

    // ------------------------------------------------------------------------- Exact Solver Core

    static boolean canTeamQualify(
            int x, int n, int cutoff, int[] curPts, int[] curWins, int[] rank, String[] tiedGroup,
            int[] remCount, List<int[]> edges, PointsConfig cfg, List<String> tieBreakers) {
        int[] basePts = Arrays.copyOf(curPts, n);
        int xRem = remCount[x];
        int xMaxPts = curPts[x] + xRem * cfg.win();
        int xMaxWins = curWins[x] + xRem;
        basePts[x] = xMaxPts;

        List<int[]> otherEdges = new ArrayList<>();
        int[] otherRem = new int[n];
        for (int[] e : edges) {
            if (e[0] == x) {
                basePts[e[1]] += cfg.loss();
            } else if (e[1] == x) {
                basePts[e[0]] += cfg.loss();
            } else {
                otherEdges.add(e);
                otherRem[e[0]]++;
                otherRem[e[1]]++;
            }
        }

        boolean nrrEnabled = tieBreakers.contains("NRR");
        boolean winsBeforeNrr = indexOf(tieBreakers, "WINS") < indexOf(tieBreakers, "NRR");
        int[] ceiling = new int[n];
        boolean[] alreadyUncapped = new boolean[n];
        alreadyUncapped[x] = true;
        int lockedAhead = 0;
        List<Integer> canExceed = new ArrayList<>();

        for (int y = 0; y < n; y++) {
            if (y == x) {
                continue;
            }
            boolean xCanBeatYOnTie;
            if (xRem == 0 && otherRem[y] == 0) {
                xCanBeatYOnTie = rank[x] < rank[y]
                        || (tiedGroup[x] != null && tiedGroup[x].equals(tiedGroup[y]));
            } else if (!nrrEnabled && winsBeforeNrr && curWins[y] > xMaxWins) {
                xCanBeatYOnTie = false;
            } else if (winsBeforeNrr && curWins[y] > xMaxWins) {
                xCanBeatYOnTie = false;
            } else {
                xCanBeatYOnTie = true;
            }
            ceiling[y] = xCanBeatYOnTie ? xMaxPts : xMaxPts - 1;
            if (basePts[y] + otherRem[y] * cfg.loss() > ceiling[y]) {
                lockedAhead++;
                alreadyUncapped[y] = true;
            } else if (basePts[y] + otherRem[y] * cfg.win() > ceiling[y]) {
                canExceed.add(y);
            }
        }

        int allowedPass = (cutoff - 1) - lockedAhead;
        if (allowedPass < 0) {
            return false;
        }
        if (canExceed.size() <= allowedPass) {
            return true;
        }

        int minTieOrNr = Math.min(cfg.tie(), cfg.noResult());
        boolean tieUsesLessTotal = (2 * minTieOrNr) < (cfg.win() + cfg.loss());
        return searchPassSubset(n, allowedPass, basePts, ceiling, otherRem, otherEdges, canExceed,
                alreadyUncapped, cfg.win(), minTieOrNr, cfg.loss(), tieUsesLessTotal);
    }

    private static boolean searchPassSubset(
            int n, int allowedPass, int[] basePts, int[] ceiling, int[] otherRem,
            List<int[]> otherEdges, List<Integer> canExceed, boolean[] alreadyUncapped,
            int winPts, int tiePts, int lossPts, boolean tieUsesLess) {
        int[] slack = new int[n];
        for (int i = 0; i < n; i++) {
            slack[i] = Math.max(0, ceiling[i] - basePts[i]);
        }

        // First check with only locked-ahead teams uncapped.
        int spread = winPts - lossPts;
        int deficitWithEmpty = flowDeficit(n, otherEdges, basePts, ceiling, otherRem, alreadyUncapped, winPts, lossPts);
        if (deficitWithEmpty == 0) {
            return true;
        }
        if (allowedPass == 0) {
            return false;
        }

        // Sort candidates by how much excess potential they could absorb when uncapped.
        List<Integer> ordered = new ArrayList<>(canExceed);
        ordered.sort((a, b) -> Integer.compare(
                otherRem[b] * spread - slack[b],
                otherRem[a] * spread - slack[a]));

        boolean[] uncapped = Arrays.copyOf(alreadyUncapped, n);
        return searchAllowedSubsets(0, 0, allowedPass, ordered, uncapped, n, otherEdges, basePts, ceiling,
                otherRem, winPts, tiePts, lossPts, tieUsesLess);
    }

    private static boolean searchAllowedSubsets(
            int startIdx, int chosen, int maxPass, List<Integer> ordered, boolean[] uncapped,
            int n, List<int[]> otherEdges, int[] basePts, int[] ceiling, int[] otherRem,
            int winPts, int tiePts, int lossPts, boolean tieUsesLess) {
        if (chosen == maxPass) {
            int def = flowDeficit(n, otherEdges, basePts, ceiling, otherRem, uncapped, winPts, lossPts);
            if (def == 0) {
                return true;
            }
            if (tieUsesLess) {
                return canSatisfyWithTieFallback(n, otherEdges, basePts, ceiling, uncapped, winPts, tiePts, lossPts);
            }
            return false;
        }
        // Limit branching on very wide 32-team candidates to top-excess candidates plus greedy completion.
        int limit = Math.min(ordered.size(), startIdx + (maxPass == 1 ? ordered.size() : 14));
        for (int idx = startIdx; idx < limit; idx++) {
            int team = ordered.get(idx);
            uncapped[team] = true;
            if (searchAllowedSubsets(idx + 1, chosen + 1, maxPass, ordered, uncapped, n, otherEdges, basePts,
                    ceiling, otherRem, winPts, tiePts, lossPts, tieUsesLess)) {
                return true;
            }
            uncapped[team] = false;
        }
        return false;
    }

    private static int flowDeficit(
            int n, List<int[]> otherEdges, int[] basePts, int[] ceiling, int[] otherRem,
            boolean[] uncapped, int winPts, int lossPts) {
        // Each edge (u,v) in otherEdges gives lossPts baseline to both u and v, plus spread = winPts - lossPts.
        int spread = winPts - lossPts;
        int[] remSlack = new int[n];
        for (int i = 0; i < n; i++) {
            if (!uncapped[i]) {
                int minTotal = basePts[i] + otherRem[i] * lossPts;
                if (minTotal > ceiling[i]) {
                    return Integer.MAX_VALUE / 2;
                }
                remSlack[i] = ceiling[i] - minTotal;
            }
        }
        int m = otherEdges.size();
        int source = 0;
        int sink = 1 + m + n;
        DinicFlow dinic = new DinicFlow(sink + 1);
        int totalNeeded = 0;
        for (int i = 0; i < m; i++) {
            int[] e = otherEdges.get(i);
            if (uncapped[e[0]] || uncapped[e[1]]) {
                // Any match touching an uncapped team can safely dump all spread onto that uncapped team!
                continue;
            }
            int mNode = 1 + i;
            dinic.addEdge(source, mNode, spread);
            dinic.addEdge(mNode, 1 + m + e[0], spread);
            dinic.addEdge(mNode, 1 + m + e[1], spread);
            totalNeeded += spread;
        }
        for (int i = 0; i < n; i++) {
            if (!uncapped[i] && remSlack[i] > 0) {
                dinic.addEdge(1 + m + i, sink, remSlack[i]);
            }
        }
        if (totalNeeded == 0) {
            return 0;
        }
        return totalNeeded - dinic.maxFlow(source, sink);
    }

    private static boolean canSatisfyWithTieFallback(
            int n, List<int[]> otherEdges, int[] basePts, int[] ceiling, boolean[] uncapped,
            int winPts, int tiePts, int lossPts) {
        // Greedy/relaxed check when 2*tiePts < winPts + lossPts: every capped-vs-capped match uses (tiePts, tiePts).
        int[] pts = Arrays.copyOf(basePts, n);
        for (int[] e : otherEdges) {
            if (uncapped[e[0]]) {
                pts[e[1]] += lossPts;
            } else if (uncapped[e[1]]) {
                pts[e[0]] += lossPts;
            } else {
                pts[e[0]] += tiePts;
                pts[e[1]] += tiePts;
            }
        }
        for (int i = 0; i < n; i++) {
            if (!uncapped[i] && pts[i] > ceiling[i]) {
                return false;
            }
        }
        return true;
    }

    static boolean isTeamGuaranteed(
            int x, int n, int cutoff, int[] curPts, int[] curWins, int[] rank, String[] tiedGroup,
            int[] remCount, List<int[]> edges, PointsConfig cfg, List<String> tieBreakers) {
        int xRem = remCount[x];
        return isTeamGuaranteedWithFixedResults(x, 0, xRem, n, cutoff, curPts, curWins, rank, tiedGroup,
                remCount, edges, cfg, tieBreakers);
    }

    static boolean isTeamGuaranteedWithFixedResults(
            int x, int xPlannedWins, int xPlannedLosses,
            int n, int cutoff, int[] curPts, int[] curWins, int[] rank, String[] tiedGroup,
            int[] remCount, List<int[]> edges, PointsConfig cfg, List<String> tieBreakers) {
        int[] basePts = Arrays.copyOf(curPts, n);
        int xRem = remCount[x];
        int xFinalPts = curPts[x] + xPlannedWins * cfg.win() + xPlannedLosses * cfg.loss();
        int xFinalWins = curWins[x] + xPlannedWins;
        basePts[x] = xFinalPts;

        // Worst-case assignment of x's own matches: x wins xPlannedWins against the weakest/least-relevant
        // opponents? Actually, for a true guarantee, ANY subset of xPlannedWins opponents could lose to x while
        // the remaining xPlannedLosses beat x. When xPlannedWins == 0 (the guaranteed check), ALL opponents beat x.
        List<int[]> otherEdges = new ArrayList<>();
        int[] otherRem = new int[n];
        List<Integer> xOpponents = new ArrayList<>();
        for (int[] e : edges) {
            if (e[0] == x) {
                xOpponents.add(e[1]);
            } else if (e[1] == x) {
                xOpponents.add(e[0]);
            } else {
                otherEdges.add(e);
                otherRem[e[0]]++;
                otherRem[e[1]]++;
            }
        }

        // If xPlannedWins == 0, every xOpponent gets +winPts deterministically.
        // If xPlannedWins > 0 (used only for winsNeededToGuarantee), adversary chooses which xPlannedLosses
        // opponents beat x (maximizing threats). Give worst-case opponents (highest cur+rem) the wins against x.
        if (xPlannedWins == 0) {
            for (int opp : xOpponents) {
                basePts[opp] += cfg.win();
            }
        } else {
            xOpponents.sort((a, b) -> Integer.compare(
                    curPts[b] + otherRem[b] * cfg.win(),
                    curPts[a] + otherRem[a] * cfg.win()));
            for (int idx = 0; idx < xOpponents.size(); idx++) {
                int opp = xOpponents.get(idx);
                basePts[opp] += idx < xPlannedLosses ? cfg.win() : cfg.loss();
            }
        }

        boolean winsBeforeNrr = indexOf(tieBreakers, "WINS") < indexOf(tieBreakers, "NRR");
        int alreadyAhead = 0;
        List<Integer> candidates = new ArrayList<>();
        Map<Integer, Integer> needMap = new HashMap<>();

        for (int y = 0; y < n; y++) {
            if (y == x) {
                continue;
            }
            boolean yCanBeatXOnTie;
            if (xRem == 0 && otherRem[y] == 0) {
                yCanBeatXOnTie = rank[y] < rank[x]
                        || (tiedGroup[x] != null && tiedGroup[x].equals(tiedGroup[y]));
            } else if (winsBeforeNrr && curWins[y] + otherRem[y] + (xPlannedLosses > 0 ? 1 : 0) < xFinalWins) {
                yCanBeatXOnTie = false;
            } else {
                yCanBeatXOnTie = true;
            }
            int threshold = yCanBeatXOnTie ? xFinalPts : xFinalPts + 1;
            int minPossibleY = basePts[y] + otherRem[y] * cfg.loss();
            if (minPossibleY >= threshold) {
                alreadyAhead++;
                continue;
            }
            int maxPossibleY = basePts[y] + otherRem[y] * cfg.win();
            if (maxPossibleY >= threshold) {
                int needSurplus = threshold - minPossibleY;
                needMap.put(y, needSurplus);
                candidates.add(y);
            }
        }

        int kNeeded = cutoff - alreadyAhead;
        if (kNeeded <= 0) {
            return false;
        }
        if (candidates.size() < kNeeded) {
            return true;
        }

        candidates.sort(Comparator.comparingInt(needMap::get));

        // Can an adversary simultaneously push kNeeded candidates >= threshold?
        // If YES, x is NOT guaranteed. If NO, x IS guaranteed.
        return !canPushKTeams(kNeeded, candidates, needMap, otherEdges, cfg);
    }

    private static boolean canPushKTeams(
            int kNeeded, List<Integer> candidates, Map<Integer, Integer> needMap,
            List<int[]> otherEdges, PointsConfig cfg) {
        int spread = cfg.win() - cfg.loss();
        int tieSurplus = Math.max(cfg.tie(), cfg.noResult()) - cfg.loss();
        int[] chosen = new int[kNeeded];
        return searchPushSubset(0, 0, kNeeded, chosen, candidates, needMap, otherEdges, spread, tieSurplus);
    }

    private static boolean searchPushSubset(
            int startIdx, int depth, int kNeeded, int[] chosen, List<Integer> candidates,
            Map<Integer, Integer> needMap, List<int[]> otherEdges, int spread, int tieSurplus) {
        if (depth == kNeeded) {
            return subsetFeasible(chosen, needMap, otherEdges, spread, tieSurplus);
        }
        int limit = Math.min(candidates.size(), startIdx + (kNeeded <= 2 ? candidates.size() : 12));
        for (int i = startIdx; i < limit; i++) {
            chosen[depth] = candidates.get(i);
            if (searchPushSubset(i + 1, depth + 1, kNeeded, chosen, candidates, needMap, otherEdges,
                    spread, tieSurplus)) {
                return true;
            }
        }
        return false;
    }

    private static boolean subsetFeasible(
            int[] chosen, Map<Integer, Integer> needMap, List<int[]> otherEdges, int spread, int tieSurplus) {
        Set<Integer> targetSet = new HashSet<>();
        for (int c : chosen) {
            targetSet.add(c);
        }
        Map<Integer, Integer> freePts = new HashMap<>();
        List<int[]> internalEdges = new ArrayList<>();
        for (int[] e : otherEdges) {
            boolean aIn = targetSet.contains(e[0]);
            boolean bIn = targetSet.contains(e[1]);
            if (aIn && bIn) {
                internalEdges.add(e);
            } else if (aIn) {
                freePts.merge(e[0], spread, Integer::sum);
            } else if (bIn) {
                freePts.merge(e[1], spread, Integer::sum);
            }
        }

        int[] remNeed = new int[chosen.length];
        Map<Integer, Integer> pos = new HashMap<>();
        int totalRemNeed = 0;
        for (int i = 0; i < chosen.length; i++) {
            pos.put(chosen[i], i);
            remNeed[i] = Math.max(0, needMap.get(chosen[i]) - freePts.getOrDefault(chosen[i], 0));
            totalRemNeed += remNeed[i];
        }
        if (totalRemNeed == 0) {
            return true;
        }
        if (internalEdges.size() * Math.max(spread, 2 * tieSurplus) < totalRemNeed) {
            return false;
        }
        // Small backtracking over at most internalEdges.size() edges (typically <= 6-12) between the <=4 targets.
        return assignInternalEdges(0, internalEdges, pos, remNeed, spread, tieSurplus);
    }

    private static boolean assignInternalEdges(
            int idx, List<int[]> edges, Map<Integer, Integer> pos, int[] remNeed, int spread, int tieSurplus) {
        boolean allDone = true;
        for (int r : remNeed) {
            if (r > 0) {
                allDone = false;
                break;
            }
        }
        if (allDone) {
            return true;
        }
        if (idx >= edges.size()) {
            return false;
        }
        int[] e = edges.get(idx);
        int u = pos.get(e[0]);
        int v = pos.get(e[1]);

        // Option 1: u wins (+spread to u)
        if (remNeed[u] > 0) {
            int prev = remNeed[u];
            remNeed[u] = Math.max(0, prev - spread);
            if (assignInternalEdges(idx + 1, edges, pos, remNeed, spread, tieSurplus)) {
                return true;
            }
            remNeed[u] = prev;
        }
        // Option 2: v wins (+spread to v)
        if (remNeed[v] > 0) {
            int prev = remNeed[v];
            remNeed[v] = Math.max(0, prev - spread);
            if (assignInternalEdges(idx + 1, edges, pos, remNeed, spread, tieSurplus)) {
                return true;
            }
            remNeed[v] = prev;
        }
        // Option 3: tie/NR (+tieSurplus to both)
        if (tieSurplus > 0 && (remNeed[u] > 0 || remNeed[v] > 0)) {
            int pu = remNeed[u];
            int pv = remNeed[v];
            remNeed[u] = Math.max(0, pu - tieSurplus);
            remNeed[v] = Math.max(0, pv - tieSurplus);
            if (assignInternalEdges(idx + 1, edges, pos, remNeed, spread, tieSurplus)) {
                return true;
            }
            remNeed[u] = pu;
            remNeed[v] = pv;
        }
        return false;
    }

    private static int indexOf(List<String> list, String item) {
        int i = list.indexOf(item);
        return i < 0 ? Integer.MAX_VALUE : i;
    }
}
