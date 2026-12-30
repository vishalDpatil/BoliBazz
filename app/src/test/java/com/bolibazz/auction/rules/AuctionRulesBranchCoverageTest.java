package com.bolibazz.auction.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.auction.rules.AuctionState.TeamState;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuctionRulesBranchCoverageTest {

    private static final UUID T1 = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID T2 = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID P1 = UUID.fromString("00000000-0000-0000-0000-000000000011");
    private static final UUID P2 = UUID.fromString("00000000-0000-0000-0000-000000000012");
    private static final Limits LIMITS = new Limits(2, 2, new RoleLimit(0, 2), new RoleLimit(0, 2), new RoleLimit(0, 2));

    @Test
    void bidRules_pluralAllRoles() {
        TeamState fullBowlers = new TeamState(T1, "Kings", 5000, new RoleCounts(0, 2, 0));
        assertThat(BidRules.teamFit(fullBowlers, Role.BOWLER, 500, LIMITS)).isPresent();

        TeamState fullAr = new TeamState(T1, "Kings", 5000, new RoleCounts(0, 0, 1));
        Limits arMax1 = new Limits(2, 2, new RoleLimit(0, 2), new RoleLimit(0, 2), new RoleLimit(0, 1));
        assertThat(BidRules.teamFit(fullAr, Role.ALL_ROUNDER, 500, arMax1)).isPresent();
    }

    @Test
    void allocationSolver_coversGuardsAndBacktrackingAndRandomAllocation() {
        TeamState overSquad = new TeamState(T1, "Kings", 5000, new RoleCounts(2, 1, 0));
        assertThat(AllocationSolver.check(new AuctionState(LIMITS, List.of(overSquad), List.of())).ok()).isFalse();

        Limits batMax1 = new Limits(2, 2, new RoleLimit(0, 1), new RoleLimit(0, 2), new RoleLimit(0, 2));
        TeamState overRole = new TeamState(T1, "Kings", 5000, new RoleCounts(2, 0, 0));
        assertThat(AllocationSolver.check(new AuctionState(batMax1, List.of(overRole), List.of())).ok()).isFalse();

        TeamState t1 = new TeamState(T1, "Kings", 5000, new RoleCounts(1, 0, 0));
        assertThat(AllocationSolver.check(new AuctionState(LIMITS, List.of(t1), List.of())).ok()).isFalse();

        TeamState negPurseFull = new TeamState(T1, "Kings", -100, new RoleCounts(1, 1, 0));
        assertThat(AllocationSolver.check(new AuctionState(LIMITS, List.of(negPurseFull), List.of())).ok()).isFalse();

        TeamState lowPurse1 = new TeamState(T1, "Kings", 400, new RoleCounts(1, 0, 0));
        Remaining r1 = new Remaining(P1, "Aman", Role.BATSMAN, 500, "Gold");
        assertThat(AllocationSolver.check(new AuctionState(LIMITS, List.of(lowPurse1), List.of(r1))).ok()).isFalse();

        Limits strictMin = new Limits(2, 2, new RoleLimit(1, 1), new RoleLimit(1, 1), new RoleLimit(0, 0));
        TeamState needBowl = new TeamState(T1, "Kings", 5000, new RoleCounts(1, 0, 0));
        Remaining batOnly = new Remaining(P1, "Aman", Role.BATSMAN, 500, null);
        assertThat(AllocationSolver.check(new AuctionState(strictMin, List.of(needBowl), List.of(batOnly))).ok()).isFalse();

        Limits tightCap = new Limits(2, 2, new RoleLimit(0, 1), new RoleLimit(0, 0), new RoleLimit(0, 0));
        TeamState capTeam = new TeamState(T1, "Kings", 5000, new RoleCounts(1, 0, 0));
        assertThat(AllocationSolver.check(new AuctionState(tightCap, List.of(capTeam), List.of(batOnly))).ok()).isFalse();

        Limits step3Limits = new Limits(2, 2, new RoleLimit(0, 1), new RoleLimit(0, 2), new RoleLimit(0, 2));
        TeamState s3t1 = new TeamState(T1, "Kings", 1000, new RoleCounts(1, 0, 0));
        TeamState s3t2 = new TeamState(T2, "Titans", 2000, new RoleCounts(0, 0, 0));
        Remaining s3p1 = new Remaining(P1, "Aman", Role.BATSMAN, 500, null);
        Remaining s3p2 = new Remaining(P2, "Bala", Role.BATSMAN, 600, null);
        AuctionState step3State = new AuctionState(step3Limits, List.of(s3t1, s3t2), List.of(s3p1, s3p2));
        assertThat(AllocationSolver.check(step3State).ok()).isFalse();
        assertThat(AllocationSolver.randomAllocation(step3State, new Random(42))).isEmpty();

        assertThatThrownBy(() -> AllocationSolver.teamsThatCanTake(step3State, UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);

        TeamState rt1 = new TeamState(T1, "Kings", 600, new RoleCounts(0, 0, 0));
        TeamState rt2 = new TeamState(T2, "Titans", 2000, new RoleCounts(0, 0, 0));
        Remaining rp1 = new Remaining(P1, "Rich", Role.BATSMAN, 1500, null);
        Remaining rp2 = new Remaining(P2, "Cheap", Role.BOWLER, 500, null);
        Limits l1 = new Limits(2, 1, new RoleLimit(0, 1), new RoleLimit(0, 1), new RoleLimit(0, 1));
        AuctionState validRand = new AuctionState(l1, List.of(rt1, rt2), List.of(rp1, rp2));
        assertThat(AllocationSolver.randomAllocation(validRand, new Random(1))).isPresent();
    }
}
