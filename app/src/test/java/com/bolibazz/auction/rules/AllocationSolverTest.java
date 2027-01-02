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
import java.util.UUID;
import java.util.random.RandomGenerator;
import org.testng.annotations.Test;

/**
 * BR-AUC-05 / BR-RND-04,05,07 (LLD Â§B.3, Â§B.7). {@code AC-RND-08} in the requirements doc is the worked
 * review example; {@link #AC_RND_08_fullWorkedExample_everyNamedReasonBranch()} replays it exactly.
 */
public class AllocationSolverTest {

    // --- AC-AUC-04/06: purse-vs-remaining-places (step 1.2) ---------------------------------------

    @Test
    public void AC_AUC_04_bidThatLeavesTooLittlePurseForRemainingPlacesIsBlocked() {
        Limits limits = new Limits(1, 5, new RoleLimit(0, 10), new RoleLimit(0, 10), new RoleLimit(0, 10));
        UUID kingsId = UUID.randomUUID();
        UUID biddingPlayer = UUID.randomUUID();
        TeamState kings = new TeamState(kingsId, "Kings", 1500, new RoleCounts(1, 1, 0)); // placesLeft = 3
        List<Remaining> remaining = List.of(
                new Remaining(biddingPlayer, "OnBlock", Role.BATSMAN, 800, null),
                new Remaining(UUID.randomUUID(), "Other1", Role.BOWLER, 500, null),
                new Remaining(UUID.randomUUID(), "Other2", Role.ALL_ROUNDER, 500, null));
        AuctionState state = new AuctionState(limits, List.of(kings), remaining);

        Feasibility result = AllocationSolver.checkAssignment(state, biddingPlayer, kingsId, 800);
        assertThat(result.ok()).isFalse();
        assertThat(result.violation().code()).isEqualTo("ALLOCATION_INFEASIBLE");
        assertThat(result.violation().message())
                .isEqualTo("Kings would have 700 left but need 2 more players at 500 minimum each (1,000).");
    }

    @Test
    public void AC_AUC_06_bidThatLeavesExactlyEnoughPurseIsAccepted() {
        Limits limits = new Limits(1, 5, new RoleLimit(0, 10), new RoleLimit(0, 10), new RoleLimit(0, 10));
        UUID kingsId = UUID.randomUUID();
        UUID biddingPlayer = UUID.randomUUID();
        TeamState kings = new TeamState(kingsId, "Kings", 1800, new RoleCounts(1, 1, 0)); // placesLeft = 3
        List<Remaining> remaining = List.of(
                new Remaining(biddingPlayer, "OnBlock", Role.ALL_ROUNDER, 800, null),
                new Remaining(UUID.randomUUID(), "Other1", Role.BATSMAN, 500, null),
                new Remaining(UUID.randomUUID(), "Other2", Role.BOWLER, 500, null));
        AuctionState state = new AuctionState(limits, List.of(kings), remaining);

        Feasibility result = AllocationSolver.checkAssignment(state, biddingPlayer, kingsId, 800);
        assertThat(result.ok()).isTrue();
    }

    // --- AC-RND-04/07: single-eligible-team automatic assignment ---------------------------------

    @Test
    public void AC_RND_04_automaticAssignmentThatStrandsALaterSetPlayerIsRejected_validOneUsed() {
        Limits limits = new Limits(2, 3, new RoleLimit(0, 1), new RoleLimit(0, 1), new RoleLimit(0, 3));
        UUID teamAId = UUID.randomUUID();
        UUID teamBId = UUID.randomUUID();
        TeamState teamA = new TeamState(teamAId, "TeamA", 1000, new RoleCounts(0, 1, 1)); // Bowler maxed, placesLeft 1
        TeamState teamB = new TeamState(teamBId, "TeamB", 1000, new RoleCounts(0, 0, 2)); // placesLeft 1
        UUID x = UUID.randomUUID(); // offered now
        UUID y = UUID.randomUUID(); // later-set pending player
        List<Remaining> remaining = List.of(
                new Remaining(x, "X", Role.BATSMAN, 100, null),
                new Remaining(y, "Y", Role.BOWLER, 100, null));
        AuctionState state = new AuctionState(limits, List.of(teamA, teamB), remaining);

        // Assigning X to TeamB would leave Y (a Bowler) with no team: TeamA is Bowler-maxed, TeamB would be full.
        assertThat(AllocationSolver.checkAssignment(state, x, teamBId, 100).ok()).isFalse();
        // TeamA can safely take X instead, leaving TeamB free for Y.
        assertThat(AllocationSolver.checkAssignment(state, x, teamAId, 100).ok()).isTrue();
        assertThat(AllocationSolver.teamsThatCanTake(state, x)).containsExactly(teamAId);
    }

    @Test
    public void AC_RND_07_oneRemainingPlayerWithOnlyOneEligibleTeam_assignedToThatTeam() {
        Limits limits = new Limits(2, 4, new RoleLimit(0, 4), new RoleLimit(0, 4), new RoleLimit(0, 4));
        UUID pantherId = UUID.randomUUID();
        UUID fullTeamId = UUID.randomUUID();
        TeamState panthers = new TeamState(pantherId, "Panthers", 1000, new RoleCounts(1, 1, 1)); // placesLeft 1
        TeamState fullTeam = new TeamState(fullTeamId, "Full", 1000, new RoleCounts(2, 1, 1)); // placesLeft 0
        UUID lastPlayer = UUID.randomUUID();
        List<Remaining> remaining = List.of(new Remaining(lastPlayer, "Last", Role.BATSMAN, 500, null));
        AuctionState state = new AuctionState(limits, List.of(panthers, fullTeam), remaining);

        assertThat(AllocationSolver.teamsThatCanTake(state, lastPlayer)).containsExactly(pantherId);
    }

    // --- AC-RND-05: randomised final draw, 1000 seeded runs, every result valid -------------------

    @Test
    public void AC_RND_05_randomAllocation_everySeededRunProducesAValidAllocation() {
        Limits limits = new Limits(3, 4, new RoleLimit(0, 4), new RoleLimit(0, 4), new RoleLimit(0, 4));
        List<TeamState> teams = new ArrayList<>();
        List<Remaining> remaining = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            teams.add(new TeamState(UUID.randomUUID(), "Team" + i, 1000, new RoleCounts(1, 1, 1))); // placesLeft 1 each
            remaining.add(new Remaining(UUID.randomUUID(), "Player" + i, Role.BATSMAN, 100, null));
        }
        AuctionState state = new AuctionState(limits, teams, remaining);

        for (long seed = 0; seed < 1000; seed++) {
            RandomGenerator rng = java.util.random.RandomGeneratorFactory.of("L64X128MixRandom").create(seed);
            Optional<Map<UUID, UUID>> allocation = AllocationSolver.randomAllocation(state, rng);
            assertThat(allocation).as("seed " + seed).isPresent();
            assertValidAllocation(state, allocation.get());
        }
    }

    // --- Forward constraint propagation on tight role limits (P-40) ---------------------------------

    @Test
    public void tightRoleMaximum_forwardConstraintPropagationSolvesWithoutHittingBudget() {
        // A tight role maximum (All-rounder max x teamCount == All-rounder supply exactly) forces every
        // team to hit its All-rounder maximum. Forward constraint propagation derives that bound directly
        // instead of backtracking through millions of doomed combinations into SOLVER_BUDGET.
        Limits limits = new Limits(16, 25, new RoleLimit(0, 25), new RoleLimit(0, 25), new RoleLimit(3, 5));
        List<TeamState> teams = new ArrayList<>();
        List<Remaining> remaining = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            teams.add(new TeamState(UUID.randomUUID(), "Team" + i, 50_000, RoleCounts.ZERO));
        }
        for (int i = 0; i < 160; i++) {
            remaining.add(new Remaining(UUID.randomUUID(), "Bat" + i, Role.BATSMAN, 300 + (i / 16) * 50, null));
        }
        for (int i = 0; i < 160; i++) {
            remaining.add(new Remaining(UUID.randomUUID(), "Bowl" + i, Role.BOWLER, 300 + (i / 16) * 50, null));
        }
        for (int i = 0; i < 80; i++) {
            String group = i % 4 == 0 ? "Gold" : null;
            int base = group != null ? 1000 + (i / 16) * 50 : 300 + (i / 16) * 50;
            remaining.add(new Remaining(UUID.randomUUID(), "AR" + i, Role.ALL_ROUNDER, base, group));
        }
        AuctionState state = new AuctionState(limits, teams, remaining);

        long start = System.nanoTime();
        Feasibility result = AllocationSolver.check(state);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        assertThat(result.ok()).as("%s", result.violation()).isTrue();
        assertThat(elapsedMs).as("forward propagation should solve immediately").isLessThan(1_000);
    }

    // --- AC-RND-08: the worked review example, exercising every named-reason branch ----------------

    private record Scenario(AuctionState state, UUID warriors, UUID panthers, UUID royals, UUID titans,
                             UUID aman, UUID dev, UUID sohail, UUID karan) {
    }

    /** Round 1 sold 44; the final four pending players, one place left on each of four active teams. */
    private static Scenario acRnd08Scenario() {
        Limits limits = new Limits(6, 8, new RoleLimit(2, 4), new RoleLimit(2, 4), new RoleLimit(1, 3));
        UUID strikersId = UUID.randomUUID();
        UUID kingsId = UUID.randomUUID();
        UUID warriorsId = UUID.randomUUID();
        UUID panthersId = UUID.randomUUID();
        UUID royalsId = UUID.randomUUID();
        UUID titansId = UUID.randomUUID();

        TeamState strikers = new TeamState(strikersId, "Strikers", 0, new RoleCounts(3, 3, 2)); // full
        TeamState kings = new TeamState(kingsId, "Kings", 0, new RoleCounts(3, 3, 2)); // full
        TeamState warriors = new TeamState(warriorsId, "Warriors", 600, new RoleCounts(3, 3, 1));
        TeamState panthers = new TeamState(panthersId, "Panthers", 500, new RoleCounts(2, 2, 3));
        TeamState royals = new TeamState(royalsId, "Royals", 700, new RoleCounts(4, 2, 1));
        TeamState titans = new TeamState(titansId, "Titans", 800, new RoleCounts(2, 4, 1));

        UUID aman = UUID.randomUUID();
        UUID dev = UUID.randomUUID();
        UUID sohail = UUID.randomUUID();
        UUID karan = UUID.randomUUID();
        List<Remaining> remaining = List.of(
                new Remaining(aman, "Aman", Role.BATSMAN, 500, null),
                new Remaining(dev, "Dev", Role.BOWLER, 500, null),
                new Remaining(sohail, "Sohail", Role.ALL_ROUNDER, 500, null),
                new Remaining(karan, "Karan", Role.ALL_ROUNDER, 800, "Gold"));

        AuctionState state = new AuctionState(limits, List.of(strikers, kings, warriors, panthers, royals, titans), remaining);
        return new Scenario(state, warriorsId, panthersId, royalsId, titansId, aman, dev, sohail, karan);
    }

    @Test
    public void AC_AUC_09_titansBidOnSohailBlockedBecauseKaranCouldThenGoToNoTeam() {
        Scenario sc = acRnd08Scenario();
        Feasibility result = AllocationSolver.checkAssignment(sc.state, sc.sohail, sc.titans, 500);
        assertThat(result.ok()).isFalse();
        assertThat(result.violation().message()).isEqualTo("Karan (Gold, 800) could then go to no team.");
    }

    @Test
    public void AC_RND_08_fullWorkedExample_everyNamedReasonBranch() {
        Scenario sc = acRnd08Scenario();
        AuctionState state = sc.state;

        // For Sohail: Panthers 500 is blocked - it would push Panthers' All-rounders past their maximum.
        Feasibility panthersOnSohail = AllocationSolver.checkAssignment(state, sc.sohail, sc.panthers, 500);
        assertThat(panthersOnSohail.ok()).isFalse();
        assertThat(panthersOnSohail.violation().message()).isEqualTo("Panthers would have 4 All-rounders (maximum 3).");

        // Titans 500 is blocked - Karan could then go to no team (already asserted in detail above).
        assertThat(AllocationSolver.checkAssignment(state, sc.sohail, sc.titans, 500).ok()).isFalse();

        // Royals 500 and Warriors 550 are both valid.
        assertThat(AllocationSolver.checkAssignment(state, sc.sohail, sc.royals, 500).ok()).isTrue();
        assertThat(AllocationSolver.checkAssignment(state, sc.sohail, sc.warriors, 550).ok()).isTrue();

        // Sohail is sold to Warriors for 550.
        state = state.with(sc.sohail, sc.warriors, 550);

        // Karan is now takeable only by Titans (Warriors full, Panthers AR-maxed, Royals' purse too short).
        assertThat(AllocationSolver.teamsThatCanTake(state, sc.karan)).containsExactly(sc.titans);
        state = state.with(sc.karan, sc.titans, 800);

        // For Dev: Panthers 500 is blocked - it would leave Aman (a Batsman) with no team (Royals are Bat-maxed).
        Feasibility panthersOnDev = AllocationSolver.checkAssignment(state, sc.dev, sc.panthers, 500);
        assertThat(panthersOnDev.ok()).isFalse();
        assertThat(panthersOnDev.violation().message()).isEqualTo("Aman (500) could then go to no team.");

        // Royals 500 wins for Dev.
        assertThat(AllocationSolver.checkAssignment(state, sc.dev, sc.royals, 500).ok()).isTrue();
        state = state.with(sc.dev, sc.royals, 500);

        // Aman is now takeable only by Panthers (every other team is full).
        assertThat(AllocationSolver.teamsThatCanTake(state, sc.aman)).containsExactly(sc.panthers);
        state = state.with(sc.aman, sc.panthers, 500);

        // Final squads: 48 sales, every squad full, every role limit met, no negative purse.
        assertThat(state.remaining()).isEmpty();
        assertThat(AllocationSolver.check(state).ok()).isTrue();
    }

    // --- 32 x 25 timing guard (P-40) -----------------------------------------------------------------

    @Test(timeOut = 10_000)
    public void timingGuard_32teamsBy25squad_completesWithinABudget() {
        // Role limits loose enough that no role is a scarce, tightly-binding resource (every class has
        // enough supply alone to fill any one team), so the search finds a witness without exhausting
        // the budget - this is the common case the budget shortcut is not meant to catch.
        Limits limits = new Limits(32, 25, new RoleLimit(0, 25), new RoleLimit(0, 25), new RoleLimit(0, 25));
        List<TeamState> teams = new ArrayList<>();
        for (int i = 0; i < 32; i++) {
            teams.add(new TeamState(UUID.randomUUID(), "Team" + i, 50_000, RoleCounts.ZERO));
        }
        List<Remaining> remaining = new ArrayList<>();
        // 32 x 10 Batsmen, 32 x 10 Bowlers, and All-rounders split across price tiers (≤32 per (role, basePrice), C-78).
        for (int i = 0; i < 320; i++) {
            remaining.add(new Remaining(UUID.randomUUID(), "Bat" + i, Role.BATSMAN, 300 + (i / 32) * 50, null));
        }
        for (int i = 0; i < 320; i++) {
            remaining.add(new Remaining(UUID.randomUUID(), "Bowl" + i, Role.BOWLER, 300 + (i / 32) * 50, null));
        }
        for (int i = 0; i < 80; i++) {
            remaining.add(new Remaining(UUID.randomUUID(), "ARGold" + i, Role.ALL_ROUNDER, 1000 + (i / 32) * 50, "Gold"));
        }
        for (int i = 0; i < 80; i++) {
            remaining.add(new Remaining(UUID.randomUUID(), "ARBase" + i, Role.ALL_ROUNDER, 300 + (i / 32) * 50, null));
        }
        AuctionState state = new AuctionState(limits, teams, remaining);

        long start = System.nanoTime();
        Feasibility result = AllocationSolver.check(state);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        assertThat(result.ok()).isTrue();
        assertThat(elapsedMs).as("32x25 solver timing").isLessThan(9_000);
    }

    @Test
    public void C78_blocksWhenRoleBasePriceBucketExceedsEligibleTeams() {
        Limits limits = new Limits(2, 2, new RoleLimit(0, 2), new RoleLimit(0, 2), new RoleLimit(0, 2));
        List<TeamState> teams = List.of(
                new TeamState(UUID.randomUUID(), "Kings", 1000, RoleCounts.ZERO),
                new TeamState(UUID.randomUUID(), "Titans", 1000, RoleCounts.ZERO));
        // 3 Batsmen at ₹300 for only 2 teams: impossible under 1-per-(role, basePrice) per team.
        List<Remaining> remaining = List.of(
                new Remaining(UUID.randomUUID(), "P1", Role.BATSMAN, 300, "300"),
                new Remaining(UUID.randomUUID(), "P2", Role.BATSMAN, 300, "300"),
                new Remaining(UUID.randomUUID(), "P3", Role.BATSMAN, 300, "300"),
                new Remaining(UUID.randomUUID(), "P4", Role.BOWLER, 300, "300"));
        AllocationSolver.Feasibility result = AllocationSolver.check(new AuctionState(limits, teams, remaining));
        assertThat(result.ok()).isFalse();
        assertThat(result.violation().code()).isEqualTo("ALLOCATION_INFEASIBLE");
        assertThat(result.violation().message()).contains("Too many Batsmen at base price ₹300");
    }

    private static void assertValidAllocation(AuctionState s, Map<UUID, UUID> allocation) {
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
