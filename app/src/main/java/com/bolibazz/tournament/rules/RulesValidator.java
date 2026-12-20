package com.bolibazz.tournament.rules;

import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.rules.Rules.BowlingPatternType;
import com.bolibazz.tournament.rules.Rules.Format;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Blocking rules V-01 to V-09 and warnings W-01, W-05 (LLD §5). Pure Java, so the preview and the save
 * enforce exactly the same thing. V-10 (locks) and V-11 (team names) are checked by the service.
 */
public final class RulesValidator {

    public static final int MIN_TEAMS = 2;
    public static final int MAX_TEAMS = 32;
    public static final int MIN_SQUAD = 2;
    public static final int MAX_SQUAD = 25;
    public static final int MIN_OVERS = 1;
    public static final int MAX_OVERS = 50;
    /** Sanity ceiling for virtual points and rupee amounts, so totals can never overflow. */
    public static final int MAX_AMOUNT = 100_000_000;

    private static final Set<String> MIDDLE_TIE_BREAKERS = Set.of("WINS", "NRR", "HEAD_TO_HEAD");

    public record Result(List<Violation> violations, List<Violation> warnings) {
        public boolean valid() {
            return violations.isEmpty();
        }
    }

    private RulesValidator() {
    }

    public static Result validate(Rules r) {
        return validate(r, Map.of());
    }

    /** @param groupPrices optional price groups, name to price (BR-SET-04); they change the cheapest way to fill a squad. */
    public static Result validate(Rules r, Map<String, Integer> groupPrices) {
        List<Violation> v = new ArrayList<>();
        List<Violation> w = new ArrayList<>();
        if (!required(r, v)) {
            return new Result(Collections.unmodifiableList(v), List.of());
        }
        teams(r, v);
        squadAndMatch(r, v);
        roles(r, v);
        money(r, groupPrices, v, w);
        topups(r, v);
        bowling(r, v, w);
        league(r, v);
        if (r.registrationFeeInr() < 0 || r.registrationFeeInr() > MAX_AMOUNT) {
            v.add(Violation.of("registrationFeeInr", "FEE_INVALID", "The registration fee can't be negative."));
        }
        if (r.mvpPointsRun() < 0 || r.mvpPointsWicket() < 0 || r.mvpPointsDot() < 0
                || r.mvpPointsRun() > 100 || r.mvpPointsWicket() > 100 || r.mvpPointsDot() > 100) {
            v.add(Violation.of("mvpPointsRun", "MVP_POINTS_INVALID", "MVP points must be whole numbers from 0 to 100."));
        }
        if (r.outlookThresholdPct() < 1 || r.outlookThresholdPct() > 100) {
            v.add(Violation.of("outlookThresholdPct", "OUTLOOK_THRESHOLD_INVALID",
                    "The qualification outlook threshold must be from 1% to 100%."));
        }
        int pool = r.teamCount() * r.squadSize();
        if (r.teamCount() > 16 || pool > 300) {
            Impact impact = ImpactCalculator.calculate(r);
            String matches = impact.totalMatches() == null ? "" : " and " + fmt(impact.totalMatches()) + " matches";
            w.add(Violation.of("teamCount", "LARGE_TOURNAMENT", "Big tournament: " + r.teamCount() + " × "
                    + r.squadSize() + " = " + fmt(pool) + " players" + matches + ". Check you have enough match days."));
        }
        return new Result(Collections.unmodifiableList(v), Collections.unmodifiableList(w));
    }

    private static boolean required(Rules r, List<Violation> v) {
        Object[][] fields = {
                {"format", r.format()}, {"teamCount", r.teamCount()}, {"squadSize", r.squadSize()},
                {"playingSide", r.playingSide()}, {"batMin", r.batMin()}, {"batMax", r.batMax()},
                {"bowlMin", r.bowlMin()}, {"bowlMax", r.bowlMax()}, {"arMin", r.arMin()}, {"arMax", r.arMax()},
                {"purse", r.purse()}, {"basePrice", r.basePrice()}, {"minIncrement", r.minIncrement()},
                {"topupFeeInr", r.topupFeeInr()}, {"topupPoints", r.topupPoints()}, {"topupMax", r.topupMax()},
                {"oversPerSide", r.oversPerSide()}, {"bowlingPatternType", r.bowlingPatternType()},
                {"lastBatterPlaysAlone", r.lastBatterPlaysAlone()}, {"soloRunCounting", r.soloRunCounting()},
                {"freeHit", r.freeHit()}, {"tiePolicy", r.tiePolicy()}, {"pointsWin", r.pointsWin()},
                {"pointsTie", r.pointsTie()}, {"pointsNoResult", r.pointsNoResult()}, {"pointsLoss", r.pointsLoss()},
                {"tieBreakers", r.tieBreakers()}, {"roundRobin", r.roundRobin()}, {"playoffFormat", r.playoffFormat()},
                {"registrationFeeInr", r.registrationFeeInr()}, {"refundBeforeAuction", r.refundBeforeAuction()},
                {"refundAfterAuctionStart", r.refundAfterAuctionStart()},
                {"refundReleasedUnapproved", r.refundReleasedUnapproved()}, {"photoRequired", r.photoRequired()},
                {"mvpPointsRun", r.mvpPointsRun()}, {"mvpPointsWicket", r.mvpPointsWicket()},
                {"mvpPointsDot", r.mvpPointsDot()}, {"outlookThresholdPct", r.outlookThresholdPct()}};
        for (Object[] f : fields) {
            if (f[1] == null) {
                v.add(Violation.of((String) f[0], "REQUIRED", "This setting is required."));
            }
        }
        return v.isEmpty();
    }

    // V-01
    private static void teams(Rules r, List<Violation> v) {
        int n = r.teamCount();
        if (n < MIN_TEAMS || n > MAX_TEAMS) {
            v.add(new Violation("teamCount", "TEAM_COUNT_OUT_OF_RANGE",
                    "Choose between " + MIN_TEAMS + " and " + MAX_TEAMS + " teams.", Map.of("min", MIN_TEAMS, "max", MAX_TEAMS)));
            return;
        }
        int needed;
        String what;
        if (r.format() == Format.KNOCKOUT) {
            needed = 2;
            what = "A knockout needs";
        } else if (r.format() == Format.LEAGUE) {
            needed = 3;
            what = "A league needs";
        } else {
            switch (r.playoffFormat()) {
                case TOP2 -> { needed = 3; what = "A league with a Top-2 final needs"; }
                case IPL -> { needed = 4; what = "IPL-style playoffs need"; }
                default -> { needed = 4; what = "Top-4 semi-finals need"; }
            }
        }
        if (n < needed) {
            v.add(new Violation("teamCount", "TOO_FEW_TEAMS_FOR_FORMAT",
                    what + " at least " + needed + " teams; you have " + n + ".", Map.of("min", needed)));
        }
    }

    // V-02
    private static void squadAndMatch(Rules r, List<Violation> v) {
        if (r.squadSize() < MIN_SQUAD || r.squadSize() > MAX_SQUAD) {
            v.add(Violation.of("squadSize", "SQUAD_SIZE_OUT_OF_RANGE",
                    "Squad size must be between " + MIN_SQUAD + " and " + MAX_SQUAD + " players."));
        }
        if (r.playingSide() < 2) {
            v.add(Violation.of("playingSide", "PLAYING_SIDE_TOO_SMALL", "Playing side must be at least 2."));
        } else if (r.playingSide() > r.squadSize()) {
            v.add(Violation.of("playingSide", "PLAYING_SIDE_TOO_LARGE",
                    "Playing side can't be more than the squad size of " + r.squadSize() + "."));
        }
        if (r.oversPerSide() < MIN_OVERS || r.oversPerSide() > MAX_OVERS) {
            v.add(Violation.of("oversPerSide", "OVERS_OUT_OF_RANGE",
                    "Overs per side must be between " + MIN_OVERS + " and " + MAX_OVERS + "."));
        }
    }

    // V-03
    private static void roles(Rules r, List<Violation> v) {
        boolean ok = role(v, "bat", "Batsman", r.batMin(), r.batMax())
                & role(v, "bowl", "Bowler", r.bowlMin(), r.bowlMax())
                & role(v, "ar", "All-rounder", r.arMin(), r.arMax());
        if (!ok) {
            return;
        }
        int sumMin = r.batMin() + r.bowlMin() + r.arMin();
        int sumMax = r.batMax() + r.bowlMax() + r.arMax();
        if (sumMax < r.squadSize()) {
            v.add(new Violation("batMax", "ROLE_MAXIMUMS_TOO_LOW", "Role maximums add up to " + sumMax
                    + ", less than the squad size of " + r.squadSize() + ".", Map.of("sum", sumMax, "squadSize", r.squadSize())));
        }
        if (sumMin > r.squadSize()) {
            v.add(new Violation("batMin", "ROLE_MINIMUMS_TOO_HIGH", "Role minimums add up to " + sumMin
                    + ", more than the squad size of " + r.squadSize() + ".", Map.of("sum", sumMin, "squadSize", r.squadSize())));
        }
    }

    private static boolean role(List<Violation> v, String prefix, String label, int min, int max) {
        if (min < 0) {
            v.add(Violation.of(prefix + "Min", "ROLE_MIN_NEGATIVE", label + " minimum can't be negative."));
            return false;
        }
        if (max < min) {
            v.add(Violation.of(prefix + "Max", "ROLE_MAX_BELOW_MIN",
                    label + " maximum (" + max + ") can't be less than the minimum (" + min + ")."));
            return false;
        }
        return true;
    }

    // V-04
    private static void money(Rules r, Map<String, Integer> groups, List<Violation> v, List<Violation> w) {
        boolean ok = positive(v, "purse", "Purse", r.purse())
                & positive(v, "basePrice", "Base price", r.basePrice())
                & positive(v, "minIncrement", "Minimum bid increment", r.minIncrement());
        if (!ok) {
            return;
        }
        // Players not in a group use the base price, so the cheapest squad uses the lowest of all of them.
        int lowest = groups.values().stream().reduce(r.basePrice(), Math::min);
        long needed = (long) r.squadSize() * lowest;
        if (r.purse() < needed) {
            v.add(new Violation("purse", "PURSE_TOO_SMALL", "Each team needs at least " + r.squadSize() + " × "
                    + fmt(lowest) + " = " + fmt(needed) + " points to fill its squad, but the purse is "
                    + fmt(r.purse()) + ".", Map.of("needed", needed)));
            return;
        }
        groups.entrySet().stream().max(Map.Entry.comparingByValue())
                .filter(top -> (long) r.squadSize() * top.getValue() > r.purse())
                .ifPresent(top -> w.add(Violation.of("purse", "PURSE_BELOW_TOP_GROUP", "If a team buys only "
                        + top.getKey() + " players at " + fmt(top.getValue()) + ", it can't fill its squad.")));
    }

    private static boolean positive(List<Violation> v, String field, String label, int value) {
        if (value <= 0) {
            v.add(Violation.of(field, "MUST_BE_POSITIVE", label + " must be more than 0."));
            return false;
        }
        if (value > MAX_AMOUNT) {
            v.add(Violation.of(field, "TOO_LARGE", label + " can't be more than " + fmt(MAX_AMOUNT) + "."));
            return false;
        }
        return true;
    }

    // V-05
    private static void topups(Rules r, List<Violation> v) {
        if (r.topupMax() < 0 || r.topupMax() > 100) {
            v.add(Violation.of("topupMax", "TOPUP_MAX_INVALID", "Maximum top-ups must be from 0 to 100 (0 turns them off)."));
            return;
        }
        if (r.topupFeeInr() < 0 || r.topupFeeInr() > MAX_AMOUNT) {
            v.add(Violation.of("topupFeeInr", "TOPUP_FEE_INVALID", "The top-up fee can't be negative."));
        }
        if (r.topupPoints() < 0 || r.topupPoints() > MAX_AMOUNT) {
            v.add(Violation.of("topupPoints", "TOPUP_POINTS_INVALID", "Top-up points can't be negative."));
        } else if (r.topupMax() > 0 && r.topupPoints() == 0) {
            v.add(Violation.of("topupPoints", "TOPUP_POINTS_REQUIRED", "Top-up points must be more than 0 when top-ups are on."));
        }
    }

    // V-06, V-07, W-01
    private static void bowling(Rules r, List<Violation> v, List<Violation> w) {
        int overs = r.oversPerSide();
        if (overs < MIN_OVERS || overs > MAX_OVERS) {
            return; // already reported
        }
        int bowlersNeeded;
        if (r.bowlingPatternType() == BowlingPatternType.CUSTOM) {
            List<Integer> p = r.bowlingPattern();
            if (p == null || p.isEmpty()) {
                v.add(Violation.of("bowlingPattern", "PATTERN_REQUIRED", "Enter the custom bowling pattern, for example 2–1–1."));
                return;
            }
            if (p.stream().anyMatch(x -> x == null || x < 1)) {
                v.add(Violation.of("bowlingPattern", "PATTERN_INVALID", "Each bowler in the pattern must bowl at least 1 over."));
                return;
            }
            String shown = p.stream().map(String::valueOf).collect(Collectors.joining("–"));
            int sum = p.stream().mapToInt(Integer::intValue).sum();
            if (sum != overs) {
                v.add(Violation.of("bowlingPattern", "PATTERN_SUM_MISMATCH",
                        "Pattern " + shown + " adds up to " + sum + " overs, but each side bowls " + overs + "."));
                return;
            }
            int largest = Collections.max(p);
            if (largest > (overs - largest) + 1) {
                v.add(Violation.of("bowlingPattern", "PATTERN_FORCES_CONSECUTIVE_OVERS", "Pattern " + shown
                        + " can't be bowled in " + overs + " overs without someone bowling consecutive overs."));
                return;
            }
            bowlersNeeded = p.size();
        } else {
            bowlersNeeded = overs;
        }
        if (r.playingSide() >= 2 && r.playingSide() <= r.squadSize()) {
            if (r.playingSide() < bowlersNeeded) {
                String what = r.bowlingPatternType() == BowlingPatternType.CUSTOM
                        ? "This bowling pattern" : "Fresh bowler every over";
                v.add(Violation.of("playingSide", "NOT_ENOUGH_BOWLERS", what + " needs " + bowlersNeeded
                        + " bowlers; the playing side is " + r.playingSide() + "."));
            } else if (r.playingSide() - 1 < bowlersNeeded) {
                w.add(Violation.of("playingSide", "SHORT_SIDE_CANNOT_BOWL",
                        "A team playing one short couldn't complete the bowling pattern."));
            }
        }
    }

    // V-08
    private static void league(Rules r, List<Violation> v) {
        int[] pts = {r.pointsWin(), r.pointsTie(), r.pointsNoResult(), r.pointsLoss()};
        for (int p : pts) {
            if (p < 0 || p > 10) {
                v.add(Violation.of("pointsWin", "POINTS_OUT_OF_RANGE", "Points must be whole numbers from 0 to 10."));
                return;
            }
        }
        if (r.pointsWin() <= r.pointsLoss()) {
            v.add(Violation.of("pointsWin", "WIN_NOT_ABOVE_LOSS", "A win must be worth more points than a loss."));
        }
        List<String> tb = r.tieBreakers();
        if (tb.isEmpty() || !"POINTS".equals(tb.get(0))) {
            v.add(Violation.of("tieBreakers", "POINTS_NOT_FIRST", "Points must always be the first tie-breaker."));
            return;
        }
        if (!"DRAW".equals(tb.get(tb.size() - 1))) {
            v.add(Violation.of("tieBreakers", "DRAW_NOT_LAST", "The recorded draw must always be the last tie-breaker."));
            return;
        }
        List<String> middle = tb.subList(1, tb.size() - 1);
        if (middle.size() != 3 || !new HashSet<>(middle).equals(MIDDLE_TIE_BREAKERS)) {
            v.add(Violation.of("tieBreakers", "TIE_BREAKERS_INVALID",
                    "Between Points and the draw, list Wins, Net run rate and Head-to-head once each, in any order."));
        }
    }

    static String fmt(long n) {
        return NumberFormat.getIntegerInstance(Locale.ENGLISH).format(n);
    }
}
