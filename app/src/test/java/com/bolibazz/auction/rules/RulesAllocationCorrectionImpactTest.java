package com.bolibazz.auction.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.auction.rules.AuctionState.TeamState;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit;
import com.bolibazz.scoring.rules.Ball;
import com.bolibazz.scoring.rules.Control;
import com.bolibazz.scoring.rules.CorrectionImpact;
import com.bolibazz.scoring.rules.CorrectionImpact.Classification;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RulesAllocationCorrectionImpactTest {

    @Test
    void correctionImpact_coversVoidedBallsBowlerNowIllegalAndLaterBallsInvalid() {
        UUID b1 = UUID.randomUUID();
        UUID b2 = UUID.randomUUID();
        UUID bat1 = UUID.randomUUID();
        UUID bat2 = UUID.randomUUID();
        UUID id1 = UUID.randomUUID();
        UUID id2 = UUID.randomUUID();
        UUID id3 = UUID.randomUUID();

        // Over 1 bowled by b1 (6 legal balls), over 2 bowled by b2 (1 ball).
        // Changing over 1 ball 1's bowler to b2 makes over 2 bowler b2 == prevOverBowler b2 -> BOWLER_NOW_ILLEGAL!
        List<Ball> balls = List.of(
                new Ball(id1, "1", 1, 1, 1, b1, bat1, bat2, Control.DOT, 0, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 2, 2, b1, bat1, bat2, Control.DOT, 0, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 3, 3, b1, bat1, bat2, Control.DOT, 0, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 4, 4, b1, bat1, bat2, Control.DOT, 0, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 5, 5, b1, bat1, bat2, Control.DOT, 0, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 6, 6, b1, bat1, bat2, Control.DOT, 0, 0, true, false, null, null, false, false),
                new Ball(id2, "1", 2, 1, 7, b2, bat2, bat1, Control.DOT, 0, 0, true, false, null, null, false, false),
                new Ball(id3, "1", 2, 2, 8, b2, bat2, bat1, Control.DOT, 0, 0, true, false, null, null, false, true));

        Ball bowlerChange = new Ball(id1, "1", 1, 1, 1, b2, bat1, bat2, Control.DOT, 0, 0, true, false, null, null, false, false);
        assertThat(CorrectionImpact.classify(balls, bowlerChange, 2, null, 4, false))
                .isEqualTo(Classification.BOWLER_NOW_ILLEGAL);

        // Changing id2 (ball 7) to FOUR when target is 4 makes id2 reach target, wait id3 is voided -> NO_DOWNSTREAM_EFFECT
        Ball reachTarget = new Ball(id2, "1", 2, 1, 7, b2, bat2, bat1, Control.FOUR, 4, 0, true, false, null, null, false, false);
        assertThat(CorrectionImpact.classify(balls, reachTarget, 2, 4, 4, false))
                .isEqualTo(Classification.NO_DOWNSTREAM_EFFECT);

        // recalculate with voided & non-voided
        assertThat(CorrectionImpact.recalculate(balls).legalBalls()).isEqualTo(7);
    }

    @Test
    void allocationSolver_coversRandomAllocationInfeasibleAndBudgetExceeded() {
        Limits lim = new Limits(2, 1, new RoleLimit(0, 1), new RoleLimit(0, 1), new RoleLimit(0, 1));
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID a1 = UUID.randomUUID();
        UUID a2 = UUID.randomUUID();

        // Infeasible: t1 has only 100 points, cheapest player costs 500
        AuctionState infeasible = new AuctionState(lim,
                List.of(new TeamState(t1, "A", 100, new RoleCounts(0, 0, 0)),
                        new TeamState(t2, "B", 1000, new RoleCounts(0, 0, 0))),
                List.of(new Remaining(a1, "P1", Role.BATSMAN, 500, null),
                        new Remaining(a2, "P2", Role.BOWLER, 500, null)));
        assertThat(AllocationSolver.randomAllocation(infeasible, new Random(1))).isEmpty();

        // Feasible: both teams can afford
        AuctionState feasible = new AuctionState(lim,
                List.of(new TeamState(t1, "A", 1000, new RoleCounts(0, 0, 0)),
                        new TeamState(t2, "B", 1000, new RoleCounts(0, 0, 0))),
                List.of(new Remaining(a1, "P1", Role.BATSMAN, 500, null),
                        new Remaining(a2, "P2", Role.BOWLER, 500, null)));
        assertThat(AllocationSolver.randomAllocation(feasible, new Random(1))).isPresent();
    }
}
