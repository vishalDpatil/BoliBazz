package com.bolibazz.scoring;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Organizer/scorer-facing API records (LLD §B.5, contract §5). Entities never leave the service layer. */
public final class ScoringDtos {

    private ScoringDtos() {
    }

    public record ScoreView(int runs, int wickets, int legalBalls) {
    }

    public record CorrectionRequestView(UUID id, UUID deliveryId, Map<String, Object> original,
                                        Map<String, Object> proposed, String reason, String proposedBy, String status,
                                        boolean requiresVoidApproval, String classification) {
    }

    public record MatchScoringView(UUID matchId, String status, String currentInnings, UUID battingTeamId,
                                   ScoreView score, Integer target, UUID striker, UUID nonStriker, UUID bowler,
                                   boolean freeHitPending, boolean repeatBowlerConfirmationNeeded,
                                   CorrectionRequestView pendingCorrection, int version, int oversLimit,
                                   UUID manOfTheMatchOverrideId,
                                   com.bolibazz.standings.rules.LeaderboardCalculator.TopPerformer topPerformer,
                                   List<com.bolibazz.standings.rules.LeaderboardCalculator.MatchBatterLine> battingCard,
                                   List<com.bolibazz.standings.rules.LeaderboardCalculator.MatchBowlerLine> bowlingCard,
                                   String tossWonByTeamName, String tossDecision) {
        public MatchScoringView(UUID matchId, String status, String currentInnings, UUID battingTeamId,
                                ScoreView score, Integer target, UUID striker, UUID nonStriker, UUID bowler,
                                boolean freeHitPending, boolean repeatBowlerConfirmationNeeded,
                                CorrectionRequestView pendingCorrection, int version, int oversLimit,
                                UUID manOfTheMatchOverrideId,
                                com.bolibazz.standings.rules.LeaderboardCalculator.TopPerformer topPerformer,
                                List<com.bolibazz.standings.rules.LeaderboardCalculator.MatchBatterLine> battingCard,
                                List<com.bolibazz.standings.rules.LeaderboardCalculator.MatchBowlerLine> bowlingCard) {
            this(matchId, status, currentInnings, battingTeamId, score, target, striker, nonStriker, bowler,
                    freeHitPending, repeatBowlerConfirmationNeeded, pendingCorrection, version, oversLimit,
                    manOfTheMatchOverrideId, topPerformer, battingCard, bowlingCard, null, null);
        }

        public MatchScoringView(UUID matchId, String status, String currentInnings, UUID battingTeamId,
                                ScoreView score, Integer target, UUID striker, UUID nonStriker, UUID bowler,
                                boolean freeHitPending, boolean repeatBowlerConfirmationNeeded,
                                CorrectionRequestView pendingCorrection, int version, int oversLimit,
                                UUID manOfTheMatchOverrideId,
                                com.bolibazz.standings.rules.LeaderboardCalculator.TopPerformer topPerformer) {
            this(matchId, status, currentInnings, battingTeamId, score, target, striker, nonStriker, bowler,
                    freeHitPending, repeatBowlerConfirmationNeeded, pendingCorrection, version, oversLimit,
                    manOfTheMatchOverrideId, topPerformer, List.of(), List.of(), null, null);
        }

        public MatchScoringView(UUID matchId, String status, String currentInnings, UUID battingTeamId,
                                ScoreView score, Integer target, UUID striker, UUID nonStriker, UUID bowler,
                                boolean freeHitPending, boolean repeatBowlerConfirmationNeeded,
                                CorrectionRequestView pendingCorrection, int version, int oversLimit,
                                UUID manOfTheMatchOverrideId) {
            this(matchId, status, currentInnings, battingTeamId, score, target, striker, nonStriker, bowler,
                    freeHitPending, repeatBowlerConfirmationNeeded, pendingCorrection, version, oversLimit,
                    manOfTheMatchOverrideId, null, List.of(), List.of(), null, null);
        }

        public MatchScoringView(UUID matchId, String status, String currentInnings, UUID battingTeamId,
                                ScoreView score, Integer target, UUID striker, UUID nonStriker, UUID bowler,
                                boolean freeHitPending, boolean repeatBowlerConfirmationNeeded,
                                CorrectionRequestView pendingCorrection, int version, int oversLimit) {
            this(matchId, status, currentInnings, battingTeamId, score, target, striker, nonStriker, bowler,
                    freeHitPending, repeatBowlerConfirmationNeeded, pendingCorrection, version, oversLimit, null, null,
                    List.of(), List.of(), null, null);
        }
    }

    public record DeliveryView(UUID id, String innings, int overNumber, int ballInOver, int sequence, String control,
                               int runsBatter, int runsExtra, boolean isLegal, boolean freeHit,
                               UUID bowlerSquadMemberId, UUID dismissedSquadMemberId, String dismissalType,
                               boolean voided, String enteredBy, UUID fielderSquadMemberId,
                               UUID strikerSquadMemberId) {
        public DeliveryView(UUID id, String innings, int overNumber, int ballInOver, int sequence, String control,
                            int runsBatter, int runsExtra, boolean isLegal, boolean freeHit,
                            UUID bowlerSquadMemberId, UUID dismissedSquadMemberId, String dismissalType,
                            boolean voided, String enteredBy, UUID fielderSquadMemberId) {
            this(id, innings, overNumber, ballInOver, sequence, control, runsBatter, runsExtra, isLegal, freeHit,
                    bowlerSquadMemberId, dismissedSquadMemberId, dismissalType, voided, enteredBy, fielderSquadMemberId,
                    null);
        }
    }

    public record StandingsRow(UUID teamId, String teamName, int played, int won, int lost, int tied, int noResult,
                               int points, double nrr) {
    }

    public record TossRequest(UUID wonByTeamId, String decision) {
    }

    public record BallRequest(int ballNumber, String control, Integer runs, String dismissal,
                              UUID dismissedSquadMemberId, UUID strikerAfter, UUID nonStrikerAfter,
                              UUID bowlerSquadMemberId, UUID strikerSquadMemberId, UUID nonStrikerSquadMemberId,
                              Boolean specialBowlerPermission, UUID fielderSquadMemberId, Boolean keepStrike) {
        public BallRequest(int ballNumber, String control, Integer runs, String dismissal,
                           UUID dismissedSquadMemberId, UUID strikerAfter, UUID nonStrikerAfter,
                           UUID bowlerSquadMemberId, UUID strikerSquadMemberId, UUID nonStrikerSquadMemberId,
                           Boolean specialBowlerPermission, UUID fielderSquadMemberId) {
            this(ballNumber, control, runs, dismissal, dismissedSquadMemberId, strikerAfter, nonStrikerAfter,
                    bowlerSquadMemberId, strikerSquadMemberId, nonStrikerSquadMemberId, specialBowlerPermission,
                    fielderSquadMemberId, null);
        }

        public BallRequest(int ballNumber, String control, Integer runs, String dismissal,
                           UUID dismissedSquadMemberId, UUID strikerAfter, UUID nonStrikerAfter,
                           UUID bowlerSquadMemberId, UUID strikerSquadMemberId, UUID nonStrikerSquadMemberId,
                           Boolean specialBowlerPermission) {
            this(ballNumber, control, runs, dismissal, dismissedSquadMemberId, strikerAfter, nonStrikerAfter,
                    bowlerSquadMemberId, strikerSquadMemberId, nonStrikerSquadMemberId, specialBowlerPermission, null, null);
        }

        public BallRequest(int ballNumber, String control, Integer runs, String dismissal,
                           UUID dismissedSquadMemberId, UUID strikerAfter, UUID nonStrikerAfter,
                           UUID bowlerSquadMemberId, UUID strikerSquadMemberId, UUID nonStrikerSquadMemberId) {
            this(ballNumber, control, runs, dismissal, dismissedSquadMemberId, strikerAfter, nonStrikerAfter,
                    bowlerSquadMemberId, strikerSquadMemberId, nonStrikerSquadMemberId, null, null, null);
        }
    }

    public record OversRequest(Integer overs) {
    }

    public record RepeatBowlerConfirmationRequest(int overNumber, boolean confirmed) {
    }

    public record ReasonRequest(String reason) {
    }

    public record SuperOverStartRequest(List<UUID> teamABatters, UUID teamABowler, List<UUID> teamBBatters,
                                        UUID teamBBowler) {
    }

    public record CorrectionProposeRequest(UUID deliveryId, Map<String, Object> proposedChange, String reason) {
    }

    public record CorrectionDecideRequest(boolean approve, Boolean approveVoid) {
    }

    public record ReplaceWinnerRequest(UUID newWinnerTeamId) {
    }

    public record SuperOverOutcomeRequest(int roundNumber, UUID winnerTeamId, boolean tiedAgain) {
    }

    public record ManOfTheMatchRequest(UUID squadMemberId) {
    }
}
