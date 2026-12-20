package com.bolibazz.scoring.rules;

import java.util.UUID;

/**
 * One Official league/playoff/knockout result, as StandingsEngine needs it (BR-STD-01 to 06, C-74). Runs and
 * legal balls are the normal-innings figures only - a Super-Over-decided match still uses these (AC-SO-06),
 * excluding only the Super Over's own deliveries. {@code teamAAllOut}/{@code teamBAllOut} resolve BR-STD-04's
 * "an innings that ends early because only one batter is left counts as the full quota" versus "a successful
 * chase uses balls actually faced": when all out, the caller passes the full allotted overs as the legal-balls
 * figure instead of the actual (shorter) count.
 * <p>
 * {@code resultType} is one of NORMAL, ABANDONED, SUPER_OVER, SHARED_POINT, WALKOVER (the migration's fixed
 * set, R6). {@code bothTeamsAbsent} is a judgment-call addition (not a sixth result_type value) to distinguish
 * BR-INT-06 ("both absent", 0 points each) from an ordinary ABANDONED no-result (BR-INT-03, 1 point each)
 * without widening that enum - flag this if the owner wants a dedicated result_type instead.
 */
public record OfficialMatchResult(
        UUID matchId,
        UUID teamAId,
        UUID teamBId,
        UUID winnerTeamId,
        String resultType,
        boolean bothTeamsAbsent,
        int teamARuns,
        int teamALegalBallsFaced,
        boolean teamAAllOut,
        int teamAOversAllotted,
        int teamBRuns,
        int teamBLegalBallsFaced,
        boolean teamBAllOut,
        int teamBOversAllotted
) {
    public boolean excludedFromNrr() {
        return "ABANDONED".equals(resultType) || "WALKOVER".equals(resultType);
    }

    public double nrrBalls(boolean teamA) {
        boolean allOut = teamA ? teamAAllOut : teamBAllOut;
        int oversAllotted = teamA ? teamAOversAllotted : teamBOversAllotted;
        int legalBallsFaced = teamA ? teamALegalBallsFaced : teamBLegalBallsFaced;
        return allOut ? oversAllotted * 6 : legalBallsFaced;
    }
}
