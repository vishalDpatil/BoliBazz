package com.bolibazz.tournament.rules;

import java.util.List;

/**
 * All tournament settings (BR-SET-01 to 08, LLD §3.3). Boxed types so a missing value is reported as a
 * violation instead of silently becoming 0. Plain Java: no Spring or database code.
 */
public record Rules(
        Format format,
        Integer teamCount, Integer squadSize, Integer playingSide,
        Integer batMin, Integer batMax, Integer bowlMin, Integer bowlMax, Integer arMin, Integer arMax,
        Integer purse, Integer basePrice, Integer minIncrement,
        Integer topupFeeInr, Integer topupPoints, Integer topupMax,
        Integer oversPerSide, BowlingPatternType bowlingPatternType, List<Integer> bowlingPattern,
        Boolean lastBatterPlaysAlone, SoloRunCounting soloRunCounting, Boolean freeHit, TiePolicy tiePolicy,
        Integer pointsWin, Integer pointsTie, Integer pointsNoResult, Integer pointsLoss,
        List<String> tieBreakers, RoundRobin roundRobin, PlayoffFormat playoffFormat,
        Integer registrationFeeInr, Refund refundBeforeAuction, Refund refundAfterAuctionStart,
        Refund refundReleasedUnapproved, Boolean photoRequired,
        Integer mvpPointsRun, Integer mvpPointsWicket, Integer mvpPointsDot, Integer outlookThresholdPct,
        Boolean requireOrganizerResultApproval) {

    /** Backwards-compatible constructor defaulting {@code requireOrganizerResultApproval} to {@code true} (C-09). */
    public Rules(
            Format format,
            Integer teamCount, Integer squadSize, Integer playingSide,
            Integer batMin, Integer batMax, Integer bowlMin, Integer bowlMax, Integer arMin, Integer arMax,
            Integer purse, Integer basePrice, Integer minIncrement,
            Integer topupFeeInr, Integer topupPoints, Integer topupMax,
            Integer oversPerSide, BowlingPatternType bowlingPatternType, List<Integer> bowlingPattern,
            Boolean lastBatterPlaysAlone, SoloRunCounting soloRunCounting, Boolean freeHit, TiePolicy tiePolicy,
            Integer pointsWin, Integer pointsTie, Integer pointsNoResult, Integer pointsLoss,
            List<String> tieBreakers, RoundRobin roundRobin, PlayoffFormat playoffFormat,
            Integer registrationFeeInr, Refund refundBeforeAuction, Refund refundAfterAuctionStart,
            Refund refundReleasedUnapproved, Boolean photoRequired,
            Integer mvpPointsRun, Integer mvpPointsWicket, Integer mvpPointsDot, Integer outlookThresholdPct) {
        this(format, teamCount, squadSize, playingSide, batMin, batMax, bowlMin, bowlMax, arMin, arMax,
                purse, basePrice, minIncrement, topupFeeInr, topupPoints, topupMax, oversPerSide,
                bowlingPatternType, bowlingPattern, lastBatterPlaysAlone, soloRunCounting, freeHit, tiePolicy,
                pointsWin, pointsTie, pointsNoResult, pointsLoss, tieBreakers, roundRobin, playoffFormat,
                registrationFeeInr, refundBeforeAuction, refundAfterAuctionStart, refundReleasedUnapproved,
                photoRequired, mvpPointsRun, mvpPointsWicket, mvpPointsDot, outlookThresholdPct, true);
    }

    public enum Format { LEAGUE, KNOCKOUT, LEAGUE_PLAYOFFS }

    public enum BowlingPatternType { FRESH_EVERY_OVER, CUSTOM }

    public enum SoloRunCounting { ALL, PAIRS_ONLY }

    public enum TiePolicy { LEAGUE_POINT_KNOCKOUT_SUPER_OVER, SUPER_OVER_ALWAYS }

    public enum RoundRobin { SINGLE, DOUBLE }

    public enum PlayoffFormat { TOP4, IPL, TOP2 }

    public enum Refund { FULL, NONE }

    public static final List<String> DEFAULT_TIE_BREAKERS = List.of("POINTS", "WINS", "NRR", "HEAD_TO_HEAD", "DRAW");

    /** Defaults for a new tournament: the acceptance-criteria example (6 x 8, purse 10,000, base 500, 5 overs). */
    public static Rules defaults() {
        return new Rules(Format.LEAGUE_PLAYOFFS, 6, 8, 8, 2, 4, 2, 4, 1, 3, 10_000, 500, 50, 0, 0, 0,
                5, BowlingPatternType.FRESH_EVERY_OVER, null, false, SoloRunCounting.ALL, true,
                TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER, 2, 1, 1, 0, DEFAULT_TIE_BREAKERS, RoundRobin.SINGLE,
                PlayoffFormat.TOP4, 0, Refund.FULL, Refund.NONE, Refund.FULL, false, 1, 12, 1, 50, true);
    }

    public Rules withTeamCount(int n) {
        return new Rules(format, n, squadSize, playingSide, batMin, batMax, bowlMin, bowlMax, arMin, arMax, purse,
                basePrice, minIncrement, topupFeeInr, topupPoints, topupMax, oversPerSide, bowlingPatternType,
                bowlingPattern, lastBatterPlaysAlone, soloRunCounting, freeHit, tiePolicy, pointsWin, pointsTie,
                pointsNoResult, pointsLoss, tieBreakers, roundRobin, playoffFormat, registrationFeeInr,
                refundBeforeAuction, refundAfterAuctionStart, refundReleasedUnapproved, photoRequired, mvpPointsRun,
                mvpPointsWicket, mvpPointsDot, outlookThresholdPct, requireOrganizerResultApproval);
    }
}
