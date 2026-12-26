package com.bolibazz.scoring.rules;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Correction impact classification and recalculation (BR-COR-03/03a, C-70, C-71, LLD v0.2 §B.4). Both methods
 * fold over deliveries in sequence order (the real ordering, including illegal balls) - the same fold the live
 * screen's preview and the correction's save path both call (AGENTS rule 4).
 */
public final class CorrectionImpact {

    private CorrectionImpact() {
    }

    /**
     * NO_DOWNSTREAM_EFFECT: only this ball's own figures changed. INNINGS_RESTORED: the innings wasn't really
     * over yet (C-71) - the organizer must also decide the separate void-approval prompt (C-70) before later
     * balls of a second innings already in progress resume. LATER_BALLS_NOW_INVALID: the innings now ends
     * earlier, so later recorded balls fall outside it. BOWLER_NOW_ILLEGAL: a later over's bowler now breaks
     * the no-consecutive-overs rule.
     */
    public enum Classification {
        NO_DOWNSTREAM_EFFECT,
        INNINGS_RESTORED,
        LATER_BALLS_NOW_INVALID,
        BOWLER_NOW_ILLEGAL
    }

    public static Classification classify(
            List<Ball> original, Ball corrected, int oversLimit, Integer target, int lineupSize,
            boolean lastBatterPlaysAlone) {
        List<Ball> originalSorted = sortedBySequence(original);
        List<Ball> correctedList = replace(originalSorted, corrected);

        int originalEndIdx = firstInningsOverIndex(originalSorted, oversLimit, target, lineupSize, lastBatterPlaysAlone);
        int correctedEndIdx = firstInningsOverIndex(correctedList, oversLimit, target, lineupSize, lastBatterPlaysAlone);

        if (originalEndIdx != -1 && (correctedEndIdx == -1 || correctedEndIdx > originalEndIdx)) {
            return Classification.INNINGS_RESTORED;
        }

        // Any over boundary at or after the corrected ball's over that now repeats the previous over's bowler
        // is illegal (BR-MAT-04). Boundaries entirely before the correction were already valid and untouched.
        UUID prevOverBowler = null;
        int prevOver = -1;
        for (Ball b : correctedList) {
            if (b.voided()) {
                continue;
            }
            if (b.overNumber() != prevOver) {
                if (prevOverBowler != null && prevOverBowler.equals(b.bowlerId()) && b.overNumber() >= corrected.overNumber()) {
                    return Classification.BOWLER_NOW_ILLEGAL;
                }
                prevOver = b.overNumber();
                prevOverBowler = b.bowlerId();
            }
        }

        int lastActiveIdx = -1;
        for (int i = correctedList.size() - 1; i >= 0; i--) {
            if (!correctedList.get(i).voided()) {
                lastActiveIdx = i;
                break;
            }
        }
        if (correctedEndIdx != -1 && correctedEndIdx < lastActiveIdx
                && (originalEndIdx == -1 || correctedEndIdx < originalEndIdx)) {
            return Classification.LATER_BALLS_NOW_INVALID;
        }

        return Classification.NO_DOWNSTREAM_EFFECT;
    }

    public static MatchFigures recalculate(List<Ball> deliveries) {
        List<Ball> sorted = sortedBySequence(deliveries);
        int runs = 0;
        int wickets = 0;
        int legalBalls = 0;
        boolean freeHitPending = false;
        Map<UUID, MatchFigures.BatterFigures> batters = new HashMap<>();
        Map<UUID, MatchFigures.BowlerFigures> bowlers = new HashMap<>();

        for (Ball b : sorted) {
            if (b.voided()) {
                continue;
            }
            runs += b.totalRuns();
            if (b.legal()) {
                legalBalls++;
            }
            boolean wicket = b.isWicket();
            if (wicket) {
                wickets++;
            }
            boolean ballFaced = b.control() != Control.WIDE && b.control() != Control.RETIRED_HURT;
            MatchFigures.BatterFigures bf = batters.getOrDefault(b.strikerId(), new MatchFigures.BatterFigures(0, 0));
            batters.put(b.strikerId(), new MatchFigures.BatterFigures(
                    bf.runs() + b.runsBatter(), bf.ballsFaced() + (ballFaced ? 1 : 0)));

            boolean wicketToBowler = wicket && !"RUN_OUT".equals(b.dismissalType());
            MatchFigures.BowlerFigures bowf = bowlers.getOrDefault(
                    b.bowlerId(), new MatchFigures.BowlerFigures(0, 0, 0, 0));
            bowlers.put(b.bowlerId(), new MatchFigures.BowlerFigures(
                    bowf.legalBalls() + (b.legal() ? 1 : 0),
                    bowf.runsConceded() + b.totalRuns(),
                    bowf.wickets() + (wicketToBowler ? 1 : 0),
                    bowf.dots() + (b.control() == Control.DOT ? 1 : 0)));

            freeHitPending = switch (b.control()) {
                case NO_BALL -> true;
                case WIDE, RETIRED_HURT -> freeHitPending;
                default -> false;
            };
        }
        return new MatchFigures(runs, wickets, legalBalls, batters, bowlers, freeHitPending);
    }

    private static List<Ball> sortedBySequence(List<Ball> balls) {
        List<Ball> copy = new ArrayList<>(balls);
        copy.sort(Comparator.comparingInt(Ball::sequence));
        return copy;
    }

    private static List<Ball> replace(List<Ball> balls, Ball replacement) {
        List<Ball> copy = new ArrayList<>(balls.size());
        for (Ball b : balls) {
            copy.add(b.id().equals(replacement.id()) ? replacement : b);
        }
        return copy;
    }

    private static int firstInningsOverIndex(
            List<Ball> sorted, int oversLimit, Integer target, int lineupSize, boolean lastBatterPlaysAlone) {
        for (int i = 0; i < sorted.size(); i++) {
            List<Ball> prefix = sorted.subList(0, i + 1);
            if (InningsCompletion.isInningsOver(prefix, oversLimit, target, lineupSize, lastBatterPlaysAlone)) {
                return i;
            }
        }
        return -1;
    }
}
