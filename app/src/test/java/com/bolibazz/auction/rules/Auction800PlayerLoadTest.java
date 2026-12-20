package com.bolibazz.auction.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.auction.rules.AllocationSolver.Feasibility;
import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.auction.rules.AuctionState.TeamState;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import org.testng.annotations.Test;

/**
 * C-63 / P-40: 800-player (32 teams x 25 squad) auction load and solver throughput test covering
 * initial feasibility, Round 1 bid-feasibility checks, Round 2 teamsThatCanTake scans, and
 * Round 2 final random valid-allocation draw.
 */
public class Auction800PlayerLoadTest {

    private static final int TEAM_COUNT = 32;
    private static final int SQUAD_SIZE = 25;
    private static final int TOTAL_PLAYERS = TEAM_COUNT * SQUAD_SIZE; // 800

    @Test(timeOut = 30_000)
    public void C63_P40_800PlayerRound1AndRound2AllocationThroughput() {
        Limits limits = new Limits(TEAM_COUNT, SQUAD_SIZE,
                new RoleLimit(0, 25), new RoleLimit(0, 25), new RoleLimit(0, 25));

        List<TeamState> teams = new ArrayList<>(TEAM_COUNT);
        for (int i = 0; i < TEAM_COUNT; i++) {
            teams.add(new TeamState(UUID.randomUUID(), "Team-" + i, 50_000, RoleCounts.ZERO));
        }

        List<Remaining> pool = new ArrayList<>(TOTAL_PLAYERS);
        // 320 Batsmen, 320 Bowlers, 80 Gold All-rounders, 80 Base All-rounders = 800 players.
        for (int i = 0; i < 320; i++) {
            pool.add(new Remaining(UUID.randomUUID(), "Bat-" + i, Role.BATSMAN, 300, null));
        }
        for (int i = 0; i < 320; i++) {
            pool.add(new Remaining(UUID.randomUUID(), "Bowl-" + i, Role.BOWLER, 300, null));
        }
        for (int i = 0; i < 80; i++) {
            pool.add(new Remaining(UUID.randomUUID(), "AR-Gold-" + i, Role.ALL_ROUNDER, 1000, "Gold"));
        }
        for (int i = 0; i < 80; i++) {
            pool.add(new Remaining(UUID.randomUUID(), "AR-Base-" + i, Role.ALL_ROUNDER, 300, null));
        }

        AuctionState state = new AuctionState(limits, teams, pool);

        long t0 = System.nanoTime();
        Feasibility initialCheck = AllocationSolver.check(state);
        long initialMs = (System.nanoTime() - t0) / 1_000_000;
        assertThat(initialCheck.ok()).isTrue();

        // Round 1: simulate 400 bids + sales across 32 teams (keeping remaining 400 for Round 2).
        // Distribute ~12-13 players per team with balanced roles so Round 2 remains feasible.
        long r1Start = System.nanoTime();
        int r1Checks = 0;
        int r1Sold = 0;
        List<Remaining> round1Order = new ArrayList<>(pool);
        // Interleave roles across teams: 5 Bat, 5 Bowl, 2 AR per team = 384, plus 16 more = 400.
        for (int i = 0; i < 400; i++) {
            Remaining candidate = round1Order.get((i * 7) % TOTAL_PLAYERS);
            UUID candidateId = candidate.applicantId();
            Remaining player = state.remaining().stream().anyMatch(r -> r.applicantId().equals(candidateId))
                    ? candidate
                    : state.remaining().get(0);
            TeamState target = state.teams().get(i % TEAM_COUNT);
            int bidPrice = player.price() + ((i % 3) * 100);
            Feasibility f = AllocationSolver.checkAssignment(state, player.applicantId(), target.id(), bidPrice);
            r1Checks++;
            if (f.ok()) {
                state = state.with(player.applicantId(), target.id(), bidPrice);
                r1Sold++;
            } else {
                // Fallback to any feasible team if the round-robin team hit a role/purse bound
                List<UUID> eligible = AllocationSolver.teamsThatCanTake(state, player.applicantId());
                assertThat(eligible).isNotEmpty();
                state = state.with(player.applicantId(), eligible.get(0), player.price());
                r1Sold++;
            }
        }
        long r1Ms = (System.nanoTime() - r1Start) / 1_000_000;
        assertThat(r1Sold).isEqualTo(400);
        assertThat(state.remaining()).hasSize(400);

        // Round 2: scan 64 pending players with teamsThatCanTake (simulating auto-assign loop checks).
        long r2ScanStart = System.nanoTime();
        int scanCount = 64;
        for (int i = 0; i < scanCount; i++) {
            UUID applicantId = state.remaining().get(i).applicantId();
            List<UUID> canTake = AllocationSolver.teamsThatCanTake(state, applicantId);
            assertThat(canTake).isNotEmpty();
        }
        long r2ScanMs = (System.nanoTime() - r2ScanStart) / 1_000_000;

        // Round 2 final random valid-allocation draw on the remaining 400 players.
        long r2DrawStart = System.nanoTime();
        Optional<Map<UUID, UUID>> finalDraw = AllocationSolver.randomAllocation(state, new Random(42));
        long r2DrawMs = (System.nanoTime() - r2DrawStart) / 1_000_000;
        assertThat(finalDraw).isPresent();
        assertValidFinalAllocation(state, finalDraw.get());

        long totalMs = (System.nanoTime() - t0) / 1_000_000;
        System.out.printf(
                "[LOAD-800-UNIT] initialCheck=%dms, r1Checks=%d (%dms), r2TeamsThatCanTake(%d)=%dms, r2RandomDraw(400)=%dms, total=%dms%n",
                initialMs, r1Checks, r1Ms, scanCount, r2ScanMs, r2DrawMs, totalMs);

        assertThat(totalMs).as("800-player full Round 1 + Round 2 solver load").isLessThan(15_000L);
    }

    private static void assertValidFinalAllocation(AuctionState s, Map<UUID, UUID> allocation) {
        Map<UUID, Remaining> byId = new HashMap<>();
        for (Remaining r : s.remaining()) {
            byId.put(r.applicantId(), r);
        }
        assertThat(allocation.keySet()).containsExactlyInAnyOrderElementsOf(byId.keySet());

        Map<UUID, List<Remaining>> byTeam = new HashMap<>();
        allocation.forEach((applicantId, teamId) ->
                byTeam.computeIfAbsent(teamId, k -> new ArrayList<>()).add(byId.get(applicantId)));

        for (TeamState t : s.teams()) {
            List<Remaining> assigned = byTeam.getOrDefault(t.id(), List.of());
            int placesLeft = s.limits().squadSize() - t.counts().total();
            assertThat(assigned).as(t.name() + " places filled").hasSize(placesLeft);
            RoleCounts counts = t.counts();
            int cost = 0;
            for (Remaining r : assigned) {
                counts = counts.plus(r.role());
                cost += r.price();
            }
            assertThat(cost).as(t.name() + " cost within purse").isLessThanOrEqualTo(t.pointsLeft());
            for (Role r : Role.values()) {
                assertThat(counts.of(r)).as(t.name() + " " + r + " within limits")
                        .isBetween(s.limits().of(r).min(), s.limits().of(r).max());
            }
        }
    }
}
