package com.bolibazz.tournament.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.shared.Violation;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RulesValidatorTest {

    private static final Rules D = Rules.defaults();

    private static Rules roles(int batMin, int batMax, int bowlMin, int bowlMax, int arMin, int arMax) {
        return new Rules(D.format(), D.teamCount(), D.squadSize(), D.playingSide(), batMin, batMax, bowlMin, bowlMax,
                arMin, arMax, D.purse(), D.basePrice(), D.minIncrement(), D.topupFeeInr(), D.topupPoints(), D.topupMax(),
                D.oversPerSide(), D.bowlingPatternType(), D.bowlingPattern(), D.lastBatterPlaysAlone(),
                D.soloRunCounting(), D.freeHit(), D.tiePolicy(), D.pointsWin(), D.pointsTie(), D.pointsNoResult(),
                D.pointsLoss(), D.tieBreakers(), D.roundRobin(), D.playoffFormat(), D.registrationFeeInr(),
                D.refundBeforeAuction(), D.refundAfterAuctionStart(), D.refundReleasedUnapproved(), D.photoRequired(),
                D.mvpPointsRun(), D.mvpPointsWicket(), D.mvpPointsDot(), D.outlookThresholdPct());
    }

    static Rules match(int squad, int side, int overs, Rules.BowlingPatternType type, List<Integer> pattern) {
        return new Rules(D.format(), D.teamCount(), squad, side, 0, squad, 0, squad, 0, squad, D.purse(),
                D.basePrice(), D.minIncrement(), 0, 0, 0, overs, type, pattern, false, D.soloRunCounting(), true,
                D.tiePolicy(), 2, 1, 1, 0, D.tieBreakers(), D.roundRobin(), D.playoffFormat(), 0, D.refundBeforeAuction(),
                D.refundAfterAuctionStart(), D.refundReleasedUnapproved(), false, 1, 12, 1, 50);
    }

    static Rules teams(Rules.Format format, Rules.PlayoffFormat playoff, int teams, int squad) {
        return new Rules(format, teams, squad, Math.min(squad, 8), 0, squad, 0, squad, 0, squad, 100_000, 500, 50, 0, 0, 0,
                Math.min(5, Math.min(squad, 8)), Rules.BowlingPatternType.FRESH_EVERY_OVER, null, false,
                D.soloRunCounting(), true, D.tiePolicy(), 2, 1, 1, 0, D.tieBreakers(), D.roundRobin(), playoff, 0,
                D.refundBeforeAuction(), D.refundAfterAuctionStart(), D.refundReleasedUnapproved(), false, 1, 12, 1, 50);
    }

    private static List<String> messages(Rules r) {
        return RulesValidator.validate(r).violations().stream().map(Violation::message).toList();
    }

    @Test
    void defaultsAreValid() {
        assertThat(RulesValidator.validate(D).violations()).isEmpty();
    }

    @Test
    void AC_SET_02_roleMaximumsBelowSquadSizeAreBlockedWithExactMessage() {
        assertThat(messages(roles(1, 2, 1, 2, 1, 2)))
                .containsExactly("Role maximums add up to 6, less than the squad size of 8.");
    }

    @Test
    void roleMinimumsAboveSquadSizeAreBlocked() {
        assertThat(messages(roles(4, 4, 4, 4, 1, 3)))
                .containsExactly("Role minimums add up to 9, more than the squad size of 8.");
    }

    @Test
    void equalMinAndMaxIsAnExactRequirementAndValid() {
        assertThat(messages(roles(3, 3, 3, 3, 2, 2))).isEmpty();
    }

    @ParameterizedTest(name = "{0} teams -> valid={1}")
    @CsvSource({"1,false", "2,true", "32,true", "33,false"})
    void teamCountBoundsForKnockout(int n, boolean valid) {
        assertThat(RulesValidator.validate(teams(Rules.Format.KNOCKOUT, Rules.PlayoffFormat.TOP4, n, 8)).valid()).isEqualTo(valid);
    }

    @Test
    void top4PlayoffsNeedFourTeams() {
        assertThat(messages(teams(Rules.Format.LEAGUE_PLAYOFFS, Rules.PlayoffFormat.TOP4, 3, 8)))
                .containsExactly("Top-4 semi-finals need at least 4 teams; you have 3.");
    }

    @Test
    void largestTournamentIsAcceptedWithWarning() {
        Rules r = teams(Rules.Format.LEAGUE, Rules.PlayoffFormat.TOP4, 32, 25);
        RulesValidator.Result result = RulesValidator.validate(r);
        assertThat(result.violations()).isEmpty();
        assertThat(result.warnings()).extracting(Violation::message)
                .containsExactly("Big tournament: 32 × 25 = 800 players and 496 matches. Check you have enough match days.");
        assertThat(ImpactCalculator.calculate(r).requiredPool()).isEqualTo(800);
    }

    @Test
    void squadOf26IsRejected() {
        assertThat(RulesValidator.validate(teams(Rules.Format.LEAGUE, Rules.PlayoffFormat.TOP4, 6, 26)).valid()).isFalse();
    }

    @Test
    void purseMustCoverSquadAtBasePrice() {
        Rules r = new Rules(D.format(), 6, 8, 8, 2, 4, 2, 4, 1, 3, 3_000, 500, 50, 0, 0, 0, 5, D.bowlingPatternType(),
                null, false, D.soloRunCounting(), true, D.tiePolicy(), 2, 1, 1, 0, D.tieBreakers(), D.roundRobin(),
                D.playoffFormat(), 0, D.refundBeforeAuction(), D.refundAfterAuctionStart(), D.refundReleasedUnapproved(),
                false, 1, 12, 1, 50);
        assertThat(messages(r)).containsExactly(
                "Each team needs at least 8 × 500 = 4,000 points to fill its squad, but the purse is 3,000.");
    }

    @ParameterizedTest(name = "pattern {1} in {0} overs -> valid={2}")
    @CsvSource(delimiter = ';', value = {
            "4; 2,1,1; true",
            "5; 3,1,1; true",
            "4; 3,1; false",
            "6; 4,1,1; false",
            "5; 2,1,1; false"})
    void customBowlingPatterns(int overs, String pattern, boolean valid) {
        List<Integer> p = java.util.Arrays.stream(pattern.split(",")).map(Integer::parseInt).toList();
        Rules r = match(8, 8, overs, Rules.BowlingPatternType.CUSTOM, p);
        assertThat(RulesValidator.validate(r).valid()).as(messages(r).toString()).isEqualTo(valid);
    }

    @Test
    void patternThatForcesConsecutiveOversHasPlainMessage() {
        assertThat(messages(match(8, 8, 4, Rules.BowlingPatternType.CUSTOM, List.of(3, 1))))
                .containsExactly("Pattern 3–1 can't be bowled in 4 overs without someone bowling consecutive overs.");
    }

    @Test
    void freshBowlerEveryOverNeedsEnoughPlayers() {
        assertThat(messages(match(8, 6, 8, Rules.BowlingPatternType.FRESH_EVERY_OVER, null)))
                .containsExactly("Fresh bowler every over needs 8 bowlers; the playing side is 6.");
    }

    @Test
    void playingSideCannotExceedSquad() {
        assertThat(messages(match(8, 9, 5, Rules.BowlingPatternType.FRESH_EVERY_OVER, null)))
                .containsExactly("Playing side can't be more than the squad size of 8.");
    }

    @Test
    void missingValuesAreReportedNotDefaulted() {
        Rules r = new Rules(null, null, 8, 8, 2, 4, 2, 4, 1, 3, 10_000, 500, 50, 0, 0, 0, 5,
                Rules.BowlingPatternType.FRESH_EVERY_OVER, null, false, Rules.SoloRunCounting.ALL, true,
                Rules.TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER, 2, 1, 1, 0, Rules.DEFAULT_TIE_BREAKERS,
                Rules.RoundRobin.SINGLE, Rules.PlayoffFormat.TOP4, 0, Rules.Refund.FULL, Rules.Refund.NONE,
                Rules.Refund.FULL, false, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(r).violations()).extracting(Violation::field)
                .containsExactly("format", "teamCount");
    }

    @Test
    void pointsMustBeFirstTieBreaker() {
        Rules r = new Rules(D.format(), 6, 8, 8, 2, 4, 2, 4, 1, 3, 10_000, 500, 50, 0, 0, 0, 5, D.bowlingPatternType(),
                null, false, D.soloRunCounting(), true, D.tiePolicy(), 2, 1, 1, 0,
                List.of("WINS", "POINTS", "NRR", "HEAD_TO_HEAD", "DRAW"), D.roundRobin(), D.playoffFormat(), 0,
                D.refundBeforeAuction(), D.refundAfterAuctionStart(), D.refundReleasedUnapproved(), false, 1, 12, 1, 50);
        assertThat(messages(r)).containsExactly("Points must always be the first tie-breaker.");
    }
}
