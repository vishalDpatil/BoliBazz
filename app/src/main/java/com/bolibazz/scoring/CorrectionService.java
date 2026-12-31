package com.bolibazz.scoring;

import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.standings.StandingsService;
import com.bolibazz.scoring.CorrectionRequestRepository.CorrectionRow;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.ScoringDtos.CorrectionRequestView;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.scoring.rules.Ball;
import com.bolibazz.scoring.rules.Control;
import com.bolibazz.scoring.rules.CorrectionImpact;
import com.bolibazz.scoring.rules.CorrectionImpact.Classification;
import com.bolibazz.scoring.rules.DeliveryOutcome;
import com.bolibazz.scoring.rules.DeliveryOutcome.Derived;
import com.bolibazz.scoring.rules.MatchResultCalculator;
import com.bolibazz.scoring.rules.RunCounting;
import com.bolibazz.scoring.rules.MatchResultCalculator.Outcome;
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
import tools.jackson.databind.json.JsonMapper;

/**
 * Corrections and official-result review (LLD §B.4, BR-COR-01 to 08). A live-match proposal does not change
 * {@code match.status} (contract R7); only {@link #reopenOfficialResult} sets {@code UNDER_CORRECTION}.
 */
@Service
public class CorrectionService {

    private final CorrectionRequestRepository corrections;
    private final DeliveryRepository deliveries;
    private final ScoringMatchRepository matches;
    private final FixtureService fixtures;
    private final StandingsService standings;
    private final RulesRepository rulesRepo;
    private final MatchLineupRepository lineups;
    private final IdempotencyRepository idempotency;
    private final Audit audit;
    private final JsonMapper json;
    private final TournamentEventService events;

    public CorrectionService(CorrectionRequestRepository corrections, DeliveryRepository deliveries,
                             ScoringMatchRepository matches, FixtureService fixtures, StandingsService standings,
                             RulesRepository rulesRepo, MatchLineupRepository lineups, IdempotencyRepository idempotency,
                             Audit audit, JsonMapper json, TournamentEventService events) {
        this.corrections = corrections;
        this.deliveries = deliveries;
        this.matches = matches;
        this.fixtures = fixtures;
        this.standings = standings;
        this.rulesRepo = rulesRepo;
        this.lineups = lineups;
        this.idempotency = idempotency;
        this.audit = audit;
        this.json = json;
        this.events = events;
    }

    /** AGENTS rule 7: a create needs Idempotency-Key, same pattern as {@code ScoringService.recordBall}. */
    @Transactional
    public CorrectionRequestView propose(UUID tid, UUID matchId, UUID idempotencyKey, UUID deliveryId,
                                        Map<String, Object> proposedChange, String reason, String proposedBy,
                                        Audit.Actor actor, UUID actorId) {
        if (idempotencyKey == null) {
            throw ApiException.unprocessable("IDEMPOTENCY_KEY_REQUIRED", "This request needs an Idempotency-Key header.");
        }
        String hash = idempotencyKey + "|" + matchId + "|" + deliveryId + "|" + proposedChange + "|" + reason;
        if (!idempotency.claim(actorId, idempotencyKey, hash)) {
            IdempotencyRepository.Entry previous = idempotency.find(actorId, idempotencyKey).orElseThrow();
            if (!previous.requestHash().equals(hash)) {
                throw ApiException.unprocessable("IDEMPOTENCY_KEY_REUSED",
                        "This request key was already used for a different request. Reload and try again.");
            }
            // Retried identical request: already recorded, return the correction created the first time.
            return view(corrections.find(tid, previous.tournamentId()).orElseThrow(), null);
        }
        if (corrections.pendingForMatch(tid, matchId).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "CORRECTION_ALREADY_PENDING",
                    "A correction is already pending for this match.");
        }
        if (reason == null || reason.isBlank()) {
            throw ApiException.unprocessable("CORRECTION_REASON_REQUIRED", "A reason is required.");
        }
        DeliveryRow delivery = deliveries.find(tid, deliveryId)
                .filter(d -> matchId.equals(d.matchId()))
                .orElseThrow(() -> ApiException.notFound("DELIVERY_NOT_FOUND", "Delivery not found."));
        ScoringMatchRow match = matches.find(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        boolean normalLiveCorrection = !"UNDER_CORRECTION".equals(match.status())
                && !"RETURNED".equals(match.status())
                && !"OFFICIAL".equals(match.status());
        if (normalLiveCorrection) {
            List<DeliveryRow> active = deliveries.byMatch(tid, matchId).stream()
                    .filter(d -> !d.voided())
                    .toList();
            int fromIndex = Math.max(0, active.size() - 5);
            boolean withinLastFive = active.subList(fromIndex, active.size()).stream()
                    .anyMatch(d -> d.id().equals(deliveryId));
            if (!withinLastFive) {
                throw ApiException.unprocessable("CORRECTION_WINDOW_EXPIRED",
                        "Only the latest 5 deliveries can be corrected through the normal interface.");
            }
        }
        Map<String, Object> original = Map.of("control", delivery.outcome(), "runsBatter", delivery.runsBatter(),
                "runsExtra", delivery.runsExtra(), "isLegal", delivery.isLegal(),
                "dismissedSquadMemberId", String.valueOf(delivery.dismissedSquadMemberId()),
                "dismissalType", String.valueOf(delivery.dismissalType()));
        UUID id = Ids.newId();
        corrections.insert(id, tid, matchId, deliveryId, original, proposedChange, reason.trim(), proposedBy);
        idempotency.complete(actorId, idempotencyKey, id, 200);
        audit.record(tid, actor, actorId, "CORRECTION_PROPOSED", "correction_request", id, null,
                Map.of("deliveryId", deliveryId, "reason", reason.trim()));
        events.publish(tid, "MATCH", matchId, "CORRECTION_PROPOSED", Map.of());
        return view(corrections.find(tid, id).orElseThrow(), null);
    }

    @Transactional
    public CorrectionRequestView decide(UUID tid, UUID correctionId, boolean approve, Boolean approveVoid,
                                        Audit.Actor actor, UUID actorId) {
        return decide(tid, null, correctionId, approve, approveVoid, actor, actorId);
    }

    @Transactional
    public CorrectionRequestView decide(UUID tid, UUID matchId, UUID correctionId, boolean approve, Boolean approveVoid,
                                        Audit.Actor actor, UUID actorId) {
        CorrectionRow c = corrections.findForUpdate(tid, correctionId)
                .filter(row -> matchId == null || matchId.equals(row.matchId()))
                .orElseThrow(() -> ApiException.notFound("CORRECTION_NOT_FOUND", "Correction not found."));
        if (!"PENDING".equals(c.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "CORRECTION_ALREADY_DECIDED", "This correction was already decided.");
        }
        if (!approve) {
            corrections.decide(tid, correctionId, "REJECTED", null, actorId);
            audit.record(tid, actor, actorId, "CORRECTION_REJECTED", "correction_request", correctionId, null, null);
            events.publish(tid, "MATCH", c.matchId(), "CORRECTION_DECIDED", Map.of("approved", false));
            return view(corrections.find(tid, correctionId).orElseThrow(), null);
        }

        DeliveryRow delivery = deliveries.find(tid, c.deliveryId()).orElseThrow();
        List<DeliveryRow> rows = deliveries.byMatchAndInnings(tid, c.matchId(), delivery.innings());
        List<Ball> originalBalls = rows.stream().map(ScoringService::toBall).toList();
        ScoringMatchRow matchRow = matches.find(tid, c.matchId()).orElseThrow();
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();

        Map<String, Object> proposedMap = c.proposedChange() == null || c.proposedChange().isBlank()
                ? Map.of() : parseProposed(c.proposedChange());
        boolean voidSingle = Boolean.TRUE.equals(proposedMap.get("void")) || Boolean.TRUE.equals(proposedMap.get("delete"));
        if (voidSingle) {
            deliveries.markVoided(tid, delivery.id());
            if (matchRow.currentInnings() != null) {
                boolean freeHitNow = CorrectionImpact.recalculate(
                        deliveries.byMatchAndInnings(tid, c.matchId(), matchRow.currentInnings())
                                .stream().map(ScoringService::toBall).toList()).freeHitPending();
                matches.setFreeHitPending(tid, c.matchId(), freeHitNow);
            }
            corrections.decide(tid, correctionId, "APPROVED", true, actorId);
            audit.record(tid, actor, actorId, "CORRECTION_APPROVED", "correction_request", correctionId, null,
                    Map.of("classification", "DELIVERY_VOIDED", "deliveryId", delivery.id()));
            events.publish(tid, "MATCH", c.matchId(), "CORRECTION_DECIDED", Map.of("approved", true));
            return view(corrections.find(tid, correctionId).orElseThrow(), "DELIVERY_VOIDED");
        }

        Ball correctedBall = correctedBall(delivery, c.proposedChange(), rows, matchRow, rules, tid);
        int oversLimit = delivery.innings().startsWith("SO") ? 1 : matchRow.oversLimit(rules);
        boolean lastBatterPlaysAlone = !delivery.innings().startsWith("SO") && Boolean.TRUE.equals(rules.lastBatterPlaysAlone());
        int lineupSize;
        if (delivery.innings().startsWith("SO")) {
            lineupSize = 3;
        } else {
            UUID battingTeamId = battingTeamFor(matchRow, delivery.innings());
            int rawSize = battingTeamId == null ? 0 : lineups.byMatchAndTeam(tid, c.matchId(), battingTeamId).size();
            lineupSize = rawSize >= 2 ? rawSize : Integer.MAX_VALUE;
        }
        Integer target = "2".equals(delivery.innings()) ? Integer.valueOf(firstInningsTotal(tid, c.matchId()) + 1)
                : (delivery.innings().startsWith("SO") && delivery.innings().endsWith("B")
                        ? Integer.valueOf(CorrectionImpact.recalculate(deliveries.byMatchAndInnings(tid, c.matchId(),
                                delivery.innings().substring(0, delivery.innings().length() - 1))
                                .stream().map(ScoringService::toBall).toList()).runs() + 1)
                        : null);
        Classification classification = CorrectionImpact.classify(originalBalls, correctedBall, oversLimit, target,
                lineupSize, lastBatterPlaysAlone);

        boolean needsVoidApproval = classification == Classification.LATER_BALLS_NOW_INVALID
                || classification == Classification.BOWLER_NOW_ILLEGAL;
        if (needsVoidApproval && approveVoid == null) {
            corrections.markRequiresVoidApproval(tid, correctionId, true);
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "VOID_APPROVAL_REQUIRED",
                    "Approving this correction would invalidate later balls. Approve voiding them to continue.",
                    List.of(), Map.of("requiresVoidApproval", true, "classification", classification.name()));
        }
        if (needsVoidApproval && Boolean.FALSE.equals(approveVoid)) {
            // P-60/C-70: declining the void applies nothing - same effect as rejecting the correction's content.
            corrections.decide(tid, correctionId, "REJECTED", false, actorId);
            audit.record(tid, actor, actorId, "CORRECTION_VOID_DECLINED", "correction_request", correctionId, null, null);
            return view(corrections.find(tid, correctionId).orElseThrow(), null);
        }

        deliveries.applyCorrection(tid, delivery.id(), correctedBall.control().name(), correctedBall.runsBatter(),
                correctedBall.runsExtra(), correctedBall.legal(), correctedBall.dismissedSquadMemberId(),
                correctedBall.dismissalType());
        if (needsVoidApproval) {
            deliveries.markVoidedFrom(tid, c.matchId(), delivery.innings(), delivery.sequence() + 1);
        }
        if (classification == Classification.INNINGS_RESTORED) {
            ScoringMatchRow m = matches.findForUpdate(tid, c.matchId()).orElseThrow(ScoringService::matchNotFound);
            if ("1".equals(delivery.innings())) {
                if (!deliveries.byMatchAndInnings(tid, c.matchId(), "2").isEmpty()) {
                    matches.setStatusAndCurrentInnings(tid, c.matchId(), "INNINGS2_SUSPENDED", "1", m.version());
                } else if ("2".equals(m.currentInnings())) {
                    matches.setStatusAndCurrentInnings(tid, c.matchId(), "LIVE", "1", m.version());
                }
            } else if ("2".equals(delivery.innings())) {
                matches.setResultAndTieResolution(tid, c.matchId(), null, null, null);
                ScoringMatchRow refreshed = matches.findForUpdate(tid, c.matchId()).orElseThrow(ScoringService::matchNotFound);
                matches.setStatusAndCurrentInnings(tid, c.matchId(), "LIVE", "2", refreshed.version());
            }
        }
        // Recalculate match.free_hit_pending from active deliveries of the current innings so recordBall stays accurate.
        ScoringMatchRow currentState = matches.find(tid, c.matchId()).orElseThrow();
        if (currentState.currentInnings() != null) {
            boolean freeHitNow = CorrectionImpact.recalculate(
                    deliveries.byMatchAndInnings(tid, c.matchId(), currentState.currentInnings())
                            .stream().map(ScoringService::toBall).toList()).freeHitPending();
            matches.setFreeHitPending(tid, c.matchId(), freeHitNow);
        }
        corrections.decide(tid, correctionId, "APPROVED", needsVoidApproval ? approveVoid : null, actorId);
        audit.record(tid, actor, actorId, "CORRECTION_APPROVED", "correction_request", correctionId, null,
                Map.of("classification", classification.name()));
        ScoringMatchRow after = matches.find(tid, c.matchId()).orElseThrow();
        if (("OFFICIAL".equals(after.status()) || "UNDER_CORRECTION".equals(after.status())
                || "AWAITING_CONFIRMATION".equals(after.status()) || "RETURNED".equals(after.status()))
                && ("1".equals(delivery.innings()) || "2".equals(delivery.innings()))
                && !"ABANDONED".equals(after.resultType()) && !"WALKOVER".equals(after.resultType())
                && !"SUPER_OVER".equals(after.resultType())) {
            int inn1Runs = firstInningsTotal(tid, c.matchId());
            int inn2Runs = CorrectionImpact.recalculate(
                    deliveries.byMatchAndInnings(tid, c.matchId(), "2").stream().map(ScoringService::toBall).toList()).runs();
            Outcome outcome = MatchResultCalculator.resolve(
                    inn1Runs, inn2Runs, battingTeamFor(after, "1"), battingTeamFor(after, "2"),
                    rules.tiePolicy(), after.stage(), false);
            matches.setResultAndTieResolution(tid, c.matchId(), outcome.resultType(), outcome.tieResolution(),
                    outcome.winnerTeamId());
        }
        if ("OFFICIAL".equals(after.status()) || "UNDER_CORRECTION".equals(after.status())) {
            if ("UNDER_CORRECTION".equals(after.status())) {
                matches.setStatus(tid, c.matchId(), "OFFICIAL", after.version());
            }
            standings.onResultOfficial(tid, c.matchId());
        } else {
            events.publish(tid, "MATCH", c.matchId(), "CORRECTION_DECIDED", Map.of("approved", true));
        }
        return view(corrections.find(tid, correctionId).orElseThrow(), classification.name());
    }

    /** BR-COR-06: organizer reopens an already-Official result directly - no scorer proposal needed first. */
    @Transactional
    public ScoringMatchRow reopenOfficialResult(UUID tid, UUID matchId, int expectedVersion, String reason,
                                                Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        ScoringService.requireVersion(m, expectedVersion);
        if (!"OFFICIAL".equals(m.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_OFFICIAL", "Only an Official result can be reopened.");
        }
        standings.ensureSnapshotBeforeReopen(tid, matchId);
        matches.setStatus(tid, matchId, "UNDER_CORRECTION", expectedVersion);
        audit.record(tid, actor, actorId, "RESULT_REOPENED", "match", matchId, null, Map.of("reason", reason == null ? "" : reason));
        events.publish(tid, "MATCH", matchId, "RESULT_REOPENED", Map.of());
        return matches.find(tid, matchId).orElseThrow();
    }

    /** BR-COR-07: applies a reopen that changes the winner - bracket protection via module 4's `replaceWinner`. */
    @Transactional
    public ScoringMatchRow replaceWinner(UUID tid, UUID matchId, int expectedVersion, UUID newWinnerTeamId,
                                         Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        ScoringService.requireVersion(m, expectedVersion);
        if (!"UNDER_CORRECTION".equals(m.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_UNDER_CORRECTION",
                    "The result must be reopened before its winner can be replaced.");
        }
        fixtures.replaceWinner(tid, matchId, newWinnerTeamId);
        matches.setStatusAndResult(tid, matchId, "OFFICIAL", m.resultType(), newWinnerTeamId, expectedVersion);
        audit.record(tid, actor, actorId, "RESULT_WINNER_REPLACED", "match", matchId, null, Map.of("winnerTeamId", newWinnerTeamId));
        standings.onResultOfficial(tid, matchId);
        return matches.find(tid, matchId).orElseThrow();
    }

    // ---------------------------------------------------------------- helpers

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseProposed(String proposedChangeJson) {
        return json.readValue(proposedChangeJson, Map.class);
    }

    /** The proposed change's wire shape mirrors {@code BallRequest}: control/runs/dismissal (with fallback to original). */
    @SuppressWarnings("unchecked")
    private Ball correctedBall(DeliveryRow delivery, String proposedChangeJson, List<DeliveryRow> rows,
                               ScoringMatchRow match, Rules rules, UUID tid) {
        Map<String, Object> change = json.readValue(proposedChangeJson, Map.class);
        String controlName = change.get("control") != null ? (String) change.get("control") : delivery.outcome();
        Control control = Control.valueOf(controlName);
        Integer runs = null;
        if (change.get("runs") != null) {
            runs = ((Number) change.get("runs")).intValue();
        } else if (change.get("runsBatter") != null) {
            runs = ((Number) change.get("runsBatter")).intValue();
        } else if ("WIDE".equals(delivery.outcome()) && control == Control.WIDE) {
            runs = Math.max(0, delivery.runsExtra() - 1);
        }
        boolean isWicketControl = control == Control.WICKET || control == Control.BOX_OUT;
        String dismissal = change.containsKey("dismissal") ? (String) change.get("dismissal")
                : (control == Control.BOX_OUT ? "BOX_OUT" : (isWicketControl ? delivery.dismissalType() : null));
        UUID dismissedId = change.containsKey("dismissedSquadMemberId")
                ? (change.get("dismissedSquadMemberId") == null ? null : UUID.fromString((String) change.get("dismissedSquadMemberId")))
                : (dismissal != null
                        ? (delivery.dismissedSquadMemberId() != null ? delivery.dismissedSquadMemberId() : delivery.strikerSquadMemberId())
                        : null);
        if (runs != null && rules.lastBatterPlaysAlone()
                && rules.soloRunCounting() == Rules.SoloRunCounting.PAIRS_ONLY
                && RunCounting.isCompletedRunControl(control) && soloAtDelivery(tid, match, delivery, rows)) {
            runs = RunCounting.scoredRuns(runs, true);
        }
        if ("CAUGHT".equals(dismissal) && (!"CAUGHT".equals(delivery.dismissalType()) || control != Control.WICKET)) {
            throw ApiException.unprocessable("FIELDER_REQUIRED", "Record the catch with a fielder on the scoring screen.");
        }
        Derived derived = DeliveryOutcome.derive(control, runs, dismissal, delivery.freeHit());
        return new Ball(delivery.id(), delivery.innings(), delivery.overNumber(), delivery.ballInOver(),
                delivery.sequence(), delivery.bowlerSquadMemberId(), delivery.strikerSquadMemberId(),
                delivery.nonStrikerSquadMemberId(), control, derived.batterRuns(),
                derived.extraRuns(), derived.legalBall(), derived.freeHitNext(), dismissedId,
                dismissal, delivery.repeatBowlerConfirmed(), delivery.voided());
    }

    private boolean soloAtDelivery(UUID tid, ScoringMatchRow match, DeliveryRow delivery, List<DeliveryRow> rows) {
        UUID battingTeam = battingTeamFor(match, delivery.innings());
        int lineupSize = battingTeam == null ? 0 : lineups.byMatchAndTeam(tid, match.id(), battingTeam).size();
        long wicketsBefore = rows.stream().filter(row -> !row.voided() && row.sequence() < delivery.sequence()
                && row.dismissedSquadMemberId() != null && !"RETIRED_HURT".equals(row.outcome())).count();
        return lineupSize >= 2 && wicketsBefore == lineupSize - 1L;
    }

    private static UUID battingTeamFor(ScoringMatchRow m, String innings) {
        if (m.tossWonByTeamId() == null || !("1".equals(innings) || "2".equals(innings))) {
            return null;
        }
        boolean wonByBatsFirst = "BAT".equals(m.tossDecision());
        UUID firstBattingTeam = wonByBatsFirst ? m.tossWonByTeamId()
                : (m.tossWonByTeamId().equals(m.homeTeamId()) ? m.awayTeamId() : m.homeTeamId());
        UUID secondBattingTeam = firstBattingTeam.equals(m.homeTeamId()) ? m.awayTeamId() : m.homeTeamId();
        return "1".equals(innings) ? firstBattingTeam : secondBattingTeam;
    }

    private int firstInningsTotal(UUID tid, UUID matchId) {
        List<DeliveryRow> rows = deliveries.byMatchAndInnings(tid, matchId, "1");
        return CorrectionImpact.recalculate(rows.stream().map(ScoringService::toBall).toList()).runs();
    }

    @SuppressWarnings("unchecked")
    private CorrectionRequestView view(CorrectionRow c, String classification) {
        Map<String, Object> original = c.originalSnapshot() == null ? Map.of()
                : json.readValue(c.originalSnapshot(), Map.class);
        Map<String, Object> proposed = c.proposedChange() == null ? Map.of()
                : json.readValue(c.proposedChange(), Map.class);
        return new CorrectionRequestView(c.id(), c.deliveryId(), original, proposed, c.reason(), c.proposedBy(),
                c.status(), c.requiresVoidApproval(), classification);
    }
}
