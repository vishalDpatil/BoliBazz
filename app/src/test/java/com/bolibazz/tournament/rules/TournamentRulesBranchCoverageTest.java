package com.bolibazz.tournament.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.rules.Rules.BowlingPatternType;
import com.bolibazz.tournament.rules.Rules.Format;
import com.bolibazz.tournament.rules.Rules.PlayoffFormat;
import com.bolibazz.tournament.rules.Rules.RoundRobin;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TournamentRulesBranchCoverageTest {

    private static Rules withOverrides(
            Format format, Integer teamCount, Integer squadSize, Integer playingSide,
            Integer batMin, Integer batMax, Integer bowlMin, Integer bowlMax, Integer arMin, Integer arMax,
            Integer purse, Integer basePrice, Integer minIncrement,
            Integer topupFeeInr, Integer topupPoints, Integer topupMax,
            Integer oversPerSide, BowlingPatternType bpt, List<Integer> pattern,
            Integer pointsWin, Integer pointsTie, Integer pointsNoResult, Integer pointsLoss,
            List<String> tieBreakers, RoundRobin rr, PlayoffFormat pf,
            Integer regFee, Integer mvpRun, Integer mvpWicket, Integer mvpDot, Integer outlookPct) {
        return new Rules(
                format, teamCount, squadSize, playingSide,
                batMin, batMax, bowlMin, bowlMax, arMin, arMax,
                purse, basePrice, minIncrement,
                topupFeeInr, topupPoints, topupMax,
                oversPerSide, bpt, pattern,
                false, Rules.SoloRunCounting.ALL, true, Rules.TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER,
                pointsWin, pointsTie, pointsNoResult, pointsLoss,
                tieBreakers, rr, pf,
                regFee, Rules.Refund.FULL, Rules.Refund.NONE, Rules.Refund.FULL, false,
                mvpRun, mvpWicket, mvpDot, outlookPct, true);
    }

    @Test
    void rulesValidator_coversAllRemainingBranches() {
        Rules d = Rules.defaults();

        // Required field null check
        Rules nullField = new Rules(
                null, d.teamCount(), d.squadSize(), d.playingSide(),
                d.batMin(), d.batMax(), d.bowlMin(), d.bowlMax(), d.arMin(), d.arMax(),
                d.purse(), d.basePrice(), d.minIncrement(),
                d.topupFeeInr(), d.topupPoints(), d.topupMax(),
                d.oversPerSide(), d.bowlingPatternType(), d.bowlingPattern(),
                d.lastBatterPlaysAlone(), d.soloRunCounting(), d.freeHit(), d.tiePolicy(),
                d.pointsWin(), d.pointsTie(), d.pointsNoResult(), d.pointsLoss(),
                d.tieBreakers(), d.roundRobin(), d.playoffFormat(),
                d.registrationFeeInr(), d.refundBeforeAuction(), d.refundAfterAuctionStart(),
                d.refundReleasedUnapproved(), d.photoRequired(),
                d.mvpPointsRun(), d.mvpPointsWicket(), d.mvpPointsDot(), d.outlookThresholdPct(), true);
        assertThat(RulesValidator.validate(nullField).violations()).anyMatch(v -> v.code().equals("REQUIRED"));

        // Fee, MVP points, Outlook threshold boundaries
        Rules badMisc = withOverrides(
                d.format(), d.teamCount(), d.squadSize(), d.playingSide(),
                d.batMin(), d.batMax(), d.bowlMin(), d.bowlMax(), d.arMin(), d.arMax(),
                d.purse(), d.basePrice(), d.minIncrement(),
                d.topupFeeInr(), d.topupPoints(), d.topupMax(),
                d.oversPerSide(), d.bowlingPatternType(), d.bowlingPattern(),
                d.pointsWin(), d.pointsTie(), d.pointsNoResult(), d.pointsLoss(),
                d.tieBreakers(), d.roundRobin(), d.playoffFormat(),
                -1, -1, 101, 0, 0);
        assertThat(RulesValidator.validate(badMisc).violations())
                .extracting(Violation::code)
                .contains("FEE_INVALID", "MVP_POINTS_INVALID", "OUTLOOK_THRESHOLD_INVALID");

        Rules badMiscUpper = withOverrides(
                d.format(), d.teamCount(), d.squadSize(), d.playingSide(),
                d.batMin(), d.batMax(), d.bowlMin(), d.bowlMax(), d.arMin(), d.arMax(),
                d.purse(), d.basePrice(), d.minIncrement(),
                d.topupFeeInr(), d.topupPoints(), d.topupMax(),
                d.oversPerSide(), d.bowlingPatternType(), d.bowlingPattern(),
                d.pointsWin(), d.pointsTie(), d.pointsNoResult(), d.pointsLoss(),
                d.tieBreakers(), d.roundRobin(), d.playoffFormat(),
                RulesValidator.MAX_AMOUNT + 1, 101, -1, 101, 101);
        assertThat(RulesValidator.validate(badMiscUpper).violations())
                .extracting(Violation::code)
                .contains("FEE_INVALID", "MVP_POINTS_INVALID", "OUTLOOK_THRESHOLD_INVALID");

        Rules badDot = withOverrides(
                d.format(), d.teamCount(), d.squadSize(), d.playingSide(),
                d.batMin(), d.batMax(), d.bowlMin(), d.bowlMax(), d.arMin(), d.arMax(),
                d.purse(), d.basePrice(), d.minIncrement(),
                d.topupFeeInr(), d.topupPoints(), d.topupMax(),
                d.oversPerSide(), d.bowlingPatternType(), d.bowlingPattern(),
                d.pointsWin(), d.pointsTie(), d.pointsNoResult(), d.pointsLoss(),
                d.tieBreakers(), d.roundRobin(), d.playoffFormat(),
                0, 1, 1, -1, 50);
        assertThat(RulesValidator.validate(badDot).violations())
                .extracting(Violation::code)
                .contains("MVP_POINTS_INVALID");

        Rules badDotHigh = withOverrides(
                d.format(), d.teamCount(), d.squadSize(), d.playingSide(),
                d.batMin(), d.batMax(), d.bowlMin(), d.bowlMax(), d.arMin(), d.arMax(),
                d.purse(), d.basePrice(), d.minIncrement(),
                d.topupFeeInr(), d.topupPoints(), d.topupMax(),
                d.oversPerSide(), d.bowlingPatternType(), d.bowlingPattern(),
                d.pointsWin(), d.pointsTie(), d.pointsNoResult(), d.pointsLoss(),
                d.tieBreakers(), d.roundRobin(), d.playoffFormat(),
                0, 1, 1, 101, 50);
        assertThat(RulesValidator.validate(badDotHigh).violations())
                .extracting(Violation::code)
                .contains("MVP_POINTS_INVALID");

        // Large tournament warning (pool > 300 with <= 16 teams)
        Rules bigPool = withOverrides(
                Format.LEAGUE, 15, 22, 11,
                5, 10, 5, 10, 2, 10,
                50_000, 500, 50, 0, 0, 0, 5, BowlingPatternType.FRESH_EVERY_OVER, null,
                2, 1, 1, 0, d.tieBreakers(), RoundRobin.SINGLE, PlayoffFormat.TOP4,
                0, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(bigPool).warnings())
                .extracting(Violation::code)
                .contains("LARGE_TOURNAMENT");

        // Team count & format combinations
        Rules ko2 = withOverrides(
                Format.KNOCKOUT, 2, 4, 4,
                1, 2, 1, 2, 0, 2,
                10_000, 500, 50, 0, 0, 0, 4, BowlingPatternType.FRESH_EVERY_OVER, null,
                2, 1, 1, 0, d.tieBreakers(), RoundRobin.SINGLE, PlayoffFormat.TOP4,
                0, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(ko2).valid()).isTrue();

        Rules league2 = ko2.withTeamCount(2);
        Rules leagueTooFew = withOverrides(
                Format.LEAGUE, 2, 4, 4,
                1, 2, 1, 2, 0, 2,
                10_000, 500, 50, 0, 0, 0, 4, BowlingPatternType.FRESH_EVERY_OVER, null,
                2, 1, 1, 0, d.tieBreakers(), RoundRobin.SINGLE, PlayoffFormat.TOP4,
                0, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(leagueTooFew).violations())
                .extracting(Violation::code).contains("TOO_FEW_TEAMS_FOR_FORMAT");

        Rules top2TooFew = withOverrides(
                Format.LEAGUE_PLAYOFFS, 2, 4, 4,
                1, 2, 1, 2, 0, 2,
                10_000, 500, 50, 0, 0, 0, 4, BowlingPatternType.FRESH_EVERY_OVER, null,
                2, 1, 1, 0, d.tieBreakers(), RoundRobin.SINGLE, PlayoffFormat.TOP2,
                0, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(top2TooFew).violations())
                .extracting(Violation::code).contains("TOO_FEW_TEAMS_FOR_FORMAT");

        Rules iplTooFew = withOverrides(
                Format.LEAGUE_PLAYOFFS, 3, 4, 4,
                1, 2, 1, 2, 0, 2,
                10_000, 500, 50, 0, 0, 0, 4, BowlingPatternType.FRESH_EVERY_OVER, null,
                2, 1, 1, 0, d.tieBreakers(), RoundRobin.SINGLE, PlayoffFormat.IPL,
                0, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(iplTooFew).violations())
                .extracting(Violation::code).contains("TOO_FEW_TEAMS_FOR_FORMAT");

        // Squad, playingSide, overs out of range, role min/max errors, money TOO_LARGE, topup errors, bowling pattern errors, league points & tiebreakers
        Rules badSquadAndRoles = withOverrides(
                Format.LEAGUE, 4, 1, 1,
                -1, -2, 3, 2, -1, 2,
                RulesValidator.MAX_AMOUNT + 1, 0, -5,
                -1, -1, 101,
                0, BowlingPatternType.CUSTOM, null,
                -1, 11, 0, 0,
                List.of(), RoundRobin.SINGLE, PlayoffFormat.TOP4,
                0, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(badSquadAndRoles).violations())
                .extracting(Violation::code)
                .contains("SQUAD_SIZE_OUT_OF_RANGE", "PLAYING_SIDE_TOO_SMALL", "OVERS_OUT_OF_RANGE",
                        "ROLE_MIN_NEGATIVE", "ROLE_MAX_BELOW_MIN", "TOO_LARGE", "MUST_BE_POSITIVE",
                        "TOPUP_MAX_INVALID", "POINTS_OUT_OF_RANGE");

        Rules pointsNotFirst = withOverrides(
                Format.LEAGUE, 4, 6, 6,
                1, 3, 1, 3, 1, 2,
                10_000, 500, 50, 0, 0, 0,
                4, BowlingPatternType.FRESH_EVERY_OVER, null,
                2, 1, 1, 0, List.of(), RoundRobin.SINGLE, PlayoffFormat.TOP4,
                0, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(pointsNotFirst).violations())
                .extracting(Violation::code).contains("POINTS_NOT_FIRST");

        // Topup fee/points negative & too large & points required when topupMax > 0
        Rules badTopup1 = withOverrides(
                Format.LEAGUE, 4, 4, 4,
                1, 2, 1, 2, 0, 2,
                10_000, 500, 50,
                -1, 0, 2,
                4, BowlingPatternType.FRESH_EVERY_OVER, null,
                2, 1, 1, 0, d.tieBreakers(), RoundRobin.SINGLE, PlayoffFormat.TOP4,
                0, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(badTopup1).violations())
                .extracting(Violation::code).contains("TOPUP_FEE_INVALID", "TOPUP_POINTS_REQUIRED");

        Rules badTopup2 = withOverrides(
                Format.LEAGUE, 4, 4, 4,
                1, 2, 1, 2, 0, 2,
                10_000, 500, 50,
                RulesValidator.MAX_AMOUNT + 1, RulesValidator.MAX_AMOUNT + 1, 2,
                4, BowlingPatternType.FRESH_EVERY_OVER, null,
                2, 1, 1, 0, d.tieBreakers(), RoundRobin.SINGLE, PlayoffFormat.TOP4,
                0, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(badTopup2).violations())
                .extracting(Violation::code).contains("TOPUP_FEE_INVALID", "TOPUP_POINTS_INVALID");

        Rules badTopup3 = withOverrides(
                Format.LEAGUE, 4, 4, 4,
                1, 2, 1, 2, 0, 2,
                10_000, 500, 50,
                100, -1, -1,
                4, BowlingPatternType.FRESH_EVERY_OVER, null,
                2, 1, 1, 0, d.tieBreakers(), RoundRobin.SINGLE, PlayoffFormat.TOP4,
                0, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(badTopup3).violations())
                .extracting(Violation::code).contains("TOPUP_MAX_INVALID");

        // Bowling pattern: null, empty, null element, <1 element, sum mismatch, consecutive overs, short side warning
        for (List<Integer> pat : List.<List<Integer>>of(List.of(), Arrays.asList((Integer) null), List.of(0, 4), List.of(2, 1), List.of(3, 1))) {
            Rules bp = withOverrides(
                    Format.LEAGUE, 4, 6, 6,
                    1, 3, 1, 3, 1, 2,
                    10_000, 500, 50, 0, 0, 0,
                    4, BowlingPatternType.CUSTOM, pat,
                    2, 1, 1, 0, d.tieBreakers(), RoundRobin.SINGLE, PlayoffFormat.TOP4,
                    0, 1, 12, 1, 50);
            assertThat(RulesValidator.validate(bp).valid()).isFalse();
        }

        // Custom pattern null & valid short side warning
        Rules bpNull = withOverrides(
                Format.LEAGUE, 4, 6, 6,
                1, 3, 1, 3, 1, 2,
                10_000, 500, 50, 0, 0, 0,
                4, BowlingPatternType.CUSTOM, null,
                2, 1, 1, 0, d.tieBreakers(), RoundRobin.SINGLE, PlayoffFormat.TOP4,
                0, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(bpNull).violations()).extracting(Violation::code).contains("PATTERN_REQUIRED");

        Rules shortSideCustom = withOverrides(
                Format.LEAGUE, 4, 6, 3,
                1, 3, 1, 3, 1, 2,
                10_000, 500, 50, 0, 0, 0,
                4, BowlingPatternType.CUSTOM, List.of(2, 1, 1),
                2, 1, 1, 0, d.tieBreakers(), RoundRobin.SINGLE, PlayoffFormat.TOP4,
                0, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(shortSideCustom).warnings()).extracting(Violation::code).contains("SHORT_SIDE_CANNOT_BOWL");

        Rules tooFewBowlersCustom = withOverrides(
                Format.LEAGUE, 4, 6, 2,
                1, 3, 1, 3, 1, 2,
                10_000, 500, 50, 0, 0, 0,
                4, BowlingPatternType.CUSTOM, List.of(2, 1, 1),
                2, 1, 1, 0, d.tieBreakers(), RoundRobin.SINGLE, PlayoffFormat.TOP4,
                0, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(tooFewBowlersCustom).violations()).extracting(Violation::code).contains("NOT_ENOUGH_BOWLERS");

        // League tie-breakers: DRAW not last, invalid middle, win <= loss
        Rules tbDrawNotLast = withOverrides(
                Format.LEAGUE, 4, 6, 6,
                1, 3, 1, 3, 1, 2,
                10_000, 500, 50, 0, 0, 0,
                4, BowlingPatternType.FRESH_EVERY_OVER, null,
                1, 1, 1, 2, List.of("POINTS", "WINS", "NRR", "HEAD_TO_HEAD"), RoundRobin.SINGLE, PlayoffFormat.TOP4,
                0, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(tbDrawNotLast).violations())
                .extracting(Violation::code).contains("WIN_NOT_ABOVE_LOSS", "DRAW_NOT_LAST");

        Rules tbInvalidMiddle = withOverrides(
                Format.LEAGUE, 4, 6, 6,
                1, 3, 1, 3, 1, 2,
                10_000, 500, 50, 0, 0, 0,
                4, BowlingPatternType.FRESH_EVERY_OVER, null,
                2, 1, 1, 0, List.of("POINTS", "WINS", "WINS", "DRAW"), RoundRobin.SINGLE, PlayoffFormat.TOP4,
                0, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(tbInvalidMiddle).violations())
                .extracting(Violation::code).contains("TIE_BREAKERS_INVALID");

        // Purse below top group warning
        assertThat(RulesValidator.validate(d, Map.of("Gold", 2000)).warnings())
                .extracting(Violation::code).contains("PURSE_BELOW_TOP_GROUP");

        // Overs > MAX_OVERS and squad > MAX_SQUAD
        Rules overMax = withOverrides(
                Format.LEAGUE, 4, 26, 27,
                5, 10, 5, 10, 5, 10,
                20_000, 500, 50, 0, 0, 0,
                51, BowlingPatternType.FRESH_EVERY_OVER, null,
                2, 1, 1, 0, d.tieBreakers(), RoundRobin.SINGLE, PlayoffFormat.TOP4,
                0, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(overMax).violations())
                .extracting(Violation::code).contains("SQUAD_SIZE_OUT_OF_RANGE", "PLAYING_SIDE_TOO_LARGE", "OVERS_OUT_OF_RANGE");
    }

    @Test
    void impactCalculator_andLockPolicy_coverRemainingBranches() {
        // Null fields in ImpactCalculator
        Rules empty = new Rules(
                null, null, null, null,
                null, null, null, null, null, null,
                null, null, null,
                null, null, null,
                null, null, null,
                null, null, null, null,
                null, null, null, null,
                null, null, null,
                null, null, null, null, null,
                null, null, null, null, true);
        Impact imp = ImpactCalculator.calculate(empty, Arrays.asList(null, 300));
        assertThat(imp.requiredPool()).isNull();
        assertThat(imp.bowlersNeeded()).isNull();

        Rules customNullPat = new Rules(
                Format.LEAGUE_PLAYOFFS, 5, 6, 6,
                2, 3, 2, 3, 1, 2,
                10_000, 500, 50, 0, 0, 0,
                4, BowlingPatternType.CUSTOM, null,
                false, Rules.SoloRunCounting.ALL, true, Rules.TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER,
                2, 1, 1, 0, Rules.DEFAULT_TIE_BREAKERS, RoundRobin.DOUBLE, null,
                0, Rules.Refund.FULL, Rules.Refund.NONE, Rules.Refund.FULL, false,
                1, 12, 1, 50, true);
        Impact oddDouble = ImpactCalculator.calculate(customNullPat, Arrays.asList(null, 600));
        assertThat(oddDouble.leagueRounds()).isEqualTo(10); // odd 5 teams * 2
        assertThat(oddDouble.bowlersNeeded()).isNull();
        assertThat(oddDouble.minimumSpend()).isEqualTo(30 * 500L);

        // LockPolicy check with no locks vs with locks
        LockPolicy.Milestones none = new LockPolicy.Milestones(null, null, null, null, null);
        assertThat(LockPolicy.check(Rules.defaults(), Rules.defaults().withTeamCount(8), none)).isEmpty();
        LockPolicy.Milestones locked = new LockPolicy.Milestones(Instant.now(), null, null, null, null);
        assertThat(LockPolicy.check(Rules.defaults(), Rules.defaults().withTeamCount(8), locked)).isNotEmpty();
    }
}
