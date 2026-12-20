package com.bolibazz.auction.rules;

import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import java.util.List;
import java.util.random.RandomGenerator;

/** BR-RND-01: random set draw, then random player draw within the set. */
public final class AuctionDraw {

    private AuctionDraw() {
    }

    public static Role nextSet(List<Role> remainingRolesWithPlayers, RandomGenerator rng) {
        return remainingRolesWithPlayers.get(rng.nextInt(remainingRolesWithPlayers.size()));
    }

    public static Remaining nextPlayer(List<Remaining> playersInSet, RandomGenerator rng) {
        return playersInSet.get(rng.nextInt(playersInSet.size()));
    }
}
