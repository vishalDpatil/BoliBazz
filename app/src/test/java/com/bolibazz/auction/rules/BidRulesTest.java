package com.bolibazz.auction.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.auction.rules.AuctionState.TeamState;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit;
import com.bolibazz.shared.Violation;
import java.util.Optional;
import java.util.UUID;
import org.testng.annotations.Test;

/** BR-AUC-02/03/04, exact acceptance-criteria messages (TestNG, P-38). */
public class BidRulesTest {

    private static final Limits LIMITS =
            new Limits(6, 8, new RoleLimit(2, 4), new RoleLimit(2, 4), new RoleLimit(1, 3));

    @Test
    public void AC_AUC_01_openingBidBelowBasePriceIsBlocked_atOrAboveIsAccepted() {
        Optional<Violation> blocked = BidRules.minimum(450, 500, null, 50);
        assertThat(blocked).isPresent();
        assertThat(blocked.get().code()).isEqualTo("BID_BELOW_MINIMUM");
        assertThat(blocked.get().message()).isEqualTo("Next valid bid is 500.");

        assertThat(BidRules.minimum(500, 500, null, 50)).isEmpty();
    }

    @Test
    public void AC_AUC_02_bidBelowHighestPlusIncrementIsBlocked_exactIncrementIsAccepted() {
        Optional<Violation> blocked = BidRules.minimum(520, 500, 500, 50);
        assertThat(blocked).isPresent();
        assertThat(blocked.get().code()).isEqualTo("BID_BELOW_MINIMUM");
        assertThat(blocked.get().message()).isEqualTo("Next valid bid is 550.");

        assertThat(BidRules.minimum(550, 500, 500, 50)).isEmpty();
    }

    @Test
    public void AC_AUC_03_marqueeGroupOpeningBidBelowGroupPriceIsBlocked() {
        // "Marquee" group price of 1,000 is passed as openingPrice; no bid yet.
        Optional<Violation> blocked = BidRules.minimum(900, 1000, null, 50);
        assertThat(blocked).isPresent();
        assertThat(blocked.get().code()).isEqualTo("BID_BELOW_MINIMUM");
        assertThat(blocked.get().message()).isEqualTo("Next valid bid is 1000.");

        assertThat(BidRules.minimum(1000, 1000, null, 50)).isEmpty();
    }

    @Test
    public void AC_AUC_05_bidOnARoleAlreadyAtItsMaximumIsBlockedWithTheRoleReason() {
        TeamState kings = new TeamState(UUID.randomUUID(), "Kings", 1000, new RoleCounts(2, 4, 1));
        Optional<Violation> blocked = BidRules.teamFit(kings, Role.BOWLER, 500, LIMITS);
        assertThat(blocked).isPresent();
        assertThat(blocked.get().code()).isEqualTo("ROLE_MAXIMUM");
        assertThat(blocked.get().message()).isEqualTo("Kings already have 4 Bowlers (maximum 4).");
    }

    @Test
    public void teamFit_squadFullIsBlockedBeforeRoleOrPurseChecks() {
        TeamState kings = new TeamState(UUID.randomUUID(), "Kings", 1000, new RoleCounts(4, 3, 1));
        Optional<Violation> blocked = BidRules.teamFit(kings, Role.BOWLER, 500, LIMITS);
        assertThat(blocked).isPresent();
        assertThat(blocked.get().code()).isEqualTo("TEAM_FULL");
        assertThat(blocked.get().message()).isEqualTo("Kings squad is full (8 of 8).");
    }

    @Test
    public void teamFit_amountAbovePointsLeftIsBlocked() {
        TeamState kings = new TeamState(UUID.randomUUID(), "Kings", 400, new RoleCounts(2, 2, 1));
        Optional<Violation> blocked = BidRules.teamFit(kings, Role.BATSMAN, 500, LIMITS);
        assertThat(blocked).isPresent();
        assertThat(blocked.get().code()).isEqualTo("PURSE_EXCEEDED");
        assertThat(blocked.get().message()).isEqualTo("Kings have only 400 points.");
    }

    @Test
    public void teamFit_withinEveryLimitIsAccepted() {
        TeamState kings = new TeamState(UUID.randomUUID(), "Kings", 1000, new RoleCounts(2, 2, 1));
        assertThat(BidRules.teamFit(kings, Role.BATSMAN, 500, LIMITS)).isEmpty();
    }
}
