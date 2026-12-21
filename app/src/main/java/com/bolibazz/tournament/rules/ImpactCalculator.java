package com.bolibazz.tournament.rules;

import com.bolibazz.tournament.rules.Rules.BowlingPatternType;
import com.bolibazz.tournament.rules.Rules.Format;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Collection;

/** Pure calculation of the impact numbers (LLD §5.3). Shared by preview and save, so both always agree. */
public final class ImpactCalculator {

    private ImpactCalculator() {
    }

    public static Impact calculate(Rules r) {
        return calculate(r, List.of());
    }

    /**
     * Calculates setup impact with the optional price-group prices included.
     * A group price replaces the default base price, so the cheapest possible
     * full squad uses the lowest configured price across the default and groups.
     */
    public static Impact calculate(Rules r, Collection<Integer> groupPrices) {
        Integer teams = r.teamCount();
        Integer squad = r.squadSize();
        Integer pool = (teams != null && squad != null) ? teams * squad : null;

        Impact.RolePool rolePool = null;
        if (teams != null && allPresent(r.batMin(), r.batMax(), r.bowlMin(), r.bowlMax(), r.arMin(), r.arMax())) {
            rolePool = new Impact.RolePool(
                    new Impact.Range(teams * r.batMin(), teams * r.batMax()),
                    new Impact.Range(teams * r.bowlMin(), teams * r.bowlMax()),
                    new Impact.Range(teams * r.arMin(), teams * r.arMax()));
        }

        Integer leagueMatches = null;
        Integer leagueRounds = null;
        Integer playoffMatches = null;
        Integer knockoutMatches = null;
        Integer knockoutRounds = null;
        Integer total = null;
        if (teams != null && r.format() != null) {
            if (r.format() == Format.KNOCKOUT) {
                knockoutMatches = teams - 1;
                knockoutRounds = knockoutRounds(teams);
                total = knockoutMatches;
            } else {
                boolean dbl = r.roundRobin() == Rules.RoundRobin.DOUBLE;
                int single = teams * (teams - 1) / 2;
                int singleRounds = teams % 2 == 0 ? teams - 1 : teams; // odd count: one bye per round
                leagueMatches = dbl ? single * 2 : single;
                leagueRounds = dbl ? singleRounds * 2 : singleRounds;
                total = leagueMatches;
                if (r.format() == Format.LEAGUE_PLAYOFFS && r.playoffFormat() != null) {
                    playoffMatches = switch (r.playoffFormat()) {
                        case TOP4 -> 3;
                        case IPL -> 4;
                        case TOP2 -> 1;
                    };
                    total = leagueMatches + playoffMatches;
                }
            }
        }

        Long auctionPoints = (teams != null && r.purse() != null) ? (long) teams * r.purse() : null;
        Integer cheapestPrice = r.basePrice();
        if (cheapestPrice != null && groupPrices != null) {
            Integer defaultPrice = cheapestPrice;
            cheapestPrice = groupPrices.stream()
                    .filter(Objects::nonNull)
                    .min(Integer::compareTo)
                    .map(price -> Math.min(price, defaultPrice))
                    .orElse(defaultPrice);
        }
        Long minimumSpend = (pool != null && cheapestPrice != null) ? (long) pool * cheapestPrice : null;
        Long topupPerTeam = (r.topupMax() != null && r.topupPoints() != null) ? (long) r.topupMax() * r.topupPoints() : null;

        return new Impact(pool, rolePool, leagueMatches, leagueRounds, playoffMatches, knockoutMatches, knockoutRounds,
                total, auctionPoints, minimumSpend, topupPerTeam, bowlersNeeded(r));
    }

    /** Bowlers needed per innings: one per over (fresh bowler every over) or one per pattern entry. */
    public static Integer bowlersNeeded(Rules r) {
        if (r.bowlingPatternType() == BowlingPatternType.CUSTOM) {
            return r.bowlingPattern() == null ? null : r.bowlingPattern().size();
        }
        return r.bowlingPatternType() == BowlingPatternType.FRESH_EVERY_OVER ? r.oversPerSide() : null;
    }

    /** Rounds by halving; an odd count gives one bye in that round. 6 teams: 6 -> 3 -> 2 -> 1 = 3 rounds. */
    static int knockoutRounds(int teams) {
        int rounds = 0;
        int remaining = teams;
        while (remaining > 1) {
            remaining = (remaining + 1) / 2;
            rounds++;
        }
        return rounds;
    }

    /** Values that differ between the saved and the draft settings, e.g. requiredPool: [48, 64]. */
    public static Map<String, List<Object>> changes(Impact saved, Impact draft) {
        Map<String, List<Object>> out = new LinkedHashMap<>();
        diff(out, "requiredPool", saved.requiredPool(), draft.requiredPool());
        diff(out, "leagueMatches", saved.leagueMatches(), draft.leagueMatches());
        diff(out, "leagueRounds", saved.leagueRounds(), draft.leagueRounds());
        diff(out, "playoffMatches", saved.playoffMatches(), draft.playoffMatches());
        diff(out, "knockoutMatches", saved.knockoutMatches(), draft.knockoutMatches());
        diff(out, "knockoutRounds", saved.knockoutRounds(), draft.knockoutRounds());
        diff(out, "totalMatches", saved.totalMatches(), draft.totalMatches());
        diff(out, "auctionPoints", saved.auctionPoints(), draft.auctionPoints());
        diff(out, "minimumSpend", saved.minimumSpend(), draft.minimumSpend());
        diff(out, "maxTopupPointsPerTeam", saved.maxTopupPointsPerTeam(), draft.maxTopupPointsPerTeam());
        diff(out, "bowlersNeeded", saved.bowlersNeeded(), draft.bowlersNeeded());
        return out;
    }

    private static void diff(Map<String, List<Object>> out, String key, Object before, Object after) {
        if (!Objects.equals(before, after)) {
            out.put(key, java.util.Arrays.asList(before, after));
        }
    }

    private static boolean allPresent(Object... values) {
        for (Object v : values) {
            if (v == null) {
                return false;
            }
        }
        return true;
    }
}
