package com.bolibazz.auction.rules;

import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A snapshot of the auction the service builds from the database (LLD Â§B.3). Pure data, reusing
 * {@code PoolFeasibilityChecker}'s {@code Role}, {@code RoleCounts} and {@code Limits} unchanged.
 */
public record AuctionState(Limits limits, List<TeamState> teams, List<Remaining> remaining) {

    /** A (skill category, base price) combination — C-78: each team may hold at most one active player per pair. */
    public record RolePrice(Role role, int basePrice) {
    }

    /** Places left = {@code limits.squadSize() - counts.total()}. */
    public record TeamState(UUID id, String name, int pointsLeft, RoleCounts counts, Set<RolePrice> ownedCategories) {
        public TeamState(UUID id, String name, int pointsLeft, RoleCounts counts) {
            this(id, name, pointsLeft, counts, Set.of());
        }

        public TeamState {
            ownedCategories = ownedCategories == null ? Set.of() : Set.copyOf(ownedCategories);
        }
    }

    /** An approved player not yet in squad_member, at their own applicable price (base or group). */
    public record Remaining(UUID applicantId, String name, Role role, int price, String groupName) {
    }

    /** The state after hypothetically assigning {@code applicantId} to {@code teamId} at {@code price}. */
    public AuctionState with(UUID applicantId, UUID teamId, int price) {
        Remaining assigned = remaining.stream().filter(r -> r.applicantId().equals(applicantId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Not in remaining: " + applicantId));
        List<Remaining> newRemaining = new ArrayList<>(remaining);
        newRemaining.remove(assigned);
        RolePrice category = new RolePrice(assigned.role(), assigned.price());
        List<TeamState> newTeams = new ArrayList<>();
        for (TeamState t : teams) {
            if (t.id().equals(teamId)) {
                Set<RolePrice> newOwned = new HashSet<>(t.ownedCategories());
                newOwned.add(category);
                newTeams.add(new TeamState(t.id(), t.name(), t.pointsLeft() - price, t.counts().plus(assigned.role()), newOwned));
            } else {
                newTeams.add(t);
            }
        }
        return new AuctionState(limits, newTeams, newRemaining);
    }
}
