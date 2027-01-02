package com.bolibazz.scoring;

import com.bolibazz.scoring.ScoringDtos.ScoreView;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchBatterLine;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchBowlerLine;
import com.bolibazz.standings.rules.LeaderboardCalculator.TopPerformer;
import java.util.List;
import java.util.UUID;

/**
 * Viewer-facing API records (LLD §B.5, contract §5), an explicit allow-list (AGENTS rule 3): the same shapes as
 * {@link ScoringDtos} minus {@code version} and {@code pendingCorrection} - viewers get a status string instead
 * of the correction's own detail. Extended in Module 6 for Big Screen Match mode (P-15) and full scorecard (A-07,
 * AC-LDR-06).
 */
public final class PublicScoringDtos {

    private PublicScoringDtos() {
    }

    public record PublicMatchScoringView(UUID matchId, String status, String statusMessage, String currentInnings,
                                         UUID battingTeamId, String battingTeamName, String bowlingTeamName,
                                         String homeTeamName, String awayTeamName, int oversLimit,
                                         ScoreView score, Integer target, UUID striker, String strikerName,
                                         UUID nonStriker, String nonStrikerName, UUID bowler, String bowlerName,
                                         boolean freeHitPending, List<String> lastSixBalls,
                                         List<MatchBatterLine> battingCard, List<MatchBowlerLine> bowlingCard,
                                         TopPerformer topPerformer, String tossWonByTeamName, String tossDecision) {
        public PublicMatchScoringView(UUID matchId, String status, String statusMessage, String currentInnings,
                                      UUID battingTeamId, String battingTeamName, String bowlingTeamName,
                                      String homeTeamName, String awayTeamName, int oversLimit,
                                      ScoreView score, Integer target, UUID striker, String strikerName,
                                      UUID nonStriker, String nonStrikerName, UUID bowler, String bowlerName,
                                      boolean freeHitPending, List<String> lastSixBalls,
                                      List<MatchBatterLine> battingCard, List<MatchBowlerLine> bowlingCard,
                                      TopPerformer topPerformer) {
            this(matchId, status, statusMessage, currentInnings, battingTeamId, battingTeamName, bowlingTeamName,
                    homeTeamName, awayTeamName, oversLimit, score, target, striker, strikerName,
                    nonStriker, nonStrikerName, bowler, bowlerName, freeHitPending, lastSixBalls,
                    battingCard, bowlingCard, topPerformer, null, null);
        }
    }

    public record PublicDeliveryView(UUID id, String innings, int overNumber, int ballInOver, int sequence,
                                     String control, int runsBatter, int runsExtra, boolean isLegal, boolean freeHit,
                                     UUID dismissedSquadMemberId, String dismissalType, boolean voided) {
    }
}
