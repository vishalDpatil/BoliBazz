package com.bolibazz.registration.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.registration.rules.PoolFeasibilityChecker.Check;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit;
import org.testng.annotations.Test;

/** BR-APP-02/03/04, exact acceptance-criteria messages (TestNG, P-38). */
public class PoolFeasibilityCheckerTest {

    // 6 teams x 8 squad, Bat 2-4, Bowl 2-4, AR 1-3 (the acceptance-criteria example tournament).
    private static final Limits LIMITS = new Limits(6, 8, new RoleLimit(2, 4), new RoleLimit(2, 4), new RoleLimit(1, 3));

    @Test
    public void AC_APP_01_poolNotYetFull_doesNotBlockApproval() {
        // 44 approved, every role's minimum still reachable with the 4 places left: approving fine.
        RoleCounts counts = new RoleCounts(20, 20, 4);
        assertThat(PoolFeasibilityChecker.canApprove(Role.ALL_ROUNDER, counts, LIMITS).allowed()).isTrue();
    }

    @Test
    public void AC_APP_02_49thApprovalIsBlocked_poolIsFull() {
        RoleCounts counts = new RoleCounts(22, 22, 4); // 48 of 48 already approved
        Check check = PoolFeasibilityChecker.canApprove(Role.BATSMAN, counts, LIMITS);
        assertThat(check.allowed()).isFalse();
        assertThat(check.violation().code()).isEqualTo("POOL_FULL");
        assertThat(check.violation().message()).isEqualTo("Pool is full (48 of 48).");
    }

    @Test
    public void AC_APP_04_approvingBatsmanWouldStarveAllRounderMinimum_isBlocked() {
        // 46 approved (22 Bat, 20 Bowl, 4 AR); approving a 47th as Batsman leaves only 1 place for AR's 2 still needed.
        RoleCounts counts = new RoleCounts(22, 20, 4);
        Check check = PoolFeasibilityChecker.canApprove(Role.BATSMAN, counts, LIMITS);
        assertThat(check.allowed()).isFalse();
        assertThat(check.violation().code()).isEqualTo("ROLE_MINIMUM_AT_RISK");
        assertThat(check.violation().message()).isEqualTo("The last 2 places must be All-rounders (6 needed, 4 approved).");
    }

    @Test
    public void AC_APP_05_approvingAllRounderInTheSameStateSucceeds() {
        RoleCounts counts = new RoleCounts(22, 20, 4);
        assertThat(PoolFeasibilityChecker.canApprove(Role.ALL_ROUNDER, counts, LIMITS).allowed()).isTrue();
    }

    @Test
    public void AC_APP_06_roleMaximumReached_isBlockedWithTheExactMessage() {
        RoleCounts counts = new RoleCounts(24, 10, 2); // Batsmen already at 6 x 4 = 24
        Check check = PoolFeasibilityChecker.canApprove(Role.BATSMAN, counts, LIMITS);
        assertThat(check.allowed()).isFalse();
        assertThat(check.violation().code()).isEqualTo("ROLE_MAXIMUM_REACHED");
        assertThat(check.violation().message()).isEqualTo("Pool maximum for Batsmen is 24 (6 × 4).");
    }

    @Test
    public void eligibleRoles_matchDeclaredSkills() {
        assertThat(PoolFeasibilityChecker.eligibleRoles(true, false)).containsExactly(Role.BATSMAN);
        assertThat(PoolFeasibilityChecker.eligibleRoles(false, true)).containsExactly(Role.BOWLER);
        assertThat(PoolFeasibilityChecker.eligibleRoles(true, true))
                .containsExactlyInAnyOrder(Role.BATSMAN, Role.BOWLER, Role.ALL_ROUNDER);
        assertThat(PoolFeasibilityChecker.eligibleRoles(false, false)).containsExactly(Role.FIELDER);
    }

    @Test
    public void status_reportsRequiredPoolAndPerRoleRanges() {
        RoleCounts counts = new RoleCounts(22, 20, 4);
        PoolFeasibilityChecker.PoolStatus status = PoolFeasibilityChecker.status(counts, LIMITS);
        assertThat(status.requiredPool()).isEqualTo(48);
        assertThat(status.approvedCount()).isEqualTo(46);
        assertThat(status.byRole().get(Role.ALL_ROUNDER).min()).isEqualTo(6);
        assertThat(status.byRole().get(Role.ALL_ROUNDER).max()).isEqualTo(18);
        assertThat(status.byRole().get(Role.ALL_ROUNDER).approved()).isEqualTo(4);
    }
}
