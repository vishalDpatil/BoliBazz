package com.bolibazz.standings.rules;

import com.bolibazz.standings.rules.QualificationOutlookEngine.OutlookStatus;
import com.bolibazz.standings.rules.QualificationOutlookEngine.RemainingMatch;
import com.bolibazz.standings.rules.StandingsEngine.PointsConfig;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Exact exponential enumeration for small test leagues (E-52 cross-check). */
final class QualificationOutlookBruteForce {

    private QualificationOutlookBruteForce() {
    }

    static Map<UUID, OutlookStatus> statuses(
            int cutoff, PointsConfig cfg, List<TeamStandingsRow> currentRows, List<RemainingMatch> remaining) {
        int n = currentRows.size();
        int[] basePts = new int[n];
        Map<UUID, Integer> idx = new HashMap<>();
        for (int i = 0; i < n; i++) {
            idx.put(currentRows.get(i).teamId(), i);
            basePts[i] = currentRows.get(i).points();
        }
        int m = remaining.size();
        boolean[] canIn = new boolean[n];
        boolean[] canOut = new boolean[n];
        enumerate(0, m, remaining, idx, basePts, cfg, cutoff, canIn, canOut);

        Map<UUID, OutlookStatus> res = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            OutlookStatus st;
            if (!canIn[i]) {
                st = OutlookStatus.ELIMINATED;
            } else if (!canOut[i]) {
                st = OutlookStatus.QUALIFIED;
            } else {
                st = OutlookStatus.IN_CONTENTION;
            }
            res.put(currentRows.get(i).teamId(), st);
        }
        return res;
    }

    private static void enumerate(
            int k, int m, List<RemainingMatch> remaining, Map<UUID, Integer> idx,
            int[] pts, PointsConfig cfg, int cutoff, boolean[] canIn, boolean[] canOut) {
        if (k == m) {
            for (int i = 0; i < pts.length; i++) {
                int strictlyAhead = 0;
                int tied = 0;
                for (int j = 0; j < pts.length; j++) {
                    if (j == i) {
                        continue;
                    }
                    if (pts[j] > pts[i]) {
                        strictlyAhead++;
                    } else if (pts[j] == pts[i]) {
                        tied++;
                    }
                }
                if (strictlyAhead < cutoff) {
                    canIn[i] = true;
                }
                if (strictlyAhead + tied >= cutoff) {
                    canOut[i] = true;
                }
            }
            return;
        }
        RemainingMatch rm = remaining.get(k);
        int a = idx.get(rm.teamAId());
        int b = idx.get(rm.teamBId());
        pts[a] += cfg.win();
        pts[b] += cfg.loss();
        enumerate(k + 1, m, remaining, idx, pts, cfg, cutoff, canIn, canOut);
        pts[a] -= cfg.win();
        pts[b] -= cfg.loss();

        pts[b] += cfg.win();
        pts[a] += cfg.loss();
        enumerate(k + 1, m, remaining, idx, pts, cfg, cutoff, canIn, canOut);
        pts[b] -= cfg.win();
        pts[a] -= cfg.loss();

        int t = Math.max(cfg.tie(), cfg.noResult());
        pts[a] += t;
        pts[b] += t;
        enumerate(k + 1, m, remaining, idx, pts, cfg, cutoff, canIn, canOut);
        pts[a] -= t;
        pts[b] -= t;
    }
}
