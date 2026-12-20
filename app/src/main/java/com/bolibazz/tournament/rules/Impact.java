package com.bolibazz.tournament.rules;

/**
 * Derived numbers shown in the Impact panel (LLD §5.3). Fields are null when the inputs they need are missing,
 * or when they don't apply to the format (for example league matches in a knockout-only tournament).
 */
public record Impact(
        Integer requiredPool,
        RolePool rolePool,
        Integer leagueMatches,
        Integer leagueRounds,
        Integer playoffMatches,
        Integer knockoutMatches,
        Integer knockoutRounds,
        Integer totalMatches,
        Long auctionPoints,
        Long minimumSpend,
        Long maxTopupPointsPerTeam,
        Integer bowlersNeeded) {

    public record Range(int min, int max) {
    }

    public record RolePool(Range batsman, Range bowler, Range allRounder) {
    }
}
