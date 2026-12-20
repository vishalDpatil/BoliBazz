package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.rules.MatchResultCalculator.Outcome;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.tournament.rules.Rules.BowlingPatternType;
import com.bolibazz.tournament.rules.Rules.TiePolicy;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-SO-06/07, BR-MAT-08/10, BR-SO-04/05: normal match outcome and tie-policy resolution. */
public class MatchResultCalculatorTest {

    private static final UUID TEAM_A = UUID.randomUUID();
    private static final UUID TEAM_B = UUID.randomUUID();

    @Test
    public void chaseExceedsFirstInnings_secondBattingTeamWinsNormal() {
        Outcome out = MatchResultCalculator.resolve(
                20, 21, TEAM_A, TEAM_B, TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER, "LEAGUE", true);
        assertThat(out).isEqualTo(new Outcome("NORMAL", null, TEAM_B, false));
    }

    @Test
    public void firstInningsDefended_firstBattingTeamWinsNormal() {
        Outcome out = MatchResultCalculator.resolve(
                25, 20, TEAM_A, TEAM_B, TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER, "LEAGUE", true);
        assertThat(out).isEqualTo(new Outcome("NORMAL", null, TEAM_A, false));
    }

    @Test
    public void AC_SO_07_leagueTieUnderDefaultPolicy_sharedPointNoSuperOver() {
        Outcome out = MatchResultCalculator.resolve(
                18, 18, TEAM_A, TEAM_B, TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER, "LEAGUE", true);
        assertThat(out).isEqualTo(new Outcome("SHARED_POINT", "SHARED_POINT", null, false));
    }

    @Test
    public void AC_SO_06_leagueTieUnderSuperOverAlways_routesToSuperOver() {
        Outcome out = MatchResultCalculator.resolve(
                48, 48, TEAM_A, TEAM_B, TiePolicy.SUPER_OVER_ALWAYS, "LEAGUE", true);
        assertThat(out).isEqualTo(new Outcome("SUPER_OVER", "SUPER_OVER", null, true));
    }

    @Test
    public void knockoutTie_routesToSuperOverRegardlessOfLeaguePolicy() {
        Outcome out = MatchResultCalculator.resolve(
                30, 30, TEAM_A, TEAM_B, TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER, "KNOCKOUT", true);
        assertThat(out).isEqualTo(new Outcome("SUPER_OVER", "SUPER_OVER", null, true));
    }

    @Test
    public void bowlingPattern_freshEveryOver_returnsOversSizedList() {
        Rules rules = Rules.defaults();
        assertThat(MatchResultCalculator.bowlingPattern(rules)).containsExactly(1, 1, 1, 1, 1);
    }

    @Test
    public void bowlingPattern_custom_returnsConfiguredPattern() {
        Rules d = Rules.defaults();
        Rules custom = new Rules(d.format(), d.teamCount(), d.squadSize(), d.playingSide(), d.batMin(), d.batMax(),
                d.bowlMin(), d.bowlMax(), d.arMin(), d.arMax(), d.purse(), d.basePrice(), d.minIncrement(),
                d.topupFeeInr(), d.topupPoints(), d.topupMax(), 4, BowlingPatternType.CUSTOM, List.of(2, 1, 1),
                d.lastBatterPlaysAlone(), d.soloRunCounting(), d.freeHit(), d.tiePolicy(), d.pointsWin(),
                d.pointsTie(), d.pointsNoResult(), d.pointsLoss(), d.tieBreakers(), d.roundRobin(), d.playoffFormat(),
                d.registrationFeeInr(), d.refundBeforeAuction(), d.refundAfterAuctionStart(),
                d.refundReleasedUnapproved(), d.photoRequired(), d.mvpPointsRun(), d.mvpPointsWicket(),
                d.mvpPointsDot(), d.outlookThresholdPct());
        assertThat(MatchResultCalculator.bowlingPattern(custom)).containsExactly(2, 1, 1);
    }
}
