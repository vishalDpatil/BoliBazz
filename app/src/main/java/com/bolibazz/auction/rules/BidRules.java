package com.bolibazz.auction.rules;

import com.bolibazz.auction.rules.AuctionState.RolePrice;
import com.bolibazz.auction.rules.AuctionState.TeamState;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.shared.Violation;
import java.util.Map;
import java.util.Optional;

/** BR-AUC-02,03,04: per-bid local checks (LLD Â§B.3). Each returns the first violation, if any. */
public final class BidRules {

    private BidRules() {
    }

    /** BR-AUC-02/03 (AC-AUC-01/02/03): the opening price, then highest bid plus the minimum increment. */
    public static Optional<Violation> minimum(int amount, int openingPrice, Integer currentHighestOrNull, int increment) {
        int next = currentHighestOrNull == null ? openingPrice : currentHighestOrNull + increment;
        if (amount < next) {
            return Optional.of(new Violation("amount", "BID_BELOW_MINIMUM", "Next valid bid is " + next + ".",
                    Map.of("next", next)));
        }
        return Optional.empty();
    }

    /** BR-AUC-04 (AC-AUC-05): squad places, then role maximum, then purse, in that order. */
    public static Optional<Violation> teamFit(TeamState team, Role role, int amount, Limits limits) {
        return teamFitInternal(team, role, null, amount, limits);
    }

    /** BR-AUC-04 / C-78: squad places, role maximum, (role, basePrice) uniqueness, then purse. */
    public static Optional<Violation> teamFit(TeamState team, Role role, int basePrice, int amount, Limits limits) {
        return teamFitInternal(team, role, basePrice, amount, limits);
    }

    private static Optional<Violation> teamFitInternal(TeamState team, Role role, Integer basePrice, int amount, Limits limits) {
        int placesLeft = limits.squadSize() - team.counts().total();
        if (placesLeft == 0) {
            return Optional.of(new Violation("teamId", "TEAM_FULL",
                    team.name() + " squad is full (" + limits.squadSize() + " of " + limits.squadSize() + ").",
                    Map.of("squadSize", limits.squadSize())));
        }
        int roleCount = team.counts().of(role);
        int roleMax = limits.of(role).max();
        if (roleCount >= roleMax) {
            return Optional.of(new Violation("teamId", "ROLE_MAXIMUM",
                    team.name() + " already have " + roleCount + " " + plural(role) + " (maximum " + roleMax + ").",
                    Map.of("role", role.name(), "count", roleCount, "max", roleMax)));
        }
        if (basePrice != null && team.ownedCategories().contains(new RolePrice(role, basePrice))) {
            return Optional.of(new Violation("teamId", "CATEGORY_PRICE_TAKEN",
                    team.name() + " already bought a " + singular(role) + " at base price ₹" + basePrice + ".",
                    Map.of("role", role.name(), "basePrice", basePrice)));
        }
        if (amount > team.pointsLeft()) {
            return Optional.of(new Violation("amount", "PURSE_EXCEEDED",
                    team.name() + " have only " + team.pointsLeft() + " points.", Map.of("pointsLeft", team.pointsLeft())));
        }
        return Optional.empty();
    }

    private static String singular(Role role) {
        return switch (role) {
            case BATSMAN -> "Batsman";
            case BOWLER -> "Bowler";
            case ALL_ROUNDER -> "All-rounder";
            case FIELDER -> "Fielder";
        };
    }

    private static String plural(Role role) {
        return switch (role) {
            case BATSMAN -> "Batsmen";
            case BOWLER -> "Bowlers";
            case ALL_ROUNDER -> "All-rounders";
            case FIELDER -> "Fielders";
        };
    }
}
