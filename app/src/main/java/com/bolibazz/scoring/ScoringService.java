package com.bolibazz.scoring;

import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.standings.StandingsService;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.ScoringDtos.BallRequest;
import com.bolibazz.scoring.ScoringDtos.TossRequest;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.scoring.rules.Ball;
import com.bolibazz.scoring.rules.BowlerEligibility;
import com.bolibazz.scoring.rules.Control;
import com.bolibazz.scoring.rules.CorrectionImpact;
import com.bolibazz.scoring.rules.DeliveryOutcome;
import com.bolibazz.scoring.rules.DeliveryOutcome.Derived;
import com.bolibazz.scoring.rules.InningsCompletion;
import com.bolibazz.scoring.rules.MatchResultCalculator;
import com.bolibazz.scoring.rules.RunCounting;
import com.bolibazz.scoring.rules.MatchResultCalculator.Outcome;
import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.tournament.IdempotencyRepository;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.viewer.TournamentEventService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Toss, ball-by-ball scoring, innings/match lifecycle (LLD §B.4). Scorer and organizer share every method here -
 * both {@code ScoringController} and {@code ScorerScoringController} call the same service (R1); the tournament id
 * is already resolved by the caller (organizer's {@code TournamentService.owned}, scorer's own {@code tournamentId()}).
 */
@Service
public class ScoringService {

    private final ScoringMatchRepository matches;
    private final DeliveryRepository deliveries;
    private final CorrectionRequestRepository corrections;
    private final IdempotencyRepository idempotency;
    private final FixtureService fixtures;
    private final StandingsService standings;
    private final SquadMemberRepository squadMembers;
    private final RulesRepository rulesRepo;
    private final MatchLineupRepository lineups;
    private final Audit audit;
    private final TournamentEventService events;

    public ScoringService(ScoringMatchRepository matches, DeliveryRepository deliveries,
                          CorrectionRequestRepository corrections, IdempotencyRepository idempotency,
                          FixtureService fixtures, StandingsService standings, SquadMemberRepository squadMembers,
                          RulesRepository rulesRepo, MatchLineupRepository lineups, Audit audit,
                          TournamentEventService events) {
        this.matches = matches;
        this.deliveries = deliveries;
        this.corrections = corrections;
        this.idempotency = idempotency;
        this.fixtures = fixtures;
        this.standings = standings;
        this.squadMembers = squadMembers;
        this.rulesRepo = rulesRepo;
        this.lineups = lineups;
        this.audit = audit;
        this.events = events;
    }

    /** The scorer's browser session, for the one-device rule (BR-ACC-03a); null when the organizer scores. */
    public record ScorerDevice(String sessionId, Integer credentialVersion) {
    }

    /** BR-ACC-03a: the scorer's session holds the match until it is suspended or the login is reset. */
    private void claim(UUID tid, UUID matchId, ScorerDevice device) {
        if (device != null) {
            matches.setScoringClaim(tid, matchId, device.sessionId(), device.credentialVersion());
        }
    }

    private void requireScorerAvailable(ScoringMatchRow match, ScorerDevice device) {
        if (device == null || (device.sessionId().equals(match.scoringSessionId())
                && device.credentialVersion().equals(match.scoringCredentialVersion()))) {
            return;
        }
        UUID tid = match.tournamentId();
        matches.lockScorerClaim(tid);
        matches.otherScorerLiveMatch(tid, match.id(), device.credentialVersion()).ifPresent(other -> {
            throw new ApiException(HttpStatus.CONFLICT, "SCORER_MATCH_IN_PROGRESS",
                    "Finish or suspend " + other + " first.");
        });
    }

    /** BR-ACC-03a: explicit cross-device takeover for an active scorer session. */
    @Transactional
    public ScoringMatchRow takeoverScoring(UUID tid, UUID matchId, Integer expectedVersion, Audit.Actor actor,
                                           UUID actorId, ScorerDevice device) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        if (expectedVersion != null) {
            requireVersion(m, expectedVersion);
        }
        if (!"LIVE".equals(m.status()) && !"SUPER_OVER".equals(m.status()) && !"INNINGS2_SUSPENDED".equals(m.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "MATCH_NOT_LIVE", "This match isn't live right now.");
        }
        requireScorerAvailable(m, device);
        claim(tid, matchId, device);
        audit.record(tid, actor, actorId, "SCORING_DEVICE_TAKEOVER", "match", matchId, null, Map.of());
        events.publish(tid, "MATCH", matchId, "SCORING_TAKEOVER", Map.of());
        return matches.find(tid, matchId).orElseThrow();
    }

    /** BR-MAT-06: before the toss the organizer may reduce the overs for both sides; NRR then uses the reduced quota. */
    @Transactional
    public ScoringMatchRow setOvers(UUID tid, UUID matchId, int expectedVersion, Integer overs, Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        requireVersion(m, expectedVersion);
        if (m.tossWonByTeamId() != null || !("SCHEDULED".equals(m.status()) || "LINEUPS_SET".equals(m.status()))) {
            throw ApiException.unprocessable("OVERS_LOCKED", "Overs can only be reduced before the toss.");
        }
        int max = rulesRepo.find(tid).orElseThrow().rules().oversPerSide();
        if (overs == null || overs < 1 || overs > max) {
            throw ApiException.unprocessable("OVERS_INVALID", "Choose between 1 and " + max + " overs per side.");
        }
        if (!matches.setOversOverride(tid, matchId, overs, expectedVersion)) {
            throw staleMatch(tid, matchId);
        }
        audit.record(tid, actor, actorId, "MATCH_OVERS_REDUCED", "match", matchId, null, Map.of("overs", overs));
        events.publish(tid, "MATCH", matchId, "OVERS_CHANGED", Map.of());
        return matches.find(tid, matchId).orElseThrow();
    }

    @Transactional
    public ScoringMatchRow startMatch(UUID tid, UUID matchId, int expectedVersion, TossRequest body, Audit.Actor actor,
                                      UUID actorId, ScorerDevice device) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        requireVersion(m, expectedVersion);
        if (!"LINEUPS_SET".equals(m.status())) {
            throw ApiException.unprocessable("TOSS_NOT_ALLOWED", "The lineup must be locked before the toss.");
        }
        if (body == null || body.wonByTeamId() == null
                || !("BAT".equals(body.decision()) || "BOWL".equals(body.decision()))) {
            throw ApiException.unprocessable("TOSS_INVALID", "Record who won the toss and their decision.");
        }
        if (!body.wonByTeamId().equals(m.homeTeamId()) && !body.wonByTeamId().equals(m.awayTeamId())) {
            throw ApiException.notFound("TEAM_NOT_FOUND", "That team isn't playing in this match.");
        }
        requireScorerAvailable(m, device);
        if (!matches.recordToss(tid, matchId, body.wonByTeamId(), body.decision(), null, expectedVersion)) {
            throw staleMatch(tid, matchId);
        }
        claim(tid, matchId, device);
        audit.record(tid, actor, actorId, "MATCH_TOSS_RECORDED", "match", matchId, null,
                Map.of("wonByTeamId", body.wonByTeamId(), "decision", body.decision()));
        events.publish(tid, "MATCH", matchId, "TOSS_RECORDED", Map.of());
        return matches.find(tid, matchId).orElseThrow();
    }

    @Transactional
    public ScoringMatchRow recordBall(UUID tid, UUID matchId, UUID idempotencyKey, BallRequest body,
                                      Audit.Actor actor, UUID actorId, ScorerDevice device) {
        if (idempotencyKey == null) {
            throw ApiException.unprocessable("IDEMPOTENCY_KEY_REQUIRED", "This request needs an Idempotency-Key header.");
        }
        if (body == null || body.control() == null || body.control().isBlank()) {
            throw ApiException.unprocessable("CONTROL_INVALID", "Choose a valid ball outcome.");
        }
        Control control;
        try {
            control = Control.valueOf(body.control().trim());
        } catch (IllegalArgumentException e) {
            throw ApiException.unprocessable("CONTROL_INVALID", "Choose a valid ball outcome.");
        }
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        if (device != null && m.scoringSessionId() != null && !m.scoringSessionId().equals(device.sessionId())
                && device.credentialVersion().equals(m.scoringCredentialVersion())) {
            throw new ApiException(HttpStatus.CONFLICT, "SCORED_ON_ANOTHER_DEVICE",
                    "This match is being scored on another device.");
        }
        String innings = m.currentInnings();
        boolean restoringInnings1 = "INNINGS2_SUSPENDED".equals(m.status());
        String legacyHash = idempotencyKey + "|" + body.ballNumber() + "|" + body.control() + "|" + body.runs()
                + "|" + body.dismissal() + "|" + body.dismissedSquadMemberId()
                + (body.fielderSquadMemberId() == null ? "" : "|" + body.fielderSquadMemberId());
        String requestHash = "ball|" + legacyHash + "|" + body.bowlerSquadMemberId()
                + "|" + body.strikerSquadMemberId() + "|" + body.nonStrikerSquadMemberId()
                + "|" + body.strikerAfter() + "|" + body.nonStrikerAfter() + "|" + body.specialBowlerPermission();
        boolean invalidRestoration = restoringInnings1 && !"1".equals(innings);
        boolean notLive = !restoringInnings1 && !"LIVE".equals(m.status()) && !"SUPER_OVER".equals(m.status());
        if (invalidRestoration || notLive || innings == null) {
            // The original write may have succeeded before the match changed phase.
            var previous = idempotency.find(actorId, idempotencyKey);
            if (previous.isPresent()) {
                return replayBall(m, previous.get(), requestHash, legacyHash);
            }
            if (invalidRestoration) {
                throw ApiException.unprocessable("INNINGS2_SUSPENDED",
                        "Innings 2 is suspended until the innings-1 correction is resolved.");
            }
            if (notLive) {
                throw new ApiException(HttpStatus.CONFLICT, "MATCH_NOT_LIVE", "This match isn't live right now.");
            }
            throw new ApiException(HttpStatus.CONFLICT, "SUPER_OVER_NOMINATION_REQUIRED",
                    "Nominate Super Over players before recording balls.");
        }
        if (!idempotency.claim(actorId, idempotencyKey, requestHash)) {
            IdempotencyRepository.Entry previous = idempotency.find(actorId, idempotencyKey).orElseThrow();
            return replayBall(m, previous, requestHash, legacyHash);
        }
        requireScorerAvailable(m, device);

        List<DeliveryRow> rows = deliveries.byMatchAndInnings(tid, matchId, innings);
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        // Guard against recording extra balls after a chase has succeeded or the 2nd innings is all out / overs complete.
        if (!restoringInnings1 && ("2".equals(innings) || (innings.startsWith("SO") && innings.endsWith("B")))) {
            String prevInn = "2".equals(innings) ? "1" : innings.substring(0, innings.length() - 1);
            int targetRuns = inningsRuns(tid, matchId, prevInn) + 1;
            int currentRuns = CorrectionImpact.recalculate(toBalls(rows)).runs();
            if (currentRuns >= targetRuns) {
                throw new ApiException(HttpStatus.CONFLICT, "TARGET_REACHED",
                        "The target has already been reached. Submit the scorecard to finish the match.");
            }
            int oversLimit = "2".equals(innings) ? m.oversLimit(rules) : 1;
            int lineupSize = "2".equals(innings) ? effectiveLineupSize(tid, m, "2") : 3;
            boolean lastBatter = "2".equals(innings) && Boolean.TRUE.equals(rules.lastBatterPlaysAlone());
            if (oversLimit > 0 && InningsCompletion.isInningsOver(
                    toBalls(rows), oversLimit, targetRuns, lineupSize, lastBatter)) {
                throw new ApiException(HttpStatus.CONFLICT, "INNINGS_COMPLETE",
                        "This innings is complete. Submit the scorecard to finish the match.");
            }
        }
        int nextSequence = rows.size() + 1;
        if (body.ballNumber() != nextSequence) {
            throw ApiException.unprocessable("STALE_BALL_NUMBER", "Someone else already scored this ball. Reload to see it.");
        }

        if (restoringInnings1) {
            int oversLimit = m.oversLimit(rules);
            int lineupSize = effectiveLineupSize(tid, m, "1");
            if (oversLimit > 0 && InningsCompletion.isInningsOver(
                    toBalls(rows), oversLimit, null, lineupSize, Boolean.TRUE.equals(rules.lastBatterPlaysAlone()))) {
                throw ApiException.unprocessable("INNINGS2_SUSPENDED",
                        "Innings 1 is complete; close innings 1 to resume innings 2.");
            }
        }
        UUID bowlingTeamId = body.bowlerSquadMemberId() == null ? null
                : squadMembers.find(tid, body.bowlerSquadMemberId()).map(SquadMemberRepository.MemberRow::teamId).orElse(null);
        int overNumber = currentOverNumber(rows);
        if (("1".equals(innings) || "2".equals(innings))
                && m.repeatBowlerTeamId() != null
                && BowlerEligibility.repeatBowlerOverNeedsConfirmation(m.repeatBowlerTeamId(), bowlingTeamId,
                        overNumber, m.oversLimit(rules))
                && !overNumberConfirmed(m, overNumber)) {
            throw ApiException.unprocessable("REPEAT_BOWLER_CONFIRMATION_REQUIRED",
                    "The batting side must confirm this over's bowler before the first ball.");
        }

        if (body.runs() != null && body.runs() < 0 || control == Control.RUNS && (body.runs() == null || body.runs() < 1)) {
            throw ApiException.unprocessable("RUNS_INVALID", "Enter the number of runs the batters completed (1 or more).");
        }
        boolean soloBatter = isSoloBatterAtCrease(rules, innings, rows, tid, m);
        Integer runs = body.runs();
        if (soloBatter && rules.soloRunCounting() == Rules.SoloRunCounting.PAIRS_ONLY
                && RunCounting.isCompletedRunControl(control) && runs != null) {
            runs = RunCounting.scoredRuns(runs, true);
        }
        String dismissal = body.dismissal();
        UUID dismissedId = body.dismissedSquadMemberId();
        if (control == Control.RETIRED_HURT) {
            if (dismissedId == null) {
                throw ApiException.unprocessable("RETIRED_HURT_BATTER_REQUIRED", "Choose which batter retired hurt.");
            }
            dismissal = "RETIRED_HURT";
        }
        Derived derived;
        try {
            derived = DeliveryOutcome.derive(control, runs, dismissal, m.freeHitPending());
        } catch (IllegalArgumentException e) {
            throw ApiException.unprocessable("BALL_INVALID", e.getMessage());
        }
        DeliveryRow prev = lastActive(rows);
        boolean newOver = prev == null || overNumber > prev.overNumber();
        if (prev != null && !newOver && body.bowlerSquadMemberId() != null
                && !prev.bowlerSquadMemberId().equals(body.bowlerSquadMemberId())) {
            throw ApiException.unprocessable("BOWLER_MID_OVER_CHANGE",
                    "The same bowler must finish the over before changing bowlers.");
        }
        boolean specialPermission = Boolean.TRUE.equals(body.specialBowlerPermission())
                || overNumberConfirmed(m, overNumber);
        if (newOver && body.bowlerSquadMemberId() != null && ("1".equals(innings) || "2".equals(innings))) {
            List<Ball> innBalls = toBalls(rows);
            if (!BowlerEligibility.canBowl(body.bowlerSquadMemberId(), innBalls)) {
                throw ApiException.unprocessable("BOWLER_CONSECUTIVE_OVERS",
                        "The same bowler can't bowl two overs in a row. Pick a different bowler for this over.");
            }
            if (!specialPermission && !BowlerEligibility.canBowlWithinPattern(
                    body.bowlerSquadMemberId(), innBalls, rules.bowlingPatternType(), rules.bowlingPattern())) {
                throw ApiException.unprocessable("BOWLER_OVER_LIMIT_REACHED",
                        "This bowler has already completed their allowed overs. Pick a fresh bowler or enable special permission.");
            }
            if (Boolean.TRUE.equals(body.specialBowlerPermission()) && !BowlerEligibility.canBowlWithinPattern(
                    body.bowlerSquadMemberId(), innBalls, rules.bowlingPatternType(), rules.bowlingPattern())) {
                audit.record(tid, actor, actorId, "SPECIAL_BOWLER_PERMISSION_USED", "match", matchId, null,
                        Map.of("innings", innings, "over", overNumber, "bowlerId", body.bowlerSquadMemberId()));
            }
        }
        // BR-SCO-12: the server decides who faces. Only a wicket/retired-hurt (incoming batter) or the first ball takes the client's pair.
        UUID striker = body.strikerSquadMemberId();
        UUID nonStriker = body.nonStrikerSquadMemberId();
        if (prev != null && prev.dismissedSquadMemberId() == null) {
            UUID[] ends = ScoringViewService.nextEnds(prev, soloBatter);
            striker = ends[0];
            nonStriker = ends[1];
        }
        if (striker != null && striker.equals(nonStriker)) {
            throw ApiException.unprocessable("DUPLICATE_BATTER", "Striker and non-striker must be different players.");
        }
        if (derived.wicketFalls()) {
            if (dismissedId == null) {
                dismissedId = striker;
            }
            if (dismissedId == null) {
                throw ApiException.unprocessable("DISMISSED_BATTER_REQUIRED", "Choose which batter was dismissed.");
            }
            boolean isStrikerOnly = control == Control.BOX_OUT
                    || "CAUGHT".equals(dismissal) || "BOWLED".equals(dismissal) || "STUMPED".equals(dismissal) || "BOX_OUT".equals(dismissal);
            if (isStrikerOnly && !dismissedId.equals(striker)) {
                throw ApiException.unprocessable("NON_STRIKER_NOT_ELIGIBLE",
                        "A non-striker can't be " + dismissal.toLowerCase().replace('_', ' ') + ". Only the striker can.");
            }
        } else if (control == Control.RETIRED_HURT && soloBatter) {
            throw ApiException.unprocessable("RETIRED_HURT_NOT_ALLOWED", "The last batter can't retire hurt.");
        } else if (control != Control.RETIRED_HURT) {
            dismissedId = null;
            dismissal = null;
        }
        UUID fielder = body.fielderSquadMemberId();
        if ("CAUGHT".equals(dismissal) || "STUMPED".equals(dismissal)) {
            if (fielder == null || ("STUMPED".equals(dismissal) && fielder.equals(body.bowlerSquadMemberId()))) {
                throw ApiException.unprocessable("FIELDER_REQUIRED", "CAUGHT".equals(dismissal)
                        ? "Choose the catcher." : "Choose a wicketkeeper other than the bowler.");
            }
            UUID fieldingTeam = ScoringViewService.bowlingTeamId(m, innings);
            var lineup = lineups.byMatchAndTeam(tid, matchId, fieldingTeam);
            if (lineup.stream().noneMatch(row -> fielder.equals(row.squadMemberId()))
                    || lineup.stream().noneMatch(row -> row.squadMemberId().equals(body.bowlerSquadMemberId()))) {
                throw ApiException.notFound("FIELDER_NOT_FOUND", "Choose players from the fielding lineup.");
            }
        } else if (fielder != null) {
            throw ApiException.unprocessable("FIELDER_INVALID", "Only catches and stumpings need a fielder.");
        }
        int ballInOver = currentBallInOver(rows, derived.legalBall());
        int sequence = deliveries.nextSequence(tid, matchId, innings);
        boolean confirmedThisOver = m.repeatBowlerConfirmedOver() != null && m.repeatBowlerConfirmedOver() == overNumber;
        boolean freeHitNext = derived.freeHitNext() && !Boolean.FALSE.equals(rules.freeHit());
        boolean keepStrike = Boolean.TRUE.equals(body.keepStrike()) && control == Control.NO_BALL;
        deliveries.insert(Ids.newId(), tid, matchId, innings, overNumber, ballInOver, sequence,
                body.bowlerSquadMemberId(), striker, nonStriker,
                control.name(), derived.batterRuns(), derived.extraRuns(), derived.legalBall(), freeHitNext,
                dismissedId, dismissal, confirmedThisOver, actor.name(), fielder, keepStrike);
        claim(tid, matchId, device);
        matches.setFreeHitPending(tid, matchId, freeHitNext);
        advanceInningsIfComplete(tid, m, innings, rules, actor, actorId);
        idempotency.complete(actorId, idempotencyKey, matchId, 200);
        events.publish(tid, "MATCH", matchId, "BALL_RECORDED", Map.of("innings", innings));
        return matches.find(tid, matchId).orElseThrow();
    }

    private static ScoringMatchRow replayBall(ScoringMatchRow match, IdempotencyRepository.Entry previous,
                                              String requestHash, String legacyHash) {
        // For scoring writes, the idempotency entry stores the match ID as the resulting resource ID.
        if (!match.id().equals(previous.tournamentId())
                || !(previous.requestHash().equals(requestHash) || previous.requestHash().equals(legacyHash))) {
            throw ApiException.unprocessable("IDEMPOTENCY_KEY_REUSED",
                    "This request key was already used for a different ball. Reload and try again.");
        }
        return match;
    }

    /**
     * C-71 / BR-COR-03c (LLD §B.4): closes restored innings 1 after an {@code INNINGS2_SUSPENDED} correction
     * and resumes innings 2 from its existing deliveries without discarding them.
     */
    @Transactional
    public ScoringMatchRow closeInnings1Again(UUID tid, UUID matchId, int expectedVersion, Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        requireVersion(m, expectedVersion);
        if (!"INNINGS2_SUSPENDED".equals(m.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_INNINGS2_SUSPENDED",
                    "Innings 2 is not suspended.");
        }
        if (corrections.pendingForMatch(tid, matchId).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "CORRECTION_PENDING",
                    "Resolve the pending correction before closing innings 1.");
        }
        if (!matches.setStatusAndCurrentInnings(tid, matchId, "LIVE", "2", expectedVersion)) {
            throw staleMatch(tid, matchId);
        }
        matches.setFreeHitPending(tid, matchId, false);
        matches.clearRepeatBowlerConfirmedOver(tid, matchId);
        audit.record(tid, actor, actorId, "INNINGS1_CLOSED_INNINGS2_RESUMED", "match", matchId, null, Map.of());
        return matches.find(tid, matchId).orElseThrow();
    }

    /**
     * Manual fallback to end the current innings early (1 -> 2, 2 -> match outcome, SO<n> -> SO<n>B).
     * Automatic completion runs on every ball in {@link #recordBall}; this covers early declarations or demos.
     */
    @Transactional
    public ScoringMatchRow endInnings(UUID tid, UUID matchId, int expectedVersion, Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        requireVersion(m, expectedVersion);
        if (!"LIVE".equals(m.status()) && !"SUPER_OVER".equals(m.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "MATCH_NOT_LIVE", "This match isn't live right now.");
        }
        String innings = m.currentInnings();
        if ("1".equals(innings)) {
            transitionToInnings2(tid, matchId, "INNINGS_ENDED_MANUALLY", actor, actorId);
        } else if ("2".equals(innings)) {
            Rules rules = rulesRepo.find(tid).orElseThrow().rules();
            resolveNormalInnings2Outcome(tid, m, rules, true, actor, actorId);
        } else if (innings != null && innings.startsWith("SO") && !innings.endsWith("B")) {
            transitionToSuperOverSecondTurn(tid, matchId, innings, "SUPER_OVER_TURN_ENDED_MANUALLY", actor, actorId);
        } else {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_INNINGS_TRANSITION",
                    "This innings cannot be transitioned manually right now.");
        }
        return matches.find(tid, matchId).orElseThrow();
    }

    @Transactional
    public ScoringMatchRow confirmRepeatBowler(UUID tid, UUID matchId, int expectedVersion, int overNumber,
                                               boolean confirmed, Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        requireVersion(m, expectedVersion);
        if (confirmed) {
            matches.setRepeatBowlerConfirmedOver(tid, matchId, overNumber);
            audit.record(tid, actor, actorId, "REPEAT_BOWLER_CONFIRMED", "match", matchId, null, Map.of("over", overNumber));
            return matches.find(tid, matchId).orElseThrow();
        }
        // Decline -> walkover for the batting side present at that point (BR-WDR-07, R4). The present team is
        // whichever side isn't the one short of bowlers.
        UUID presentTeamId = m.homeTeamId() != null && !m.homeTeamId().equals(m.repeatBowlerTeamId())
                ? m.homeTeamId() : m.awayTeamId();
        fixtures.walkoverFromScoring(tid, matchId, presentTeamId, "Repeat-bowler confirmation declined.");
        audit.record(tid, actor, actorId, "REPEAT_BOWLER_DECLINED_WALKOVER", "match", matchId, null, Map.of("over", overNumber));
        return matches.find(tid, matchId).orElseThrow();
    }

    /**
     * A plain "team didn't show" walkover triggered directly by the scorer (BR-INT-05), reusing R4's internal
     * {@code FixtureService.walkoverFromScoring} - the same path C-69's declined repeat-bowler confirmation uses.
     * Both {@code ScoringController} and {@code ScorerScoringController} call this one method (R1).
     */
    @Transactional
    public ScoringMatchRow walkover(UUID tid, UUID matchId, int expectedVersion, UUID presentTeamId, String reason,
                                    Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        requireVersion(m, expectedVersion);
        if ("OFFICIAL".equals(m.status()) || "WALKOVER".equals(m.status()) || "ABANDONED_BOTH_ABSENT".equals(m.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "MATCH_ALREADY_DECIDED",
                    "This match already has an official outcome.");
        }
        fixtures.walkoverFromScoring(tid, matchId, presentTeamId, reason);
        var walkoverAfter = new java.util.LinkedHashMap<String, Object>();
        walkoverAfter.put("presentTeamId", presentTeamId);
        walkoverAfter.put("reason", reason == null ? "" : reason);
        audit.record(tid, actor, actorId, "MATCH_WALKOVER_RECORDED", "match", matchId, null, walkoverAfter);
        standings.onResultOfficial(tid, matchId);
        return matches.find(tid, matchId).orElseThrow();
    }

    @Transactional
    public ScoringMatchRow suspend(UUID tid, UUID matchId, int expectedVersion, String reason, Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        requireVersion(m, expectedVersion);
        if (!"LIVE".equals(m.status()) && !"SUPER_OVER".equals(m.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_LIVE", "Only a live match can be suspended.");
        }
        if (!matches.setStatus(tid, matchId, "SUSPENDED", expectedVersion)) {
            throw staleMatch(tid, matchId);
        }
        matches.setScoringClaim(tid, matchId, null, null);
        audit.record(tid, actor, actorId, "MATCH_SUSPENDED", "match", matchId, null, Map.of("reason", reason == null ? "" : reason));
        events.publish(tid, "MATCH", matchId, "MATCH_SUSPENDED", Map.of());
        return matches.find(tid, matchId).orElseThrow();
    }

    @Transactional
    public ScoringMatchRow resume(UUID tid, UUID matchId, int expectedVersion, Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        requireVersion(m, expectedVersion);
        if (!"SUSPENDED".equals(m.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_SUSPENDED", "This match isn't suspended.");
        }
        if (!matches.setStatus(tid, matchId, "LIVE", expectedVersion)) {
            throw staleMatch(tid, matchId);
        }
        audit.record(tid, actor, actorId, "MATCH_RESUMED", "match", matchId, null, null);
        events.publish(tid, "MATCH", matchId, "MATCH_RESUMED", Map.of());
        return matches.find(tid, matchId).orElseThrow();
    }

    /** BR-INT-03: abandonment *is* the approval - straight to OFFICIAL, excluded from NRR by `result_type`. */
    @Transactional
    public ScoringMatchRow abandon(UUID tid, UUID matchId, int expectedVersion, String reason, Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        requireVersion(m, expectedVersion);
        if ("OFFICIAL".equals(m.status()) || "WALKOVER".equals(m.status())
                || "ABANDONED_BOTH_ABSENT".equals(m.status()) || "ABANDONED".equals(m.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "MATCH_ALREADY_DECIDED",
                    "This match already has an official outcome.");
        }
        UUID winner = m.winnerTeamId();
        if (winner == null && isKnockoutOrPlayoff(m.stage()) && m.homeTeamId() != null) {
            winner = m.homeTeamId();
        }
        if (!matches.setStatusAndResult(tid, matchId, "OFFICIAL", "ABANDONED", winner, expectedVersion)) {
            throw staleMatch(tid, matchId);
        }
        if (winner != null && isKnockoutOrPlayoff(m.stage())) {
            fixtures.advanceWinner(tid, matchId, winner);
        }
        audit.record(tid, actor, actorId, "MATCH_ABANDONED", "match", matchId, null, Map.of("reason", reason == null ? "" : reason));
        standings.onResultOfficial(tid, matchId);
        return matches.find(tid, matchId).orElseThrow();
    }

    @Transactional
    public ScoringMatchRow submitScorecard(UUID tid, UUID matchId, int expectedVersion, Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        requireVersion(m, expectedVersion);
        if (corrections.pendingForMatch(tid, matchId).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "CORRECTION_PENDING",
                    "Resolve the pending correction before submitting the scorecard.");
        }
        if ("SUPER_OVER".equals(m.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "SUPER_OVER_OUTCOME_REQUIRED",
                    "Record the Super Over outcome before submitting the scorecard.");
        }
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        if ("2".equals(m.currentInnings()) && m.resultType() == null && m.winnerTeamId() == null) {
            resolveNormalInnings2Outcome(tid, m, rules, true, actor, actorId);
            m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
            if ("SUPER_OVER".equals(m.status())) {
                return m;
            }
            expectedVersion = m.version();
        }
        if (m.winnerTeamId() == null && !allowsNoWinner(m.resultType(), m.tieResolution())) {
            if (isKnockoutOrPlayoff(m.stage())) {
                throw new ApiException(HttpStatus.CONFLICT, "WINNER_REQUIRED",
                        "A knockout or playoff match must have a winner before submitting the scorecard.");
            }
            if (!"2".equals(m.currentInnings())) {
                throw new ApiException(HttpStatus.CONFLICT, "WINNER_REQUIRED",
                        "Complete innings 2 (or abandon/walkover the match) before submitting the scorecard.");
            }
        }
        boolean requireApproval = !Boolean.FALSE.equals(rules.requireOrganizerResultApproval());
        if (!requireApproval) {
            if (!matches.setStatus(tid, matchId, "OFFICIAL", expectedVersion)) {
                throw staleMatch(tid, matchId);
            }
            audit.record(tid, actor, actorId, "SCORECARD_SUBMITTED_AUTO_OFFICIAL", "match", matchId, null, Map.of());
            events.publish(tid, "MATCH", matchId, "RESULT_OFFICIAL", Map.of());
            standings.onResultOfficial(tid, matchId);
            return matches.find(tid, matchId).orElseThrow();
        }
        if (!matches.setStatus(tid, matchId, "AWAITING_CONFIRMATION", expectedVersion)) {
            throw staleMatch(tid, matchId);
        }
        audit.record(tid, actor, actorId, "SCORECARD_SUBMITTED", "match", matchId, null, null);
        events.publish(tid, "MATCH", matchId, "SCORECARD_SUBMITTED", Map.of());
        return matches.find(tid, matchId).orElseThrow();
    }

    @Transactional
    public ScoringMatchRow returnScorecard(UUID tid, UUID matchId, int expectedVersion, String reason, Audit.Actor actor,
                                           UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        requireVersion(m, expectedVersion);
        if (!"AWAITING_CONFIRMATION".equals(m.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_AWAITING_CONFIRMATION",
                    "Only a submitted scorecard can be returned.");
        }
        if (!matches.setStatus(tid, matchId, "RETURNED", expectedVersion)) {
            throw staleMatch(tid, matchId);
        }
        audit.record(tid, actor, actorId, "SCORECARD_RETURNED", "match", matchId, null, Map.of("reason", reason == null ? "" : reason));
        events.publish(tid, "MATCH", matchId, "SCORECARD_RETURNED", Map.of());
        return matches.find(tid, matchId).orElseThrow();
    }

    @Transactional
    public ScoringMatchRow confirmResult(UUID tid, UUID matchId, int expectedVersion, Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        requireVersion(m, expectedVersion);
        if (!"AWAITING_CONFIRMATION".equals(m.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_AWAITING_CONFIRMATION",
                    "Submit the scorecard before confirming the result.");
        }
        UUID winner = m.winnerTeamId();
        String resultType = m.resultType() != null ? m.resultType()
                : (m.tieResolution() != null ? m.tieResolution() : "NORMAL");
        String tieResolution = m.tieResolution();
        if ("2".equals(m.currentInnings()) && winner == null && !"ABANDONED".equals(resultType)
                && !"WALKOVER".equals(resultType) && !"SHARED_POINT".equals(resultType)
                && !"HIGHER_SEED".equals(tieResolution) && !"RANDOM_DRAW".equals(tieResolution)) {
            Rules rules = rulesRepo.find(tid).orElseThrow().rules();
            Outcome computed = computeNormalOutcome(tid, m, rules, false);
            winner = computed.winnerTeamId();
            resultType = computed.resultType();
            tieResolution = computed.tieResolution();
            if (tieResolution != null) {
                matches.setTieResolution(tid, matchId, tieResolution);
                expectedVersion++;
            }
        }
        if (winner == null && !allowsNoWinner(resultType, tieResolution)) {
            if ("SUPER_OVER".equals(m.status()) || (m.currentInnings() != null && m.currentInnings().startsWith("SO"))) {
                throw new ApiException(HttpStatus.CONFLICT, "SUPER_OVER_OUTCOME_REQUIRED",
                        "Record the Super Over outcome before confirming the official result.");
            }
            if (isKnockoutOrPlayoff(m.stage())) {
                throw new ApiException(HttpStatus.CONFLICT, "WINNER_REQUIRED",
                        "A knockout or playoff match must have a winner before confirming the official result.");
            }
            throw new ApiException(HttpStatus.CONFLICT, "WINNER_REQUIRED",
                    "A match result needs a winner before confirming it as Official. Use Abandon, Walkover, or complete innings 2.");
        }
        if (!matches.setStatusAndResult(tid, matchId, "OFFICIAL", resultType, winner, expectedVersion)) {
            throw staleMatch(tid, matchId);
        }
        if (winner != null && ("KNOCKOUT".equals(m.stage()) || "PLAYOFF".equals(m.stage()))) {
            fixtures.advanceWinner(tid, matchId, winner);
        }
        audit.record(tid, actor, actorId, "MATCH_RESULT_CONFIRMED", "match", matchId, null, null);
        standings.onResultOfficial(tid, matchId);
        return matches.find(tid, matchId).orElseThrow();
    }

    /** C-79: organizer sets or clears (null) a manual Man of the Match override for an awaiting/Official match. */
    @Transactional
    public ScoringMatchRow setManOfTheMatch(UUID tid, UUID matchId, int expectedVersion, UUID squadMemberId,
                                            Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        requireVersion(m, expectedVersion);
        if (!"OFFICIAL".equals(m.status()) && !"AWAITING_CONFIRMATION".equals(m.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "MOM_NOT_ALLOWED",
                    "Man of the Match can only be set once the match is awaiting confirmation or Official.");
        }
        if (squadMemberId != null) {
            SquadMemberRepository.MemberRow member = squadMembers.find(tid, squadMemberId)
                    .orElseThrow(() -> ApiException.notFound("SQUAD_MEMBER_NOT_FOUND", "Player not found."));
            boolean playsInMatch = member.teamId().equals(m.homeTeamId()) || member.teamId().equals(m.awayTeamId());
            if (!playsInMatch) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_MOM_PLAYER",
                        "Choose a player from one of the two teams playing in this match.");
            }
        }
        if (!matches.setManOfTheMatch(tid, matchId, squadMemberId, expectedVersion)) {
            throw staleMatch(tid, matchId);
        }
        audit.record(tid, actor, actorId,
                squadMemberId == null ? "MAN_OF_THE_MATCH_CLEARED" : "MAN_OF_THE_MATCH_SET",
                "match", matchId, null,
                squadMemberId == null ? Map.of() : Map.of("squadMemberId", squadMemberId.toString()));
        events.publish(tid, "MATCH", matchId, "SCORING_UPDATED", Map.of());
        return matches.find(tid, matchId).orElseThrow();
    }

    // ---------------------------------------------------------------- helpers

    private void advanceInningsIfComplete(UUID tid, ScoringMatchRow m, String innings, Rules rules,
                                          Audit.Actor actor, UUID actorId) {
        if ("INNINGS2_SUSPENDED".equals(m.status())) {
            // C-71 / LLD §B.4: keep INNINGS2_SUSPENDED until closeInnings1Again explicitly clears it.
            return;
        }
        List<Ball> innBalls = toBalls(deliveries.byMatchAndInnings(tid, m.id(), innings));
        boolean lastBatterPlaysAlone = Boolean.TRUE.equals(rules.lastBatterPlaysAlone());
        if ("1".equals(innings)) {
            int oversLimit = m.oversLimit(rules);
            int lineupSize = effectiveLineupSize(tid, m, "1");
            if (oversLimit > 0 && InningsCompletion.isInningsOver(innBalls, oversLimit, null, lineupSize, lastBatterPlaysAlone)) {
                transitionToInnings2(tid, m.id(), "INNINGS_1_COMPLETED", actor, actorId);
            }
            return;
        }
        if ("2".equals(innings)) {
            int oversLimit = m.oversLimit(rules);
            int inn1Runs = inningsRuns(tid, m.id(), "1");
            int lineupSize = effectiveLineupSize(tid, m, "2");
            if (oversLimit > 0 && InningsCompletion.isInningsOver(
                    innBalls, oversLimit, inn1Runs + 1, lineupSize, lastBatterPlaysAlone)) {
                resolveNormalInnings2Outcome(tid, m, rules, true, actor, actorId);
            }
            return;
        }
        if (innings.startsWith("SO") && !innings.endsWith("B")) {
            if (InningsCompletion.isInningsOver(innBalls, 1, null, 3, false)) {
                transitionToSuperOverSecondTurn(tid, m.id(), innings, "SUPER_OVER_TURN_1_COMPLETED", actor, actorId);
            }
            return;
        }
        if (innings.startsWith("SO") && innings.endsWith("B")) {
            String firstSo = innings.substring(0, innings.length() - 1);
            int target = inningsRuns(tid, m.id(), firstSo) + 1;
            if (InningsCompletion.isInningsOver(innBalls, 1, target, 3, false)) {
                matches.setFreeHitPending(tid, m.id(), false);
            }
        }
    }

    private void transitionToInnings2(UUID tid, UUID matchId, String auditEvent, Audit.Actor actor, UUID actorId) {
        matches.setCurrentInnings(tid, matchId, "2");
        matches.setFreeHitPending(tid, matchId, false);
        matches.clearRepeatBowlerConfirmedOver(tid, matchId);
        audit.record(tid, actor, actorId, auditEvent, "match", matchId, null, Map.of());
    }

    private void transitionToSuperOverSecondTurn(UUID tid, UUID matchId, String currentInnings, String auditEvent,
                                                 Audit.Actor actor, UUID actorId) {
        matches.setCurrentInnings(tid, matchId, currentInnings + "B");
        matches.setFreeHitPending(tid, matchId, false);
        matches.clearRepeatBowlerConfirmedOver(tid, matchId);
        audit.record(tid, actor, actorId, auditEvent, "match", matchId, null, Map.of("innings", currentInnings));
    }

    private void resolveNormalInnings2Outcome(UUID tid, ScoringMatchRow m, Rules rules, boolean canPlayFurther,
                                              Audit.Actor actor, UUID actorId) {
        matches.setFreeHitPending(tid, m.id(), false);
        Outcome outcome = computeNormalOutcome(tid, m, rules, canPlayFurther);
        if (outcome.needsSuperOver()) {
            matches.enterSuperOverWaitingForNomination(tid, m.id());
            audit.record(tid, actor, actorId, "MATCH_TIED_SUPER_OVER", "match", m.id(), null, Map.of());
            return;
        }
        matches.setResultAndTieResolution(tid, m.id(), outcome.resultType(), outcome.tieResolution(), outcome.winnerTeamId());
        audit.record(tid, actor, actorId, "INNINGS_2_COMPLETED", "match", m.id(), null,
                Map.of("resultType", outcome.resultType()));
    }

    Outcome computeNormalOutcome(UUID tid, ScoringMatchRow m, Rules rules, boolean canPlayFurther) {
        int inn1Runs = inningsRuns(tid, m.id(), "1");
        int inn2Runs = inningsRuns(tid, m.id(), "2");
        UUID firstBatting = ScoringViewService.battingTeamId(m, "1");
        UUID secondBatting = ScoringViewService.battingTeamId(m, "2");
        return MatchResultCalculator.resolve(
                inn1Runs, inn2Runs, firstBatting, secondBatting, rules.tiePolicy(), m.stage(), canPlayFurther);
    }

    private int inningsRuns(UUID tid, UUID matchId, String innings) {
        return CorrectionImpact.recalculate(toBalls(deliveries.byMatchAndInnings(tid, matchId, innings))).runs();
    }

    private int effectiveLineupSize(UUID tid, ScoringMatchRow m, String innings) {
        UUID battingTeam = ScoringViewService.battingTeamId(m, innings);
        int size = battingTeam == null ? 0 : lineups.byMatchAndTeam(tid, m.id(), battingTeam).size();
        // Guard against unit/test setups without lineup rows so 0 wickets doesn't look all-out on ball 1.
        return size >= 2 ? size : Integer.MAX_VALUE;
    }

    private boolean isSoloBatterAtCrease(Rules rules, String innings, List<DeliveryRow> rows, UUID tid,
                                          ScoringMatchRow match) {
        if (!Boolean.TRUE.equals(rules.lastBatterPlaysAlone()) || !"1".equals(innings) && !"2".equals(innings)) {
            return false;
        }
        int lineupSize = effectiveLineupSize(tid, match, innings);
        long wickets = rows.stream().filter(row -> !row.voided() && row.dismissedSquadMemberId() != null
                && !"RETIRED_HURT".equals(row.outcome())).count();
        return lineupSize != Integer.MAX_VALUE && wickets == lineupSize - 1L;
    }

    List<Ball> toBalls(List<DeliveryRow> rows) {
        return rows.stream().map(ScoringService::toBall).toList();
    }

    public static Ball toBall(DeliveryRow r) {
        return new Ball(r.id(), r.innings(), r.overNumber(), r.ballInOver(), r.sequence(), r.bowlerSquadMemberId(),
                r.strikerSquadMemberId(), r.nonStrikerSquadMemberId(), Control.valueOf(r.outcome()), r.runsBatter(),
                r.runsExtra(), r.isLegal(), r.freeHit(), r.dismissedSquadMemberId(), r.dismissalType(),
                r.repeatBowlerConfirmed(), r.voided(), r.fielderSquadMemberId());
    }

    private static DeliveryRow lastActive(List<DeliveryRow> rows) {
        for (int i = rows.size() - 1; i >= 0; i--) {
            if (!rows.get(i).voided()) {
                return rows.get(i);
            }
        }
        return null;
    }

    private static int currentOverNumber(List<DeliveryRow> rows) {
        DeliveryRow last = lastActive(rows);
        if (last == null) {
            return 1;
        }
        int over = last.overNumber();
        long legalInOver = rows.stream().filter(d -> !d.voided() && d.overNumber() == over && d.isLegal()).count();
        return legalInOver >= 6 ? over + 1 : over;
    }

    private static int currentBallInOver(List<DeliveryRow> rows, boolean legal) {
        DeliveryRow last = lastActive(rows);
        if (last == null) {
            return legal ? 1 : 0;
        }
        int over = last.overNumber();
        int legalInOver = (int) rows.stream().filter(d -> !d.voided() && d.overNumber() == over && d.isLegal()).count();
        boolean startingNewOver = legalInOver >= 6;
        if (!legal) {
            return startingNewOver ? 0 : legalInOver;
        }
        return startingNewOver ? 1 : legalInOver + 1;
    }

    private static boolean overNumberConfirmed(ScoringMatchRow m, int overNumber) {
        return m.repeatBowlerConfirmedOver() != null && m.repeatBowlerConfirmedOver() == overNumber;
    }

    private static boolean isKnockoutOrPlayoff(String stage) {
        return "KNOCKOUT".equals(stage) || "PLAYOFF".equals(stage);
    }

    private static boolean allowsNoWinner(String resultType, String tieResolution) {
        return "ABANDONED".equals(resultType)
                || "ABANDONED_BOTH_ABSENT".equals(resultType)
                || "SHARED_POINT".equals(resultType)
                || "WALKOVER".equals(resultType)
                || "HIGHER_SEED".equals(tieResolution)
                || "RANDOM_DRAW".equals(tieResolution);
    }

    /** AGENTS rule 7: updates need If-Match. Checked up front so a stale screen fails before any write is attempted. */
    static void requireVersion(ScoringMatchRow m, int expectedVersion) {
        if (m.version() != expectedVersion) {
            throw new ApiException(HttpStatus.CONFLICT, "STALE_MATCH",
                    "Someone changed this match in another tab. Reload to see it.", List.of(),
                    Map.of("currentVersion", m.version()));
        }
    }

    static ApiException matchNotFound() {
        return ApiException.notFound("MATCH_NOT_FOUND", "Match not found.");
    }

    private ApiException staleMatch(UUID tid, UUID matchId) {
        return new ApiException(HttpStatus.CONFLICT, "STALE_MATCH", "Someone changed this match in another tab. Reload to see it.",
                List.of(), Map.of("currentVersion", matches.find(tid, matchId).orElseThrow().version()));
    }
}
