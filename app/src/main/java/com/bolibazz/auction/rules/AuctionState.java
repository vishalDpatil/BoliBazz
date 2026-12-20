package com.bolibazz.auction.rules;

import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A snapshot of the auction the service builds from the database (LLD Â§B.3). Pure data, reusing
 * {@code PoolFeasibilityChecker}'s {@code Role}, {@code RoleCounts} and {@code Limits} unchanged.
 */
public record AuctionState(Limits limits, List<TeamState> teams, List<Remaining> remaining) {

    /** Places left = {@code limits.squadSize() - counts.total()}. */
    public record TeamState(UUID id, String name, int pointsLeft, RoleCounts counts) {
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
        List<TeamState> newTeams = new ArrayList<>();
        for (TeamState t : teams) {
            if (t.id().equals(teamId)) {
                newTeams.add(new TeamState(t.id(), t.name(), t.pointsLeft() - price, t.counts().plus(assigned.role())));
            } else {
                newTeams.add(t);
            }
        }
        return new AuctionState(limits, newTeams, newRemaining);
    }
}
