# Backend source: package com.bolibazz.scoring

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/main/java/com/bolibazz/scoring/CorrectionRequestRepository.java` | 86 |
| `app/src/main/java/com/bolibazz/scoring/CorrectionService.java` | 284 |
| `app/src/main/java/com/bolibazz/scoring/DeliveryRepository.java` | 105 |
| `app/src/main/java/com/bolibazz/scoring/PublicScoringDtos.java` | 35 |
| `app/src/main/java/com/bolibazz/scoring/ScorerScoringController.java` | 163 |
| `app/src/main/java/com/bolibazz/scoring/ScoringController.java` | 221 |
| `app/src/main/java/com/bolibazz/scoring/ScoringDtos.java` | 68 |
| `app/src/main/java/com/bolibazz/scoring/ScoringMatchRepository.java` | 208 |
| `app/src/main/java/com/bolibazz/scoring/ScoringService.java` | 597 |
| `app/src/main/java/com/bolibazz/scoring/ScoringViewService.java` | 295 |
| `app/src/main/java/com/bolibazz/scoring/ScoringViewerController.java` | 45 |
| `app/src/main/java/com/bolibazz/scoring/SuperOverRepository.java` | 70 |
| `app/src/main/java/com/bolibazz/scoring/SuperOverService.java` | 129 |
| `app/src/main/java/com/bolibazz/scoring/rules/Ball.java` | 37 |
| `app/src/main/java/com/bolibazz/scoring/rules/BowlerEligibility.java` | 36 |
| `app/src/main/java/com/bolibazz/scoring/rules/Control.java` | 14 |
| `app/src/main/java/com/bolibazz/scoring/rules/CorrectionImpact.java` | 140 |
| `app/src/main/java/com/bolibazz/scoring/rules/DeliveryOutcome.java` | 65 |
| `app/src/main/java/com/bolibazz/scoring/rules/InningsCompletion.java` | 56 |
| `app/src/main/java/com/bolibazz/scoring/rules/MatchFigures.java` | 22 |
| `app/src/main/java/com/bolibazz/scoring/rules/MatchResultCalculator.java` | 55 |
| `app/src/main/java/com/bolibazz/scoring/rules/OfficialMatchResult.java` | 44 |
| `app/src/main/java/com/bolibazz/scoring/rules/OverHistory.java` | 26 |
| `app/src/main/java/com/bolibazz/scoring/rules/RunCounting.java` | 16 |
| `app/src/main/java/com/bolibazz/scoring/rules/SuperOverEligibility.java` | 25 |

<!-- FILE: app/src/main/java/com/bolibazz/scoring/CorrectionRequestRepository.java -->
### `app/src/main/java/com/bolibazz/scoring/CorrectionRequestRepository.java`
```java
package com.bolibazz.scoring;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** `correction_request` rows: proposals against a delivery, as a before/after snapshot (LLD §B.2, P-59). */
@Repository
public class CorrectionRequestRepository {

    public record CorrectionRow(UUID id, UUID tournamentId, UUID matchId, UUID deliveryId, String originalSnapshot,
                                String proposedChange, String reason, String proposedBy, String status,
                                boolean requiresVoidApproval, Boolean voidApproved, UUID decidedBy, Instant decidedAt,
                                Instant createdAt) {
    }

    private static final String COLS = """
            id, tournament_id, match_id, delivery_id, original_snapshot, proposed_change, reason, proposed_by,
            status, requires_void_approval, void_approved, decided_by, decided_at, created_at""";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public CorrectionRequestRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void insert(UUID id, UUID tid, UUID matchId, UUID deliveryId, Object originalSnapshot,
                       Object proposedChange, String reason, String proposedBy) {
        jdbc.sql("""
                INSERT INTO correction_request (id, tournament_id, match_id, delivery_id, original_snapshot,
                                                proposed_change, reason, proposed_by)
                VALUES (:id, :tid, :match, :delivery, CAST(:original AS jsonb), CAST(:proposed AS jsonb), :reason, :by)""")
                .param("id", id).param("tid", tid).param("match", matchId).param("delivery", deliveryId)
                .param("original", json.writeValueAsString(originalSnapshot))
                .param("proposed", json.writeValueAsString(proposedChange))
                .param("reason", reason).param("by", proposedBy).update();
    }

    public Optional<CorrectionRow> find(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM correction_request WHERE tournament_id = :tid AND id = :id")
                .param("tid", tid).param("id", id).query(CorrectionRequestRepository::map).optional();
    }

    public Optional<CorrectionRow> findForUpdate(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM correction_request WHERE tournament_id = :tid AND id = :id FOR UPDATE")
                .param("tid", tid).param("id", id).query(CorrectionRequestRepository::map).optional();
    }

    public Optional<CorrectionRow> pendingForMatch(UUID tid, UUID matchId) {
        return jdbc.sql("SELECT " + COLS + " FROM correction_request WHERE tournament_id = :tid AND match_id = :m "
                        + "AND status = 'PENDING' ORDER BY created_at DESC LIMIT 1")
                .param("tid", tid).param("m", matchId).query(CorrectionRequestRepository::map).optional();
    }

    public void markRequiresVoidApproval(UUID tid, UUID id, boolean requires) {
        jdbc.sql("UPDATE correction_request SET requires_void_approval = :r WHERE tournament_id = :tid AND id = :id")
                .param("r", requires).param("tid", tid).param("id", id).update();
    }

    public void decide(UUID tid, UUID id, String status, Boolean voidApproved, UUID decidedBy) {
        jdbc.sql("""
                UPDATE correction_request SET status = :status, void_approved = :voidApproved,
                                              decided_by = :decidedBy, decided_at = now()
                WHERE tournament_id = :tid AND id = :id""")
                .param("status", status).param("voidApproved", voidApproved).param("decidedBy", decidedBy)
                .param("tid", tid).param("id", id).update();
    }

    static CorrectionRow map(ResultSet rs, int n) throws SQLException {
        Timestamp decidedAt = rs.getTimestamp("decided_at");
        return new CorrectionRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"),
                (UUID) rs.getObject("match_id"), (UUID) rs.getObject("delivery_id"), rs.getString("original_snapshot"),
                rs.getString("proposed_change"), rs.getString("reason"), rs.getString("proposed_by"),
                rs.getString("status"), rs.getBoolean("requires_void_approval"), (Boolean) rs.getObject("void_approved"),
                (UUID) rs.getObject("decided_by"), decidedAt == null ? null : decidedAt.toInstant(),
                rs.getTimestamp("created_at").toInstant());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/CorrectionService.java -->
### `app/src/main/java/com/bolibazz/scoring/CorrectionService.java`
```java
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
        Ball correctedBall = correctedBall(delivery, c.proposedChange());
        ScoringMatchRow matchRow = matches.find(tid, c.matchId()).orElseThrow();
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        int oversLimit = matchRow.oversLimit(rules);
        boolean lastBatterPlaysAlone = Boolean.TRUE.equals(rules.lastBatterPlaysAlone());
        UUID battingTeamId = battingTeamFor(matchRow, delivery.innings());
        int lineupSize = battingTeamId == null ? 0 : lineups.byMatchAndTeam(tid, c.matchId(), battingTeamId).size();
        Integer target = "2".equals(delivery.innings()) ? firstInningsTotal(tid, c.matchId()) + 1 : null;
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
        if (classification == Classification.INNINGS_RESTORED
                && !deliveries.byMatchAndInnings(tid, c.matchId(), "2").isEmpty()) {
            ScoringMatchRow m = matches.findForUpdate(tid, c.matchId()).orElseThrow(ScoringService::matchNotFound);
            matches.setStatusAndCurrentInnings(tid, c.matchId(), "INNINGS2_SUSPENDED", "1", m.version());
        }
        corrections.decide(tid, correctionId, "APPROVED", needsVoidApproval ? approveVoid : null, actorId);
        audit.record(tid, actor, actorId, "CORRECTION_APPROVED", "correction_request", correctionId, null,
                Map.of("classification", classification.name()));
        ScoringMatchRow after = matches.find(tid, c.matchId()).orElseThrow();
        if (("OFFICIAL".equals(after.status()) || "AWAITING_CONFIRMATION".equals(after.status())
                || "RETURNED".equals(after.status()))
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
        if ("OFFICIAL".equals(after.status())) {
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

    /** The proposed change's wire shape mirrors {@code BallRequest}: control/runs/dismissal (with fallback to original). */
    @SuppressWarnings("unchecked")
    private Ball correctedBall(DeliveryRow delivery, String proposedChangeJson) {
        Map<String, Object> change = json.readValue(proposedChangeJson, Map.class);
        String controlName = change.get("control") != null ? (String) change.get("control") : delivery.outcome();
        Control control = Control.valueOf(controlName);
        Integer runs = null;
        if (change.get("runs") != null) {
            runs = ((Number) change.get("runs")).intValue();
        } else if (change.get("runsBatter") != null) {
            runs = ((Number) change.get("runsBatter")).intValue();
        }
        boolean isWicketControl = control == Control.WICKET || control == Control.BOX_OUT;
        String dismissal = change.containsKey("dismissal") ? (String) change.get("dismissal")
                : (isWicketControl ? delivery.dismissalType() : null);
        UUID dismissedId = change.containsKey("dismissedSquadMemberId")
                ? (change.get("dismissedSquadMemberId") == null ? null : UUID.fromString((String) change.get("dismissedSquadMemberId")))
                : (dismissal != null ? delivery.dismissedSquadMemberId() : null);
        Derived derived = DeliveryOutcome.derive(control, runs, dismissal, delivery.freeHit());
        return new Ball(delivery.id(), delivery.innings(), delivery.overNumber(), delivery.ballInOver(),
                delivery.sequence(), delivery.bowlerSquadMemberId(), delivery.strikerSquadMemberId(),
                delivery.nonStrikerSquadMemberId(), control, derived.batterRuns(),
                derived.extraRuns(), derived.legalBall(), derived.freeHitNext(), dismissedId,
                dismissal, delivery.repeatBowlerConfirmed(), delivery.voided());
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
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/DeliveryRepository.java -->
### `app/src/main/java/com/bolibazz/scoring/DeliveryRepository.java`
```java
package com.bolibazz.scoring;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** `delivery` rows: one per legal or illegal ball, every innings and every Super Over (LLD §B.2, P-58). */
@Repository
public class DeliveryRepository {

    public record DeliveryRow(UUID id, UUID tournamentId, UUID matchId, String innings, int overNumber,
                              int ballInOver, int sequence, UUID bowlerSquadMemberId, UUID strikerSquadMemberId,
                              UUID nonStrikerSquadMemberId, String outcome, int runsBatter, int runsExtra,
                              boolean isLegal, boolean freeHit, UUID dismissedSquadMemberId, String dismissalType,
                              boolean repeatBowlerConfirmed, boolean voided, Instant createdAt, String enteredBy) {
    }

    private static final String COLS = """
            id, tournament_id, match_id, innings, over_number, ball_in_over, sequence, bowler_squad_member_id,
            striker_squad_member_id, non_striker_squad_member_id, outcome, runs_batter, runs_extra, is_legal,
            free_hit, dismissed_squad_member_id, dismissal_type, repeat_bowler_confirmed, voided, created_at, entered_by""";

    private final JdbcClient jdbc;

    public DeliveryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public int nextSequence(UUID tid, UUID matchId, String innings) {
        Integer max = jdbc.sql("SELECT MAX(sequence) FROM delivery WHERE tournament_id = :tid AND match_id = :m AND innings = :i")
                .param("tid", tid).param("m", matchId).param("i", innings).query(Integer.class).optional().orElse(null);
        return max == null ? 1 : max + 1;
    }

    public void insert(UUID id, UUID tid, UUID matchId, String innings, int overNumber, int ballInOver, int sequence,
                       UUID bowlerSquadMemberId, UUID strikerSquadMemberId, UUID nonStrikerSquadMemberId,
                       String outcome, int runsBatter, int runsExtra, boolean isLegal, boolean freeHit,
                       UUID dismissedSquadMemberId, String dismissalType, boolean repeatBowlerConfirmed, String enteredBy) {
        jdbc.sql("""
                INSERT INTO delivery (id, tournament_id, match_id, innings, over_number, ball_in_over, sequence,
                                      bowler_squad_member_id, striker_squad_member_id, non_striker_squad_member_id,
                                      outcome, runs_batter, runs_extra, is_legal, free_hit, dismissed_squad_member_id,
                                      dismissal_type, repeat_bowler_confirmed, entered_by)
                VALUES (:id, :tid, :match, :innings, :over, :ball, :seq, :bowler, :striker, :nonStriker, :outcome,
                        :runsBatter, :runsExtra, :legal, :freeHit, :dismissed, :dismissalType, :confirmed, :enteredBy)""")
                .param("id", id).param("tid", tid).param("match", matchId).param("innings", innings)
                .param("over", overNumber).param("ball", ballInOver).param("seq", sequence)
                .param("bowler", bowlerSquadMemberId).param("striker", strikerSquadMemberId)
                .param("nonStriker", nonStrikerSquadMemberId).param("outcome", outcome)
                .param("runsBatter", runsBatter).param("runsExtra", runsExtra).param("legal", isLegal)
                .param("freeHit", freeHit).param("dismissed", dismissedSquadMemberId)
                .param("dismissalType", dismissalType).param("confirmed", repeatBowlerConfirmed).param("enteredBy", enteredBy).update();
    }

    public Optional<DeliveryRow> find(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM delivery WHERE tournament_id = :tid AND id = :id")
                .param("tid", tid).param("id", id).query(DeliveryRepository::map).optional();
    }

    /** Every delivery for the match, in play order, across every innings and Super Over (P-58). */
    public List<DeliveryRow> byMatch(UUID tid, UUID matchId) {
        return jdbc.sql("SELECT " + COLS + " FROM delivery WHERE tournament_id = :tid AND match_id = :m "
                        + "ORDER BY innings, sequence")
                .param("tid", tid).param("m", matchId).query(DeliveryRepository::map).list();
    }

    public List<DeliveryRow> byMatchAndInnings(UUID tid, UUID matchId, String innings) {
        return jdbc.sql("SELECT " + COLS + " FROM delivery WHERE tournament_id = :tid AND match_id = :m AND innings = :i "
                        + "ORDER BY sequence")
                .param("tid", tid).param("m", matchId).param("i", innings).query(DeliveryRepository::map).list();
    }

    public void markVoidedFrom(UUID tid, UUID matchId, String innings, int fromSequence) {
        jdbc.sql("""
                UPDATE delivery SET voided = true
                WHERE tournament_id = :tid AND match_id = :m AND innings = :i AND sequence >= :seq""")
                .param("tid", tid).param("m", matchId).param("i", innings).param("seq", fromSequence).update();
    }

    public void applyCorrection(UUID tid, UUID deliveryId, String outcome, int runsBatter, int runsExtra,
                                boolean isLegal, UUID dismissedSquadMemberId, String dismissalType) {
        jdbc.sql("""
                UPDATE delivery SET outcome = :outcome, runs_batter = :runsBatter, runs_extra = :runsExtra,
                                    is_legal = :legal, dismissed_squad_member_id = :dismissed, dismissal_type = :dismissalType
                WHERE tournament_id = :tid AND id = :id""")
                .param("outcome", outcome).param("runsBatter", runsBatter).param("runsExtra", runsExtra)
                .param("legal", isLegal).param("dismissed", dismissedSquadMemberId).param("dismissalType", dismissalType)
                .param("tid", tid).param("id", deliveryId).update();
    }

    static DeliveryRow map(ResultSet rs, int n) throws SQLException {
        return new DeliveryRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"),
                (UUID) rs.getObject("match_id"), rs.getString("innings"), rs.getInt("over_number"),
                rs.getInt("ball_in_over"), rs.getInt("sequence"), (UUID) rs.getObject("bowler_squad_member_id"),
                (UUID) rs.getObject("striker_squad_member_id"), (UUID) rs.getObject("non_striker_squad_member_id"),
                rs.getString("outcome"), rs.getInt("runs_batter"), rs.getInt("runs_extra"), rs.getBoolean("is_legal"),
                rs.getBoolean("free_hit"), (UUID) rs.getObject("dismissed_squad_member_id"), rs.getString("dismissal_type"),
                rs.getBoolean("repeat_bowler_confirmed"), rs.getBoolean("voided"), rs.getTimestamp("created_at").toInstant(), rs.getString("entered_by"));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/PublicScoringDtos.java -->
### `app/src/main/java/com/bolibazz/scoring/PublicScoringDtos.java`
```java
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
                                         TopPerformer topPerformer) {
    }

    public record PublicDeliveryView(UUID id, String innings, int overNumber, int ballInOver, int sequence,
                                     String control, int runsBatter, int runsExtra, boolean isLegal, boolean freeHit,
                                     UUID dismissedSquadMemberId, String dismissalType, boolean voided) {
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/ScorerScoringController.java -->
### `app/src/main/java/com/bolibazz/scoring/ScorerScoringController.java`
```java
package com.bolibazz.scoring;

import com.bolibazz.fixtures.FixtureDtos.WalkoverRequest;
import com.bolibazz.identity.ScorerUser;
import com.bolibazz.scoring.ScoringDtos.*;
import com.bolibazz.scoring.ScoringViewService.RosterEntry;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.RequestHeaders;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Scorer scoring API (R1): a scorer is not a {@code SessionUser} and can't reach {@code /api/v1/tournaments/**},
 * so this lives under the existing {@code /api/v1/scorer/**} (ROLE_SCORER). The tournament id comes from the
 * scorer's own session ({@link ScorerUser#tournamentId()}), never a path/body value - a match outside it is 404,
 * same as organizer isolation (AGENTS rule 2). Every method below calls the exact same service methods as
 * {@link ScoringController}, including the same {@code If-Match} requirement (AGENTS rule 7).
 */
@RestController
@RequestMapping("/api/v1/scorer/matches/{matchId}/scoring")
public class ScorerScoringController {

    private final ScoringService scoring;
    private final SuperOverService superOvers;
    private final CorrectionService corrections;
    private final ScoringViewService views;

    public ScorerScoringController(ScoringService scoring, SuperOverService superOvers, CorrectionService corrections,
                                   ScoringViewService views) {
        this.scoring = scoring;
        this.superOvers = superOvers;
        this.corrections = corrections;
        this.views = views;
    }

    private static ScoringService.ScorerDevice device(ScorerUser scorer, HttpSession session) {
        return new ScoringService.ScorerDevice(session.getId(), scorer.credentialVersion());
    }

    @GetMapping
    public MatchScoringView view(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId) {
        return views.view(scorer.tournamentId(), matchId);
    }

    @GetMapping("/deliveries")
    public List<DeliveryView> deliveries(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId) {
        return views.deliveries(scorer.tournamentId(), matchId);
    }

    @GetMapping("/roster")
    public List<RosterEntry> roster(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId) {
        return views.roster(scorer.tournamentId(), matchId);
    }

    @PostMapping("/toss")
    public MatchScoringView toss(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId,
                                 @RequestHeader("If-Match") String ifMatch, @RequestBody TossRequest body,
                                 HttpSession session) {
        scoring.startMatch(scorer.tournamentId(), matchId, RequestHeaders.parseVersion(ifMatch), body,
                Audit.Actor.SCORER, scorer.id(), device(scorer, session));
        return views.view(scorer.tournamentId(), matchId);
    }

    @PostMapping("/balls")
    public MatchScoringView ball(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId,
                                 @RequestHeader("Idempotency-Key") UUID idempotencyKey, @RequestBody BallRequest body,
                                 HttpSession session) {
        scoring.recordBall(scorer.tournamentId(), matchId, idempotencyKey, body, Audit.Actor.SCORER, scorer.id(),
                device(scorer, session));
        return views.view(scorer.tournamentId(), matchId);
    }

    @PostMapping("/end-innings")
    public MatchScoringView endInnings(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId,
                                       @RequestHeader("If-Match") String ifMatch) {
        scoring.endInnings(scorer.tournamentId(), matchId, RequestHeaders.parseVersion(ifMatch),
                Audit.Actor.SCORER, scorer.id());
        return views.view(scorer.tournamentId(), matchId);
    }

    @PostMapping("/close-innings-1")
    public MatchScoringView closeInnings1(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId,
                                          @RequestHeader("If-Match") String ifMatch) {
        scoring.closeInnings1Again(scorer.tournamentId(), matchId, RequestHeaders.parseVersion(ifMatch),
                Audit.Actor.SCORER, scorer.id());
        return views.view(scorer.tournamentId(), matchId);
    }

    @PostMapping("/repeat-bowler-confirmation")
    public MatchScoringView repeatBowlerConfirmation(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId,
                                                     @RequestHeader("If-Match") String ifMatch,
                                                     @RequestBody RepeatBowlerConfirmationRequest body) {
        scoring.confirmRepeatBowler(scorer.tournamentId(), matchId, RequestHeaders.parseVersion(ifMatch),
                body.overNumber(), body.confirmed(), Audit.Actor.SCORER, scorer.id());
        return views.view(scorer.tournamentId(), matchId);
    }

    /** BR-INT-05: a plain "team didn't show" walkover the scorer can trigger directly (gap flagged by slice C). */
    @PostMapping("/walkover")
    public MatchScoringView walkover(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId,
                                     @RequestHeader("If-Match") String ifMatch, @RequestBody(required = false) WalkoverRequest body) {
        scoring.walkover(scorer.tournamentId(), matchId, RequestHeaders.parseVersion(ifMatch),
                body == null ? null : body.presentTeamId(), body == null ? null : body.reason(), Audit.Actor.SCORER, scorer.id());
        return views.view(scorer.tournamentId(), matchId);
    }

    @PostMapping("/suspend")
    public MatchScoringView suspend(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId,
                                    @RequestHeader("If-Match") String ifMatch, @RequestBody(required = false) ReasonRequest body) {
        scoring.suspend(scorer.tournamentId(), matchId, RequestHeaders.parseVersion(ifMatch),
                body == null ? null : body.reason(), Audit.Actor.SCORER, scorer.id());
        return views.view(scorer.tournamentId(), matchId);
    }

    @PostMapping("/resume")
    public MatchScoringView resume(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId,
                                   @RequestHeader("If-Match") String ifMatch) {
        scoring.resume(scorer.tournamentId(), matchId, RequestHeaders.parseVersion(ifMatch), Audit.Actor.SCORER, scorer.id());
        return views.view(scorer.tournamentId(), matchId);
    }

    @PostMapping("/abandon")
    public MatchScoringView abandon(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId,
                                    @RequestHeader("If-Match") String ifMatch, @RequestBody ReasonRequest body) {
        scoring.abandon(scorer.tournamentId(), matchId, RequestHeaders.parseVersion(ifMatch),
                body == null ? null : body.reason(), Audit.Actor.SCORER, scorer.id());
        return views.view(scorer.tournamentId(), matchId);
    }

    @PostMapping("/super-over/start")
    public MatchScoringView superOverStart(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId,
                                           @RequestHeader("If-Match") String ifMatch, @RequestBody SuperOverStartRequest body) {
        superOvers.start(scorer.tournamentId(), matchId, RequestHeaders.parseVersion(ifMatch), body,
                Audit.Actor.SCORER, scorer.id());
        return views.view(scorer.tournamentId(), matchId);
    }

    @PostMapping("/submit")
    public MatchScoringView submit(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId,
                                   @RequestHeader("If-Match") String ifMatch) {
        scoring.submitScorecard(scorer.tournamentId(), matchId, RequestHeaders.parseVersion(ifMatch), Audit.Actor.SCORER, scorer.id());
        return views.view(scorer.tournamentId(), matchId);
    }

    @PostMapping("/super-over/outcome")
    public MatchScoringView superOverOutcome(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId,
                                             @RequestHeader("If-Match") String ifMatch, @RequestBody SuperOverOutcomeRequest body) {
        superOvers.recordOutcome(scorer.tournamentId(), matchId, RequestHeaders.parseVersion(ifMatch),
                body.roundNumber(), body.winnerTeamId(), body.tiedAgain(), Audit.Actor.SCORER, scorer.id());
        return views.view(scorer.tournamentId(), matchId);
    }

    @PostMapping("/corrections")
    public CorrectionRequestView propose(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId,
                                         @RequestHeader("Idempotency-Key") UUID idempotencyKey,
                                         @RequestBody CorrectionProposeRequest body) {
        return corrections.propose(scorer.tournamentId(), matchId, idempotencyKey, body.deliveryId(), body.proposedChange(),
                body.reason(), "SCORER", Audit.Actor.SCORER, scorer.id());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/ScoringController.java -->
### `app/src/main/java/com/bolibazz/scoring/ScoringController.java`
```java
package com.bolibazz.scoring;

import com.bolibazz.fixtures.FixtureDtos.WalkoverRequest;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.scoring.ScoringDtos.*;
import com.bolibazz.scoring.ScoringViewService.RosterEntry;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.RequestHeaders;
import com.bolibazz.tournament.TournamentService;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Organizer scoring API (LLD §B.5, contract §3: {@code /matches/{matchId}/scoring/**} plus {@code /standings}).
 * Ownership is checked via {@code TournamentService.owned} on every call. Every lifecycle-changing write takes
 * {@code If-Match: <match.version>} (AGENTS rule 7) - except {@code /balls}, whose own ball-number sequence check
 * plus Idempotency-Key already guard a stale screen; requiring the client to refetch the match version after every
 * single ball would make rapid-fire scoring unusable for no extra safety.
 */
@RestController
@RequestMapping("/api/v1/tournaments/{tid}")
public class ScoringController {

    private final TournamentService tournaments;
    private final ScoringService scoring;
    private final SuperOverService superOvers;
    private final CorrectionService corrections;
    private final ScoringViewService views;

    public ScoringController(TournamentService tournaments, ScoringService scoring, SuperOverService superOvers,
                             CorrectionService corrections, ScoringViewService views) {
        this.tournaments = tournaments;
        this.scoring = scoring;
        this.superOvers = superOvers;
        this.corrections = corrections;
        this.views = views;
    }

    @GetMapping("/matches/{matchId}/scoring")
    public MatchScoringView view(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId) {
        tournaments.owned(user, tid);
        return views.view(tid, matchId);
    }

    @GetMapping("/matches/{matchId}/scoring/deliveries")
    public List<DeliveryView> deliveries(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId) {
        tournaments.owned(user, tid);
        return views.deliveries(tid, matchId);
    }

    @GetMapping("/matches/{matchId}/scoring/roster")
    public List<RosterEntry> roster(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId) {
        tournaments.owned(user, tid);
        return views.roster(tid, matchId);
    }

    @PostMapping("/matches/{matchId}/scoring/toss")
    public MatchScoringView toss(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                 @RequestHeader("If-Match") String ifMatch, @RequestBody TossRequest body) {
        tournaments.owned(user, tid);
        scoring.startMatch(tid, matchId, RequestHeaders.parseVersion(ifMatch), body, Audit.Actor.ORGANIZER, user.id(), null);
        return views.view(tid, matchId);
    }

    @PostMapping("/matches/{matchId}/scoring/overs")
    public MatchScoringView overs(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                  @RequestHeader("If-Match") String ifMatch, @RequestBody OversRequest body) {
        tournaments.owned(user, tid);
        scoring.setOvers(tid, matchId, RequestHeaders.parseVersion(ifMatch), body.overs(), Audit.Actor.ORGANIZER, user.id());
        return views.view(tid, matchId);
    }

    @PostMapping("/matches/{matchId}/scoring/balls")
    public MatchScoringView ball(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                 @RequestHeader("Idempotency-Key") UUID idempotencyKey, @RequestBody BallRequest body) {
        tournaments.owned(user, tid);
        scoring.recordBall(tid, matchId, idempotencyKey, body, Audit.Actor.ORGANIZER, user.id(), null);
        return views.view(tid, matchId);
    }

    @PostMapping("/matches/{matchId}/scoring/end-innings")
    public MatchScoringView endInnings(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                       @RequestHeader("If-Match") String ifMatch) {
        tournaments.owned(user, tid);
        scoring.endInnings(tid, matchId, RequestHeaders.parseVersion(ifMatch), Audit.Actor.ORGANIZER, user.id());
        return views.view(tid, matchId);
    }

    @PostMapping("/matches/{matchId}/scoring/close-innings-1")
    public MatchScoringView closeInnings1(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                          @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch) {
        tournaments.owned(user, tid);
        scoring.closeInnings1Again(tid, matchId, RequestHeaders.parseVersion(ifMatch),
                Audit.Actor.ORGANIZER, user.id());
        return views.view(tid, matchId);
    }

    @PostMapping("/matches/{matchId}/scoring/repeat-bowler-confirmation")
    public MatchScoringView repeatBowlerConfirmation(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                                     @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch,
                                                     @RequestBody RepeatBowlerConfirmationRequest body) {
        tournaments.owned(user, tid);
        scoring.confirmRepeatBowler(tid, matchId, RequestHeaders.parseVersion(ifMatch), body.overNumber(),
                body.confirmed(), Audit.Actor.ORGANIZER, user.id());
        return views.view(tid, matchId);
    }

    @PostMapping("/matches/{matchId}/scoring/walkover")
    public MatchScoringView walkover(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                     @RequestHeader("If-Match") String ifMatch, @RequestBody(required = false) WalkoverRequest body) {
        tournaments.owned(user, tid);
        scoring.walkover(tid, matchId, RequestHeaders.parseVersion(ifMatch), body == null ? null : body.presentTeamId(),
                body == null ? null : body.reason(), Audit.Actor.ORGANIZER, user.id());
        return views.view(tid, matchId);
    }

    @PostMapping("/matches/{matchId}/scoring/suspend")
    public MatchScoringView suspend(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                    @RequestHeader("If-Match") String ifMatch, @RequestBody(required = false) ReasonRequest body) {
        tournaments.owned(user, tid);
        scoring.suspend(tid, matchId, RequestHeaders.parseVersion(ifMatch), body == null ? null : body.reason(),
                Audit.Actor.ORGANIZER, user.id());
        return views.view(tid, matchId);
    }

    @PostMapping("/matches/{matchId}/scoring/resume")
    public MatchScoringView resume(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                   @RequestHeader("If-Match") String ifMatch) {
        tournaments.owned(user, tid);
        scoring.resume(tid, matchId, RequestHeaders.parseVersion(ifMatch), Audit.Actor.ORGANIZER, user.id());
        return views.view(tid, matchId);
    }

    @PostMapping("/matches/{matchId}/scoring/abandon")
    public MatchScoringView abandon(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                    @RequestHeader("If-Match") String ifMatch, @RequestBody ReasonRequest body) {
        tournaments.owned(user, tid);
        scoring.abandon(tid, matchId, RequestHeaders.parseVersion(ifMatch), body == null ? null : body.reason(),
                Audit.Actor.ORGANIZER, user.id());
        return views.view(tid, matchId);
    }

    @PostMapping("/matches/{matchId}/scoring/super-over/start")
    public MatchScoringView superOverStart(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                           @RequestHeader("If-Match") String ifMatch, @RequestBody SuperOverStartRequest body) {
        tournaments.owned(user, tid);
        superOvers.start(tid, matchId, RequestHeaders.parseVersion(ifMatch), body, Audit.Actor.ORGANIZER, user.id());
        return views.view(tid, matchId);
    }

    @PostMapping("/matches/{matchId}/scoring/submit")
    public MatchScoringView submit(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                   @RequestHeader("If-Match") String ifMatch) {
        tournaments.owned(user, tid);
        scoring.submitScorecard(tid, matchId, RequestHeaders.parseVersion(ifMatch), Audit.Actor.ORGANIZER, user.id());
        return views.view(tid, matchId);
    }

    @PostMapping("/matches/{matchId}/scoring/return")
    public MatchScoringView returnScorecard(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                            @RequestHeader("If-Match") String ifMatch, @RequestBody ReasonRequest body) {
        tournaments.owned(user, tid);
        scoring.returnScorecard(tid, matchId, RequestHeaders.parseVersion(ifMatch), body == null ? null : body.reason(),
                Audit.Actor.ORGANIZER, user.id());
        return views.view(tid, matchId);
    }

    @PostMapping("/matches/{matchId}/scoring/confirm")
    public MatchScoringView confirm(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                    @RequestHeader("If-Match") String ifMatch) {
        tournaments.owned(user, tid);
        scoring.confirmResult(tid, matchId, RequestHeaders.parseVersion(ifMatch), Audit.Actor.ORGANIZER, user.id());
        return views.view(tid, matchId);
    }

    @PostMapping("/matches/{matchId}/scoring/corrections")
    public CorrectionRequestView propose(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                         @RequestHeader("Idempotency-Key") UUID idempotencyKey,
                                         @RequestBody CorrectionProposeRequest body) {
        tournaments.owned(user, tid);
        return corrections.propose(tid, matchId, idempotencyKey, body.deliveryId(), body.proposedChange(), body.reason(),
                "ORGANIZER", Audit.Actor.ORGANIZER, user.id());
    }

    @PostMapping("/matches/{matchId}/scoring/corrections/{id}/decide")
    public CorrectionRequestView decide(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                        @PathVariable UUID id, @RequestBody CorrectionDecideRequest body) {
        tournaments.owned(user, tid);
        return corrections.decide(tid, matchId, id, body.approve(), body.approveVoid(), Audit.Actor.ORGANIZER, user.id());
    }

    @PostMapping("/matches/{matchId}/scoring/reopen")
    public MatchScoringView reopen(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                   @RequestHeader("If-Match") String ifMatch, @RequestBody ReasonRequest body) {
        tournaments.owned(user, tid);
        corrections.reopenOfficialResult(tid, matchId, RequestHeaders.parseVersion(ifMatch),
                body == null ? null : body.reason(), Audit.Actor.ORGANIZER, user.id());
        return views.view(tid, matchId);
    }

    /** BR-COR-07: after {@code /reopen}, applies a new winner - bracket protection via {@code replaceWinner}. */
    @PostMapping("/matches/{matchId}/scoring/reopen/winner")
    public MatchScoringView replaceWinner(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                          @RequestHeader("If-Match") String ifMatch, @RequestBody ReplaceWinnerRequest body) {
        tournaments.owned(user, tid);
        corrections.replaceWinner(tid, matchId, RequestHeaders.parseVersion(ifMatch), body.newWinnerTeamId(),
                Audit.Actor.ORGANIZER, user.id());
        return views.view(tid, matchId);
    }

    @PostMapping("/matches/{matchId}/scoring/super-over/outcome")
    public MatchScoringView superOverOutcome(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID matchId,
                                             @RequestHeader("If-Match") String ifMatch, @RequestBody SuperOverOutcomeRequest body) {
        tournaments.owned(user, tid);
        superOvers.recordOutcome(tid, matchId, RequestHeaders.parseVersion(ifMatch), body.roundNumber(),
                body.winnerTeamId(), body.tiedAgain(), Audit.Actor.ORGANIZER, user.id());
        return views.view(tid, matchId);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/ScoringDtos.java -->
### `app/src/main/java/com/bolibazz/scoring/ScoringDtos.java`
```java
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
                                   CorrectionRequestView pendingCorrection, int version, int oversLimit) {
    }

    public record DeliveryView(UUID id, String innings, int overNumber, int ballInOver, int sequence, String control,
                               int runsBatter, int runsExtra, boolean isLegal, boolean freeHit,
                               UUID dismissedSquadMemberId, String dismissalType, boolean voided, String enteredBy) {
    }

    public record StandingsRow(UUID teamId, String teamName, int played, int won, int lost, int tied, int noResult,
                               int points, double nrr) {
    }

    public record TossRequest(UUID wonByTeamId, String decision) {
    }

    public record BallRequest(int ballNumber, String control, Integer runs, String dismissal,
                              UUID dismissedSquadMemberId, UUID strikerAfter, UUID nonStrikerAfter,
                              UUID bowlerSquadMemberId, UUID strikerSquadMemberId, UUID nonStrikerSquadMemberId) {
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
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/ScoringMatchRepository.java -->
### `app/src/main/java/com/bolibazz/scoring/ScoringMatchRepository.java`
```java
package com.bolibazz.scoring;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * The scoring columns on `match` (LLD §B.2 "match additions"), kept separate from fixtures' {@code MatchRepository}
 * so slice B never touches slice A's... no, module 4's fixtures code (contract §3: "so slice B leaves
 * fixtures/MatchRepository untouched").
 */
@Repository
public class ScoringMatchRepository {

    public record ScoringMatchRow(UUID id, UUID tournamentId, String stage, String slotLabel, UUID homeTeamId,
                                  UUID awayTeamId, String status, UUID winnerTeamId, UUID repeatBowlerTeamId,
                                  UUID tossWonByTeamId, String tossDecision, String currentInnings,
                                  boolean freeHitPending, String tieResolution, Integer repeatBowlerConfirmedOver,
                                  String resultType, int version, String officialSnapshotJson,
                                  Integer oversOverride, String scoringSessionId, Integer scoringCredentialVersion) {

        /** This match's overs per side: the organizer's pre-toss reduction (BR-MAT-06) or the tournament rule. */
        public int oversLimit(com.bolibazz.tournament.rules.Rules rules) {
            return oversOverride != null ? oversOverride : rules.oversPerSide() == null ? 0 : rules.oversPerSide();
        }
    }

    private static final String COLS = """
            id, tournament_id, stage, slot_label, home_team_id, away_team_id, status, winner_team_id,
            repeat_bowler_team_id, toss_won_by_team_id, toss_decision, current_innings, free_hit_pending,
            tie_resolution, repeat_bowler_confirmed_over, result_type, version,
            official_snapshot::text AS official_snapshot_text, overs_override, scoring_session_id,
            scoring_credential_version""";

    private final JdbcClient jdbc;

    public ScoringMatchRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<ScoringMatchRow> find(UUID tid, UUID matchId) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid AND id = :id")
                .param("tid", tid).param("id", matchId).query(ScoringMatchRepository::map).optional();
    }

    public Optional<ScoringMatchRow> findForUpdate(UUID tid, UUID matchId) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid AND id = :id FOR UPDATE")
                .param("tid", tid).param("id", matchId).query(ScoringMatchRepository::map).optional();
    }

    /** A scorer only ever knows their own tournament id (R1): resolve by (tournamentId, matchId), 404 on a miss. */
    public Optional<ScoringMatchRow> findForScorer(UUID scorerTournamentId, UUID matchId) {
        return find(scorerTournamentId, matchId);
    }

    public boolean recordToss(UUID tid, UUID matchId, UUID wonByTeamId, String decision, String battingTeamFirstInnings,
                              int expectedVersion) {
        return jdbc.sql("""
                UPDATE match SET status = 'LIVE', toss_won_by_team_id = :won, toss_decision = :decision,
                                current_innings = '1', result_type = NULL, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("won", wonByTeamId).param("decision", decision).param("tid", tid).param("id", matchId)
                .param("v", expectedVersion).update() == 1;
    }

    public boolean setStatus(UUID tid, UUID matchId, String status, int expectedVersion) {
        return jdbc.sql("""
                UPDATE match SET status = :status, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("status", status).param("tid", tid).param("id", matchId).param("v", expectedVersion).update() == 1;
    }

    public boolean setStatusAndCurrentInnings(UUID tid, UUID matchId, String status, String currentInnings,
                                              int expectedVersion) {
        return jdbc.sql("""
                UPDATE match SET status = :status, current_innings = :innings, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("status", status).param("innings", currentInnings).param("tid", tid).param("id", matchId)
                .param("v", expectedVersion).update() == 1;
    }

    public boolean setStatusAndResult(UUID tid, UUID matchId, String status, String resultType, UUID winnerTeamId,
                                      int expectedVersion) {
        return jdbc.sql("""
                UPDATE match SET status = :status, result_type = :resultType, winner_team_id = :winner,
                                updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("status", status).param("resultType", resultType).param("winner", winnerTeamId)
                .param("tid", tid).param("id", matchId).param("v", expectedVersion).update() == 1;
    }

    public void setCurrentInnings(UUID tid, UUID matchId, String innings) {
        jdbc.sql("UPDATE match SET current_innings = :i, updated_at = now(), version = version + 1 "
                        + "WHERE tournament_id = :tid AND id = :id")
                .param("i", innings).param("tid", tid).param("id", matchId).update();
    }

    public boolean setOversOverride(UUID tid, UUID matchId, int overs, int expectedVersion) {
        return jdbc.sql("""
                UPDATE match SET overs_override = :o, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("o", overs).param("tid", tid).param("id", matchId).param("v", expectedVersion).update() == 1;
    }

    /** One-device claim (BR-ACC-03a); a null session releases it. Doesn't bump the version: it isn't a match change. */
    public void setScoringClaim(UUID tid, UUID matchId, String sessionId, Integer credentialVersion) {
        jdbc.sql("UPDATE match SET scoring_session_id = :s, scoring_credential_version = :c "
                        + "WHERE tournament_id = :tid AND id = :id")
                .param("s", sessionId).param("c", credentialVersion).param("tid", tid).param("id", matchId).update();
    }

    /** Another live match this scorer login is scoring (BR-ACC-03a), as "Home v Away". */
    public Optional<String> otherScorerLiveMatch(UUID tid, UUID matchId, int credentialVersion) {
        return jdbc.sql("""
                SELECT coalesce(h.name, 'TBD') || ' v ' || coalesce(a.name, 'TBD')
                FROM match m LEFT JOIN team h ON h.id = m.home_team_id LEFT JOIN team a ON a.id = m.away_team_id
                WHERE m.tournament_id = :tid AND m.id <> :id AND m.status IN ('LIVE', 'SUPER_OVER')
                  AND m.scoring_session_id IS NOT NULL AND m.scoring_credential_version = :c
                LIMIT 1""")
                .param("tid", tid).param("id", matchId).param("c", credentialVersion).query(String.class).optional();
    }

    public void setFreeHitPending(UUID tid, UUID matchId, boolean pending) {
        jdbc.sql("UPDATE match SET free_hit_pending = :p, updated_at = now(), version = version + 1 "
                        + "WHERE tournament_id = :tid AND id = :id")
                .param("p", pending).param("tid", tid).param("id", matchId).update();
    }

    public void setTieResolution(UUID tid, UUID matchId, String tieResolution) {
        jdbc.sql("UPDATE match SET tie_resolution = :t, updated_at = now(), version = version + 1 "
                        + "WHERE tournament_id = :tid AND id = :id")
                .param("t", tieResolution).param("tid", tid).param("id", matchId).update();
    }

    /** Every Official/abandoned/walkover result for the tournament (BR-STD-01), preserving UNDER_CORRECTION snapshots. */
    public List<ScoringMatchRow> listOfficial(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid"
                        + " AND (status IN ('OFFICIAL', 'WALKOVER', 'ABANDONED_BOTH_ABSENT')"
                        + " OR (status = 'UNDER_CORRECTION' AND official_snapshot IS NOT NULL))")
                .param("tid", tid).query(ScoringMatchRepository::map).list();
    }

    /** Official/abandoned/walkover LEAGUE-stage matches only (C-10/C-74/BR-STD-01), preserving UNDER_CORRECTION snapshots. */
    public List<ScoringMatchRow> listOfficialLeague(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid AND stage = 'LEAGUE'"
                        + " AND (status IN ('OFFICIAL', 'WALKOVER', 'ABANDONED_BOTH_ABSENT')"
                        + " OR (status = 'UNDER_CORRECTION' AND official_snapshot IS NOT NULL))")
                .param("tid", tid).query(ScoringMatchRepository::map).list();
    }

    public void setOfficialSnapshot(UUID tid, UUID matchId, String snapshotJson) {
        jdbc.sql("UPDATE match SET official_snapshot = CAST(:snap AS jsonb) WHERE tournament_id = :tid AND id = :id")
                .param("snap", snapshotJson).param("tid", tid).param("id", matchId).update();
    }

    public List<ScoringMatchRow> listByStage(UUID tid, String stage) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid AND stage = :stage")
                .param("tid", tid).param("stage", stage).query(ScoringMatchRepository::map).list();
    }

    public void setRepeatBowlerConfirmedOver(UUID tid, UUID matchId, Integer overNumber) {
        jdbc.sql("UPDATE match SET repeat_bowler_confirmed_over = :o, updated_at = now(), version = version + 1 "
                        + "WHERE tournament_id = :tid AND id = :id")
                .param("o", overNumber).param("tid", tid).param("id", matchId).update();
    }

    public void clearRepeatBowlerConfirmedOver(UUID tid, UUID matchId) {
        jdbc.sql("UPDATE match SET repeat_bowler_confirmed_over = NULL, updated_at = now(), version = version + 1 "
                        + "WHERE tournament_id = :tid AND id = :id")
                .param("tid", tid).param("id", matchId).update();
    }

    public void setResultAndTieResolution(UUID tid, UUID matchId, String resultType, String tieResolution,
                                          UUID winnerTeamId) {
        jdbc.sql("""
                UPDATE match SET result_type = :resultType, tie_resolution = :tieResolution, winner_team_id = :winner,
                                updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id""")
                .param("resultType", resultType).param("tieResolution", tieResolution)
                .param("winner", winnerTeamId).param("tid", tid).param("id", matchId).update();
    }

    /** Transitions a tied match into SUPER_OVER waiting for player nominations (current_innings cleared). */
    public void enterSuperOverWaitingForNomination(UUID tid, UUID matchId) {
        jdbc.sql("""
                UPDATE match SET status = 'SUPER_OVER', current_innings = NULL, free_hit_pending = false,
                                tie_resolution = 'SUPER_OVER', result_type = 'SUPER_OVER', winner_team_id = NULL,
                                repeat_bowler_confirmed_over = NULL, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id""")
                .param("tid", tid).param("id", matchId).update();
    }

    static ScoringMatchRow map(ResultSet rs, int n) throws SQLException {
        Integer confirmedOver = (Integer) rs.getObject("repeat_bowler_confirmed_over");
        return new ScoringMatchRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), rs.getString("stage"),
                rs.getString("slot_label"), (UUID) rs.getObject("home_team_id"), (UUID) rs.getObject("away_team_id"),
                rs.getString("status"), (UUID) rs.getObject("winner_team_id"), (UUID) rs.getObject("repeat_bowler_team_id"),
                (UUID) rs.getObject("toss_won_by_team_id"), rs.getString("toss_decision"), rs.getString("current_innings"),
                rs.getBoolean("free_hit_pending"), rs.getString("tie_resolution"), confirmedOver,
                rs.getString("result_type"), rs.getInt("version"), rs.getString("official_snapshot_text"),
                (Integer) rs.getObject("overs_override"), rs.getString("scoring_session_id"),
                (Integer) rs.getObject("scoring_credential_version"));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/ScoringService.java -->
### `app/src/main/java/com/bolibazz/scoring/ScoringService.java`
```java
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
        if (body == null || body.wonByTeamId() == null || body.decision() == null) {
            throw ApiException.unprocessable("TOSS_INVALID", "Record who won the toss and their decision.");
        }
        if (device != null) {
            // BR-ACC-03a: the scorer login can have only one match in progress.
            matches.otherScorerLiveMatch(tid, matchId, device.credentialVersion()).ifPresent(other -> {
                throw new ApiException(HttpStatus.CONFLICT, "SCORER_MATCH_IN_PROGRESS",
                        "Finish or suspend " + other + " first.");
            });
        }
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
        if (restoringInnings1 && !"1".equals(innings)) {
            throw ApiException.unprocessable("INNINGS2_SUSPENDED",
                    "Innings 2 is suspended until the innings-1 correction is resolved.");
        }
        if (!restoringInnings1 && !"LIVE".equals(m.status()) && !"SUPER_OVER".equals(m.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "MATCH_NOT_LIVE", "This match isn't live right now.");
        }
        if (innings == null) {
            throw new ApiException(HttpStatus.CONFLICT, "SUPER_OVER_NOMINATION_REQUIRED",
                    "Nominate Super Over players before recording balls.");
        }
        String hash = idempotencyKey + "|" + body.ballNumber() + "|" + body.control() + "|" + body.runs()
                + "|" + body.dismissal() + "|" + body.dismissedSquadMemberId();
        if (!idempotency.claim(actorId, idempotencyKey, hash)) {
            IdempotencyRepository.Entry previous = idempotency.find(actorId, idempotencyKey).orElseThrow();
            if (!previous.requestHash().equals(hash)) {
                throw ApiException.unprocessable("IDEMPOTENCY_KEY_REUSED",
                        "This request key was already used for a different ball. Reload and try again.");
            }
            // Retried identical request (C-73/BR-SCO-13a): already recorded, return current state.
            return matches.find(tid, matchId).orElseThrow();
        }

        List<DeliveryRow> rows = deliveries.byMatchAndInnings(tid, matchId, innings);
        int nextSequence = rows.size() + 1;
        if (body.ballNumber() != nextSequence) {
            throw ApiException.unprocessable("STALE_BALL_NUMBER", "Someone else already scored this ball. Reload to see it.");
        }

        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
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
                        overNumber, MatchResultCalculator.bowlingPattern(rules))
                && !overNumberConfirmed(m, overNumber)) {
            throw ApiException.unprocessable("REPEAT_BOWLER_CONFIRMATION_REQUIRED",
                    "The batting side must confirm this over's bowler before the first ball.");
        }

        if (body.runs() != null && body.runs() < 0 || control == Control.RUNS && (body.runs() == null || body.runs() < 1)) {
            throw ApiException.unprocessable("RUNS_INVALID", "Enter the number of runs the batters completed (1 or more).");
        }
        Derived derived;
        try {
            derived = DeliveryOutcome.derive(control, body.runs(), body.dismissal(), m.freeHitPending());
        } catch (IllegalArgumentException e) {
            throw ApiException.unprocessable("BALL_INVALID", e.getMessage());
        }
        DeliveryRow prev = lastActive(rows);
        boolean newOver = prev != null && overNumber > prev.overNumber();
        if (newOver && body.bowlerSquadMemberId() != null && ("1".equals(innings) || "2".equals(innings))
                && !BowlerEligibility.canBowl(body.bowlerSquadMemberId(), toBalls(rows))) {
            throw ApiException.unprocessable("BOWLER_CONSECUTIVE_OVERS",
                    "The same bowler can't bowl two overs in a row. Pick a different bowler for this over.");
        }
        // BR-SCO-12: the server decides who faces. Only a wicket (incoming batter) or the first ball takes the client's pair.
        UUID striker = body.strikerSquadMemberId();
        UUID nonStriker = body.nonStrikerSquadMemberId();
        if (prev != null && prev.dismissedSquadMemberId() == null) {
            UUID[] ends = ScoringViewService.nextEnds(prev);
            striker = ends[0];
            nonStriker = ends[1];
        }
        int ballInOver = currentBallInOver(rows, derived.legalBall());
        int sequence = deliveries.nextSequence(tid, matchId, innings);
        boolean confirmedThisOver = m.repeatBowlerConfirmedOver() != null && m.repeatBowlerConfirmedOver() == overNumber;
        deliveries.insert(Ids.newId(), tid, matchId, innings, overNumber, ballInOver, sequence,
                body.bowlerSquadMemberId(), striker, nonStriker,
                control.name(), derived.batterRuns(), derived.extraRuns(), derived.legalBall(), derived.freeHitNext(),
                body.dismissedSquadMemberId(), body.dismissal(), confirmedThisOver, actor.name());
        claim(tid, matchId, device);
        matches.setFreeHitPending(tid, matchId, derived.freeHitNext());
        advanceInningsIfComplete(tid, m, innings, rules, actor, actorId);
        idempotency.complete(actorId, idempotencyKey, matchId, 200);
        events.publish(tid, "MATCH", matchId, "BALL_RECORDED", Map.of("innings", innings));
        return matches.find(tid, matchId).orElseThrow();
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
        fixtures.walkoverFromScoring(tid, matchId, presentTeamId, reason);
        audit.record(tid, actor, actorId, "MATCH_WALKOVER_RECORDED", "match", matchId, null,
                Map.of("presentTeamId", presentTeamId, "reason", reason == null ? "" : reason));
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
        if (!matches.setStatusAndResult(tid, matchId, "OFFICIAL", "ABANDONED", m.winnerTeamId(), expectedVersion)) {
            throw staleMatch(tid, matchId);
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
        if ("2".equals(m.currentInnings()) && m.resultType() == null && m.winnerTeamId() == null) {
            Rules rules = rulesRepo.find(tid).orElseThrow().rules();
            resolveNormalInnings2Outcome(tid, m, rules, true, actor, actorId);
            m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
            if ("SUPER_OVER".equals(m.status())) {
                return m;
            }
            expectedVersion = m.version();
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

    List<Ball> toBalls(List<DeliveryRow> rows) {
        return rows.stream().map(ScoringService::toBall).toList();
    }

    public static Ball toBall(DeliveryRow r) {
        return new Ball(r.id(), r.innings(), r.overNumber(), r.ballInOver(), r.sequence(), r.bowlerSquadMemberId(),
                r.strikerSquadMemberId(), r.nonStrikerSquadMemberId(), Control.valueOf(r.outcome()), r.runsBatter(),
                r.runsExtra(), r.isLegal(), r.freeHit(), r.dismissedSquadMemberId(), r.dismissalType(),
                r.repeatBowlerConfirmed(), r.voided());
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
        return last.isLegal() && last.ballInOver() >= 6 ? last.overNumber() + 1 : last.overNumber();
    }

    private static int currentBallInOver(List<DeliveryRow> rows, boolean legal) {
        DeliveryRow last = lastActive(rows);
        if (!legal) {
            return last == null ? 0 : last.ballInOver();
        }
        if (last == null) {
            return 1;
        }
        return last.isLegal() && last.ballInOver() >= 6 ? 1 : last.ballInOver() + 1;
    }

    private static boolean overNumberConfirmed(ScoringMatchRow m, int overNumber) {
        return m.repeatBowlerConfirmedOver() != null && m.repeatBowlerConfirmedOver() == overNumber;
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
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/ScoringViewService.java -->
### `app/src/main/java/com/bolibazz/scoring/ScoringViewService.java`
```java
package com.bolibazz.scoring;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.scoring.CorrectionRequestRepository.CorrectionRow;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.PublicScoringDtos.PublicDeliveryView;
import com.bolibazz.scoring.PublicScoringDtos.PublicMatchScoringView;
import com.bolibazz.scoring.ScoringDtos.CorrectionRequestView;
import com.bolibazz.scoring.ScoringDtos.DeliveryView;
import com.bolibazz.scoring.ScoringDtos.MatchScoringView;
import com.bolibazz.scoring.ScoringDtos.ScoreView;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.scoring.rules.BowlerEligibility;
import com.bolibazz.scoring.rules.CorrectionImpact;
import com.bolibazz.scoring.rules.MatchFigures;
import com.bolibazz.scoring.rules.MatchResultCalculator;
import com.bolibazz.standings.LeaderboardService;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchPlayerCards;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.rules.Rules;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read models for the scorer/organizer screen and the public viewer (LLD §B.4). Both share the same shape minus
 * {@code version}/{@code pendingCorrection} (contract §5); the viewer gets a status string instead.
 */
@Service
public class ScoringViewService {

    public record RosterEntry(UUID squadMemberId, String name, UUID teamId) {
    }

    private final ScoringMatchRepository matches;
    private final DeliveryRepository deliveries;
    private final CorrectionRequestRepository corrections;
    private final SquadMemberRepository squadMembers;
    private final ApplicantRepository applicants;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final LeaderboardService leaderboards;

    public ScoringViewService(ScoringMatchRepository matches, DeliveryRepository deliveries,
                              CorrectionRequestRepository corrections, SquadMemberRepository squadMembers,
                              ApplicantRepository applicants, RulesRepository rulesRepo, TeamRepository teams,
                              LeaderboardService leaderboards) {
        this.matches = matches;
        this.deliveries = deliveries;
        this.corrections = corrections;
        this.squadMembers = squadMembers;
        this.applicants = applicants;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.leaderboards = leaderboards;
    }

    @Transactional(readOnly = true)
    public MatchScoringView view(UUID tid, UUID matchId) {
        ScoringMatchRow m = matches.find(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        String innings = m.currentInnings();
        List<DeliveryRow> rows = innings == null ? List.of() : deliveries.byMatchAndInnings(tid, matchId, innings);
        MatchFigures figures = CorrectionImpact.recalculate(rows.stream().map(ScoringService::toBall).toList());
        DeliveryRow last = lastActive(rows);
        CorrectionRow pending = corrections.pendingForMatch(tid, matchId).orElse(null);
        boolean repeatBowlerNeeded = isRepeatBowlerConfirmationNeeded(tid, m, innings, rows);
        UUID[] ends = nextEnds(last);
        int oversLimit = m.oversLimit(rulesRepo.find(tid).orElseThrow().rules());
        return new MatchScoringView(matchId, m.status(), innings, battingTeamId(m, innings),
                new ScoreView(figures.runs(), figures.wickets(), figures.legalBalls()), target(tid, matchId, innings),
                ends[0], ends[1], last == null ? null : last.bowlerSquadMemberId(), figures.freeHitPending(),
                repeatBowlerNeeded, pending == null ? null : correctionView(pending), m.version(), oversLimit);
    }

    @Transactional(readOnly = true)
    public List<DeliveryView> deliveries(UUID tid, UUID matchId) {
        matches.find(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        return deliveries.byMatch(tid, matchId).stream()
                .map(r -> new DeliveryView(r.id(), r.innings(), r.overNumber(), r.ballInOver(), r.sequence(), r.outcome(),
                        r.runsBatter(), r.runsExtra(), r.isLegal(), r.freeHit(), r.dismissedSquadMemberId(),
                        r.dismissalType(), r.voided(), r.enteredBy()))
                .toList();
    }

    /**
     * Who is on strike and at the other end for the next ball (BR-SCO-12): the last ball's batters, swapped after odd
     * completed runs and again at the end of an over. A dismissed batter's place is left empty for the incoming batter.
     */
    static UUID[] nextEnds(DeliveryRow last) {
        if (last == null) {
            return new UUID[] {null, null};
        }
        UUID striker = last.strikerSquadMemberId();
        UUID non = last.nonStrikerSquadMemberId();
        int running = switch (last.outcome()) {
            case "RUNS", "NO_BALL" -> last.runsBatter();
            case "WIDE" -> last.runsExtra() - 1;
            default -> 0;
        };
        boolean swap = running % 2 == 1;
        if (last.isLegal() && last.ballInOver() >= 6) {
            swap = !swap;
        }
        if (swap) {
            UUID t = striker;
            striker = non;
            non = t;
        }
        UUID out = last.dismissedSquadMemberId();
        return new UUID[] {striker != null && striker.equals(out) ? null : striker, non != null && non.equals(out) ? null : non};
    }

    /** Scorer-reachable roster read (gap flagged by slice C): squad-member id/name/team for this match's two teams. */
    @Transactional(readOnly = true)
    public List<RosterEntry> roster(UUID tid, UUID matchId) {
        ScoringMatchRow m = matches.find(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        List<RosterEntry> out = new java.util.ArrayList<>();
        for (UUID teamId : List.of(m.homeTeamId(), m.awayTeamId())) {
            if (teamId == null) {
                continue;
            }
            for (MemberRow member : squadMembers.listByTeam(tid, teamId)) {
                String name = applicants.find(tid, member.applicantId()).map(ApplicantRepository.ApplicantRow::name).orElse("");
                out.add(new RosterEntry(member.id(), name, teamId));
            }
        }
        return out;
    }

    @Transactional(readOnly = true)
    public PublicMatchScoringView publicView(UUID tid, UUID matchId) {
        ScoringMatchRow m = matches.find(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        String innings = m.currentInnings();
        List<DeliveryRow> rows = innings == null ? List.of() : deliveries.byMatchAndInnings(tid, matchId, innings);
        MatchFigures figures = CorrectionImpact.recalculate(rows.stream().map(ScoringService::toBall).toList());
        DeliveryRow last = lastActive(rows);
        boolean pending = corrections.pendingForMatch(tid, matchId).isPresent();
        String statusMessage = statusMessage(m.status(), pending);

        Map<UUID, String> teamNames = teams.list(tid).stream()
                .collect(Collectors.toMap(TeamRow::id, TeamRow::name));
        UUID batTeamId = battingTeamId(m, innings);
        UUID bowlTeamId = bowlingTeamId(m, innings);
        Map<UUID, String> playerNames = new HashMap<>();
        for (RosterEntry r : roster(tid, matchId)) {
            playerNames.put(r.squadMemberId(), r.name());
        }
        List<String> lastSix = rows.stream()
                .filter(d -> !d.voided())
                .skip(Math.max(0, rows.stream().filter(d -> !d.voided()).count() - 6))
                .map(ScoringViewService::shortBallBadge)
                .toList();
        MatchPlayerCards cards = leaderboards.matchCards(tid, m);
        int oversLimit = m.oversLimit(rules);
        UUID[] ends = nextEnds(last);

        return new PublicMatchScoringView(matchId, m.status(), statusMessage, innings,
                batTeamId, batTeamId == null ? null : teamNames.get(batTeamId),
                bowlTeamId == null ? null : teamNames.get(bowlTeamId),
                m.homeTeamId() == null ? null : teamNames.get(m.homeTeamId()),
                m.awayTeamId() == null ? null : teamNames.get(m.awayTeamId()),
                oversLimit,
                new ScoreView(figures.runs(), figures.wickets(), figures.legalBalls()), target(tid, matchId, innings),
                ends[0], ends[0] == null ? null : playerNames.get(ends[0]),
                ends[1], ends[1] == null ? null : playerNames.get(ends[1]),
                last == null ? null : last.bowlerSquadMemberId(),
                last == null || last.bowlerSquadMemberId() == null ? null : playerNames.get(last.bowlerSquadMemberId()),
                figures.freeHitPending(), lastSix, cards.batters(), cards.bowlers(), cards.topPerformer());
    }

    private static String shortBallBadge(DeliveryRow d) {
        if (d.dismissedSquadMemberId() != null || "BOX_OUT".equals(d.outcome()) || "WICKET".equals(d.outcome())) {
            return "W";
        }
        return switch (d.outcome()) {
            case "DOT" -> "•";
            case "ONE" -> "1";
            case "TWO" -> "2";
            case "WIDE" -> d.runsExtra() > 1 ? "WD+" + (d.runsExtra() - 1) : "WD";
            case "NO_BALL" -> d.runsBatter() > 0 ? "NB+" + d.runsBatter() : "NB";
            default -> String.valueOf(d.runsBatter() + d.runsExtra());
        };
    }

    @Transactional(readOnly = true)
    public List<PublicDeliveryView> publicDeliveries(UUID tid, UUID matchId) {
        return deliveries.byMatch(tid, matchId).stream()
                .map(r -> new PublicDeliveryView(r.id(), r.innings(), r.overNumber(), r.ballInOver(), r.sequence(),
                        r.outcome(), r.runsBatter(), r.runsExtra(), r.isLegal(), r.freeHit(), r.dismissedSquadMemberId(),
                        r.dismissalType(), r.voided()))
                .toList();
    }

    private static String statusMessage(String status, boolean correctionPending) {
        if (correctionPending) {
            return "OFFICIAL".equals(status) || "UNDER_CORRECTION".equals(status) ? "Under correction" : "Correction under review";
        }
        return switch (status) {
            case "AWAITING_CONFIRMATION" -> "Awaiting organizer confirmation";
            case "RETURNED" -> "Returned for correction";
            case "UNDER_CORRECTION" -> "Under correction";
            case "SUSPENDED", "INNINGS2_SUSPENDED" -> "Suspended";
            default -> null;
        };
    }

    /** Innings 2's target is innings 1's runs + 1 (BR-MAT-10); Super Over B's target is SO A's runs + 1. */
    private Integer target(UUID tid, UUID matchId, String innings) {
        if ("2".equals(innings)) {
            List<DeliveryRow> innings1 = deliveries.byMatchAndInnings(tid, matchId, "1");
            return CorrectionImpact.recalculate(innings1.stream().map(ScoringService::toBall).toList()).runs() + 1;
        }
        if (innings != null && innings.startsWith("SO") && innings.endsWith("B")) {
            String firstSo = innings.substring(0, innings.length() - 1);
            List<DeliveryRow> so1 = deliveries.byMatchAndInnings(tid, matchId, firstSo);
            return CorrectionImpact.recalculate(so1.stream().map(ScoringService::toBall).toList()).runs() + 1;
        }
        return null;
    }

    static UUID battingTeamId(ScoringMatchRow m, String innings) {
        if (innings == null || m.tossWonByTeamId() == null) {
            return null;
        }
        boolean wonByBatsFirst = "BAT".equals(m.tossDecision());
        UUID firstBattingTeam = wonByBatsFirst ? m.tossWonByTeamId()
                : (m.tossWonByTeamId().equals(m.homeTeamId()) ? m.awayTeamId() : m.homeTeamId());
        UUID secondBattingTeam = firstBattingTeam.equals(m.homeTeamId()) ? m.awayTeamId() : m.homeTeamId();
        if ("1".equals(innings)) {
            return firstBattingTeam;
        }
        if ("2".equals(innings)) {
            return secondBattingTeam;
        }
        if (innings.startsWith("SO")) {
            // BR-SO-01: the team that batted second in the match bats first in the Super Over ("SO1"),
            // and the first-batting team bats second ("SO1B").
            return innings.endsWith("B") ? firstBattingTeam : secondBattingTeam;
        }
        return secondBattingTeam;
    }

    static UUID bowlingTeamId(ScoringMatchRow m, String innings) {
        UUID batting = battingTeamId(m, innings);
        if (batting == null) {
            return null;
        }
        return batting.equals(m.homeTeamId()) ? m.awayTeamId() : m.homeTeamId();
    }

    private boolean isRepeatBowlerConfirmationNeeded(UUID tid, ScoringMatchRow m, String innings, List<DeliveryRow> rows) {
        if (m.repeatBowlerTeamId() == null || !("1".equals(innings) || "2".equals(innings))) {
            return false;
        }
        UUID bowling = bowlingTeamId(m, innings);
        int nextOver = nextOverNumber(rows);
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        if (!BowlerEligibility.repeatBowlerOverNeedsConfirmation(
                m.repeatBowlerTeamId(), bowling, nextOver, MatchResultCalculator.bowlingPattern(rules))) {
            return false;
        }
        return m.repeatBowlerConfirmedOver() == null || !m.repeatBowlerConfirmedOver().equals(nextOver);
    }

    private static DeliveryRow lastActive(List<DeliveryRow> rows) {
        for (int i = rows.size() - 1; i >= 0; i--) {
            if (!rows.get(i).voided()) {
                return rows.get(i);
            }
        }
        return null;
    }

    private static Integer nextOverNumber(List<DeliveryRow> rows) {
        DeliveryRow last = lastActive(rows);
        if (last == null) {
            return 1;
        }
        return last.isLegal() && last.ballInOver() >= 6 ? last.overNumber() + 1 : last.overNumber();
    }

    private CorrectionRequestView correctionView(CorrectionRow c) {
        return new CorrectionRequestView(c.id(), c.deliveryId(), Map.of(), Map.of(), c.reason(), c.proposedBy(),
                c.status(), c.requiresVoidApproval(), null);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/ScoringViewerController.java -->
### `app/src/main/java/com/bolibazz/scoring/ScoringViewerController.java`
```java
package com.bolibazz.scoring;

import com.bolibazz.scoring.PublicScoringDtos.PublicDeliveryView;
import com.bolibazz.scoring.PublicScoringDtos.PublicMatchScoringView;
import com.bolibazz.viewer.ViewerCodeGuard;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public viewer endpoints for live scoring and standings (LLD §B.5, contract §3/§5): same shapes as the organizer
 * screen, built through an explicit allow-list ({@link ScoringViewService#publicView}, AGENTS rule 3).
 */
@RestController
@RequestMapping("/api/v1/viewer/{code}")
public class ScoringViewerController {

    private final ViewerCodeGuard guard;
    private final ScoringViewService views;

    public ScoringViewerController(ViewerCodeGuard guard, ScoringViewService views) {
        this.guard = guard;
        this.views = views;
    }

    @GetMapping("/matches/{matchId}/scoring")
    public ResponseEntity<PublicMatchScoringView> view(@PathVariable String code, @PathVariable UUID matchId,
                                                       HttpServletRequest request) {
        UUID tid = guard.resolve(code, request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(views.publicView(tid, matchId));
    }

    @GetMapping("/matches/{matchId}/scoring/deliveries")
    public ResponseEntity<List<PublicDeliveryView>> deliveries(@PathVariable String code, @PathVariable UUID matchId,
                                                               HttpServletRequest request) {
        UUID tid = guard.resolve(code, request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(views.publicDeliveries(tid, matchId));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/SuperOverRepository.java -->
### `app/src/main/java/com/bolibazz/scoring/SuperOverRepository.java`
```java
package com.bolibazz.scoring;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** `super_over` rounds: nominated batters/bowler per team, chained until a winner (LLD §B.2, BR-SO-03). */
@Repository
public class SuperOverRepository {

    public record SuperOverRow(UUID id, UUID tournamentId, UUID matchId, int roundNumber, List<UUID> teamABatters,
                               List<UUID> teamBBatters, UUID teamABowler, UUID teamBBowler, UUID winnerTeamId) {
    }

    private static final String COLS = """
            id, tournament_id, match_id, round_number, team_a_batters, team_b_batters, team_a_bowler, team_b_bowler,
            winner_team_id""";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public SuperOverRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void insert(UUID id, UUID tid, UUID matchId, int roundNumber, List<UUID> teamABatters,
                       List<UUID> teamBBatters, UUID teamABowler, UUID teamBBowler) {
        jdbc.sql("""
                INSERT INTO super_over (id, tournament_id, match_id, round_number, team_a_batters, team_b_batters,
                                        team_a_bowler, team_b_bowler)
                VALUES (:id, :tid, :match, :round, CAST(:a AS jsonb), CAST(:b AS jsonb), :bowlerA, :bowlerB)""")
                .param("id", id).param("tid", tid).param("match", matchId).param("round", roundNumber)
                .param("a", json.writeValueAsString(teamABatters)).param("b", json.writeValueAsString(teamBBatters))
                .param("bowlerA", teamABowler).param("bowlerB", teamBBowler).update();
    }

    public List<SuperOverRow> byMatch(UUID tid, UUID matchId) {
        return jdbc.sql("SELECT " + COLS + " FROM super_over WHERE tournament_id = :tid AND match_id = :m ORDER BY round_number")
                .param("tid", tid).param("m", matchId).query((rs, n) -> map(rs)).list();
    }

    public Optional<SuperOverRow> latest(UUID tid, UUID matchId) {
        return jdbc.sql("SELECT " + COLS + " FROM super_over WHERE tournament_id = :tid AND match_id = :m "
                        + "ORDER BY round_number DESC LIMIT 1")
                .param("tid", tid).param("m", matchId).query((rs, n) -> map(rs)).optional();
    }

    public void setWinner(UUID tid, UUID id, UUID winnerTeamId) {
        jdbc.sql("UPDATE super_over SET winner_team_id = :w WHERE tournament_id = :tid AND id = :id")
                .param("w", winnerTeamId).param("tid", tid).param("id", id).update();
    }

    private SuperOverRow map(ResultSet rs) throws SQLException {
        return new SuperOverRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"),
                (UUID) rs.getObject("match_id"), rs.getInt("round_number"),
                readIds(rs.getString("team_a_batters")), readIds(rs.getString("team_b_batters")),
                (UUID) rs.getObject("team_a_bowler"), (UUID) rs.getObject("team_b_bowler"),
                (UUID) rs.getObject("winner_team_id"));
    }

    private List<UUID> readIds(String jsonText) {
        return jsonText == null ? List.of() : List.of(json.readValue(jsonText, UUID[].class));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/SuperOverService.java -->
### `app/src/main/java/com/bolibazz/scoring/SuperOverService.java`
```java
package com.bolibazz.scoring;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.ScoringDtos.SuperOverStartRequest;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.scoring.SuperOverRepository.SuperOverRow;
import com.bolibazz.scoring.rules.SuperOverEligibility;
import com.bolibazz.scoring.rules.SuperOverEligibility.SuperOverRound;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.viewer.TournamentEventService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Super Overs (LLD §B.4, BR-SO-01 to 05): nominated batters/bowler per team, chained rounds until a winner.
 * Scoring itself reuses {@link ScoringService#recordBall} with {@code innings = "SO" + round} for team A's turn
 * and {@code "SO" + round + "B"} for team B's (P-58's single-`delivery`-table reuse, extended per-round to the two
 * team-innings a Super Over needs - not spelled out letter-for-letter in the LLD, see shortcut note below).
 */
@Service
public class SuperOverService {

    private final ScoringMatchRepository matches;
    private final SuperOverRepository superOvers;
    private final DeliveryRepository deliveries;
    private final SquadMemberRepository squadMembers;
    private final Audit audit;
    private final TournamentEventService events;

    public SuperOverService(ScoringMatchRepository matches, SuperOverRepository superOvers,
                            DeliveryRepository deliveries, SquadMemberRepository squadMembers, Audit audit,
                            TournamentEventService events) {
        this.matches = matches;
        this.superOvers = superOvers;
        this.deliveries = deliveries;
        this.squadMembers = squadMembers;
        this.audit = audit;
        this.events = events;
    }

    @Transactional
    public ScoringMatchRow start(UUID tid, UUID matchId, int expectedVersion, SuperOverStartRequest body,
                                 Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        ScoringService.requireVersion(m, expectedVersion);
        if (body == null || body.teamABatters() == null || body.teamABatters().size() != 3
                || body.teamBBatters() == null || body.teamBBatters().size() != 3
                || body.teamABowler() == null || body.teamBBowler() == null) {
            throw ApiException.unprocessable("SUPER_OVER_NOMINATION_INVALID", "Nominate exactly 3 batters and 1 bowler per team.");
        }
        List<SuperOverRound> prior = priorRounds(tid, matchId);
        for (UUID batter : body.teamABatters()) {
            if (!SuperOverEligibility.canBat(batter, prior)) {
                throw ApiException.unprocessable("SUPER_OVER_PLAYER_INELIGIBLE", "A dismissed Super Over batter can't return.");
            }
        }
        for (UUID batter : body.teamBBatters()) {
            if (!SuperOverEligibility.canBat(batter, prior)) {
                throw ApiException.unprocessable("SUPER_OVER_PLAYER_INELIGIBLE", "A dismissed Super Over batter can't return.");
            }
        }
        if (!SuperOverEligibility.canBowl(body.teamABowler(), prior) || !SuperOverEligibility.canBowl(body.teamBBowler(), prior)) {
            throw ApiException.unprocessable("SUPER_OVER_PLAYER_INELIGIBLE", "That bowler can't repeat in the next Super Over.");
        }
        int round = superOvers.byMatch(tid, matchId).size() + 1;
        superOvers.insert(Ids.newId(), tid, matchId, round, body.teamABatters(), body.teamBBatters(), body.teamABowler(),
                body.teamBBowler());
        matches.setStatus(tid, matchId, "SUPER_OVER", expectedVersion);
        matches.setCurrentInnings(tid, matchId, "SO" + round);
        audit.record(tid, actor, actorId, "SUPER_OVER_STARTED", "match", matchId, null, Map.of("round", round));
        events.publish(tid, "MATCH", matchId, "SUPER_OVER_STARTED", Map.of("round", round));
        return matches.find(tid, matchId).orElseThrow();
    }

    /** Called once both team-innings of a round are complete (BR-SO-02/03): tied again opens the next round. */
    @Transactional
    public ScoringMatchRow recordOutcome(UUID tid, UUID matchId, int expectedVersion, int roundNumber, UUID winnerTeamId,
                                         boolean tiedAgain, Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        ScoringService.requireVersion(m, expectedVersion);
        SuperOverRow round = superOvers.byMatch(tid, matchId).stream().filter(r -> r.roundNumber() == roundNumber)
                .findFirst().orElseThrow(() -> ApiException.notFound("SUPER_OVER_ROUND_NOT_FOUND", "Super Over round not found."));
        if (tiedAgain) {
            matches.enterSuperOverWaitingForNomination(tid, matchId);
            audit.record(tid, actor, actorId, "SUPER_OVER_TIED_AGAIN", "match", matchId, null, Map.of("round", roundNumber));
            return matches.find(tid, matchId).orElseThrow();
        }
        superOvers.setWinner(tid, round.id(), winnerTeamId);
        matches.setStatusAndResult(tid, matchId, "AWAITING_CONFIRMATION", "SUPER_OVER", winnerTeamId, expectedVersion);
        audit.record(tid, actor, actorId, "SUPER_OVER_WINNER_RECORDED", "match", matchId, null,
                Map.of("round", roundNumber, "winnerTeamId", winnerTeamId));
        events.publish(tid, "MATCH", matchId, "SUPER_OVER_WINNER_RECORDED", Map.of("round", roundNumber));
        return matches.find(tid, matchId).orElseThrow();
    }

    /**
     * One {@code SuperOverRound} per team per prior round (A's shape is per-team, not per-round-with-both-teams).
     * Team id is resolved from the nominated bowler's squad membership; dismissed batters come from that
     * round's recorded deliveries (innings {@code "SO<round>"} for team A's turn, {@code "SO<round>B"} for team B's
     * - the same shortcut-documented innings convention {@link #start} uses).
     */
    private List<SuperOverRound> priorRounds(UUID tid, UUID matchId) {
        List<SuperOverRound> out = new ArrayList<>();
        for (SuperOverRow r : superOvers.byMatch(tid, matchId)) {
            UUID teamAId = teamOf(tid, r.teamABowler());
            UUID teamBId = teamOf(tid, r.teamBBowler());
            out.add(new SuperOverRound(r.roundNumber(), teamAId, r.teamABowler(), dismissedIn(tid, matchId, "SO" + r.roundNumber())));
            out.add(new SuperOverRound(r.roundNumber(), teamBId, r.teamBBowler(), dismissedIn(tid, matchId, "SO" + r.roundNumber() + "B")));
        }
        return out;
    }

    private UUID teamOf(UUID tid, UUID squadMemberId) {
        return squadMembers.find(tid, squadMemberId).map(MemberRow::teamId).orElse(null);
    }

    private List<UUID> dismissedIn(UUID tid, UUID matchId, String innings) {
        return deliveries.byMatchAndInnings(tid, matchId, innings).stream()
                .map(DeliveryRow::dismissedSquadMemberId).filter(java.util.Objects::nonNull).toList();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/rules/Ball.java -->
### `app/src/main/java/com/bolibazz/scoring/rules/Ball.java`
```java
package com.bolibazz.scoring.rules;

import java.util.UUID;

/**
 * The engine's input: one delivery, mirroring the {@code delivery} table columns (LLD v0.2 §B.2). Not a
 * repository type - no tournament/match ids, since every class here is scoped to the list it's given.
 * {@code runsBatter}/{@code runsExtra}/{@code legal} are the already-derived values (DeliveryOutcome.derive's
 * output, persisted), not the raw scorer button press.
 */
public record Ball(
        UUID id,
        String innings,
        int overNumber,
        int ballInOver,
        int sequence,
        UUID bowlerId,
        UUID strikerId,
        UUID nonStrikerId,
        Control control,
        int runsBatter,
        int runsExtra,
        boolean legal,
        boolean freeHit,
        UUID dismissedSquadMemberId,
        String dismissalType,
        boolean repeatBowlerConfirmed,
        boolean voided
) {
    public int totalRuns() {
        return runsBatter + runsExtra;
    }

    public boolean isWicket() {
        return dismissedSquadMemberId != null;
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/rules/BowlerEligibility.java -->
### `app/src/main/java/com/bolibazz/scoring/rules/BowlerEligibility.java`
```java
package com.bolibazz.scoring.rules;

import java.util.List;
import java.util.UUID;

/**
 * Bowler eligibility (BR-MAT-02/04/05a, C-69). Any lineup player may bowl (BR-MAT-02 - lineup membership
 * itself is checked elsewhere, not here); this class only enforces the no-consecutive-overs rule and the
 * repeat-bowler confirmation gate.
 */
public final class BowlerEligibility {

    private BowlerEligibility() {
    }

    /** False only when {@code bowlerId} bowled the immediately preceding over (BR-MAT-04). */
    public static boolean canBowl(UUID bowlerId, List<Ball> deliveries) {
        UUID lastBowler = OverHistory.lastOverBowler(deliveries);
        return lastBowler == null || !lastBowler.equals(bowlerId);
    }

    /**
     * Whether the batting side must confirm, before this over, that a repeat bowler will be used (C-69,
     * BR-MAT-05a). Stays pure: the caller passes the team flagged at lineup time as needing a repeat bowler
     * (from {@code match.repeat_bowler_team_id}, module 4) rather than looking it up here. A shortfall of
     * exactly one bowler always falls on the pattern's last over, since every other over can still be covered
     * by a fresh bowler.
     */
    public static boolean repeatBowlerOverNeedsConfirmation(
            UUID repeatBowlerTeamId, UUID bowlingTeamId, int overNumber, List<Integer> pattern) {
        if (repeatBowlerTeamId == null || !repeatBowlerTeamId.equals(bowlingTeamId)) {
            return false;
        }
        return overNumber == pattern.size();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/rules/Control.java -->
### `app/src/main/java/com/bolibazz/scoring/rules/Control.java`
```java
package com.bolibazz.scoring.rules;

/** The scorer's delivery controls (BR-SCO-01). There's no 6 button (AC-SCO-01). */
public enum Control {
    ONE,
    TWO,
    DOT,
    BOX_OUT,
    NO_BALL,
    WIDE,
    WICKET,
    /** Completed running runs on a legal ball that doesn't reach a 1D/2D zone (BR-SCO-02a). */
    RUNS
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/rules/CorrectionImpact.java -->
### `app/src/main/java/com/bolibazz/scoring/rules/CorrectionImpact.java`
```java
package com.bolibazz.scoring.rules;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Correction impact classification and recalculation (BR-COR-03/03a, C-70, C-71, LLD v0.2 §B.4). Both methods
 * fold over deliveries in sequence order (the real ordering, including illegal balls) - the same fold the live
 * screen's preview and the correction's save path both call (AGENTS rule 4).
 */
public final class CorrectionImpact {

    private CorrectionImpact() {
    }

    /**
     * NO_DOWNSTREAM_EFFECT: only this ball's own figures changed. INNINGS_RESTORED: the innings wasn't really
     * over yet (C-71) - the organizer must also decide the separate void-approval prompt (C-70) before later
     * balls of a second innings already in progress resume. LATER_BALLS_NOW_INVALID: the innings now ends
     * earlier, so later recorded balls fall outside it. BOWLER_NOW_ILLEGAL: a later over's bowler now breaks
     * the no-consecutive-overs rule.
     */
    public enum Classification {
        NO_DOWNSTREAM_EFFECT,
        INNINGS_RESTORED,
        LATER_BALLS_NOW_INVALID,
        BOWLER_NOW_ILLEGAL
    }

    public static Classification classify(
            List<Ball> original, Ball corrected, int oversLimit, Integer target, int lineupSize,
            boolean lastBatterPlaysAlone) {
        List<Ball> originalSorted = sortedBySequence(original);
        List<Ball> correctedList = replace(originalSorted, corrected);

        int originalEndIdx = firstInningsOverIndex(originalSorted, oversLimit, target, lineupSize, lastBatterPlaysAlone);
        int correctedEndIdx = firstInningsOverIndex(correctedList, oversLimit, target, lineupSize, lastBatterPlaysAlone);

        if (originalEndIdx != -1 && (correctedEndIdx == -1 || correctedEndIdx > originalEndIdx)) {
            return Classification.INNINGS_RESTORED;
        }

        // Any over boundary at or after the corrected ball's over that now repeats the previous over's bowler
        // is illegal (BR-MAT-04). Boundaries entirely before the correction were already valid and untouched.
        UUID prevOverBowler = null;
        int prevOver = -1;
        for (Ball b : correctedList) {
            if (b.voided()) {
                continue;
            }
            if (b.overNumber() != prevOver) {
                if (prevOverBowler != null && prevOverBowler.equals(b.bowlerId()) && b.overNumber() >= corrected.overNumber()) {
                    return Classification.BOWLER_NOW_ILLEGAL;
                }
                prevOver = b.overNumber();
                prevOverBowler = b.bowlerId();
            }
        }

        if (correctedEndIdx != -1 && correctedEndIdx < correctedList.size() - 1
                && (originalEndIdx == -1 || correctedEndIdx < originalEndIdx)) {
            return Classification.LATER_BALLS_NOW_INVALID;
        }

        return Classification.NO_DOWNSTREAM_EFFECT;
    }

    public static MatchFigures recalculate(List<Ball> deliveries) {
        List<Ball> sorted = sortedBySequence(deliveries);
        int runs = 0;
        int wickets = 0;
        int legalBalls = 0;
        boolean freeHitPending = false;
        Map<UUID, MatchFigures.BatterFigures> batters = new HashMap<>();
        Map<UUID, MatchFigures.BowlerFigures> bowlers = new HashMap<>();

        for (Ball b : sorted) {
            if (b.voided()) {
                continue;
            }
            runs += b.totalRuns();
            if (b.legal()) {
                legalBalls++;
            }
            boolean wicket = b.isWicket();
            if (wicket) {
                wickets++;
            }
            boolean ballFaced = b.control() != Control.WIDE;
            MatchFigures.BatterFigures bf = batters.getOrDefault(b.strikerId(), new MatchFigures.BatterFigures(0, 0));
            batters.put(b.strikerId(), new MatchFigures.BatterFigures(
                    bf.runs() + b.runsBatter(), bf.ballsFaced() + (ballFaced ? 1 : 0)));

            boolean wicketToBowler = wicket && !"RUN_OUT".equals(b.dismissalType());
            MatchFigures.BowlerFigures bowf = bowlers.getOrDefault(
                    b.bowlerId(), new MatchFigures.BowlerFigures(0, 0, 0, 0));
            bowlers.put(b.bowlerId(), new MatchFigures.BowlerFigures(
                    bowf.legalBalls() + (b.legal() ? 1 : 0),
                    bowf.runsConceded() + b.totalRuns(),
                    bowf.wickets() + (wicketToBowler ? 1 : 0),
                    bowf.dots() + (b.control() == Control.DOT ? 1 : 0)));

            freeHitPending = switch (b.control()) {
                case NO_BALL -> true;
                case WIDE -> freeHitPending;
                default -> false;
            };
        }
        return new MatchFigures(runs, wickets, legalBalls, batters, bowlers, freeHitPending);
    }

    private static List<Ball> sortedBySequence(List<Ball> balls) {
        List<Ball> copy = new ArrayList<>(balls);
        copy.sort(Comparator.comparingInt(Ball::sequence));
        return copy;
    }

    private static List<Ball> replace(List<Ball> balls, Ball replacement) {
        List<Ball> copy = new ArrayList<>(balls.size());
        for (Ball b : balls) {
            copy.add(b.id().equals(replacement.id()) ? replacement : b);
        }
        return copy;
    }

    private static int firstInningsOverIndex(
            List<Ball> sorted, int oversLimit, Integer target, int lineupSize, boolean lastBatterPlaysAlone) {
        for (int i = 0; i < sorted.size(); i++) {
            List<Ball> prefix = sorted.subList(0, i + 1);
            if (InningsCompletion.isInningsOver(prefix, oversLimit, target, lineupSize, lastBatterPlaysAlone)) {
                return i;
            }
        }
        return -1;
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/rules/DeliveryOutcome.java -->
### `app/src/main/java/com/bolibazz/scoring/rules/DeliveryOutcome.java`
```java
package com.bolibazz.scoring.rules;

/**
 * Pure per-delivery outcome computation (BR-SCO-01 to 17, LLD v0.2 §B.2). {@code runs} means different things
 * per control: the fixed award for ONE/TWO, or physically completed running runs (already passed through
 * {@link RunCounting#scoredRuns} by the caller when pairs-only applies) for DOT/NO_BALL/WIDE/WICKET.
 * {@code dismissalType} is null unless this ball produced a wicket (e.g. "RUN_OUT", "STUMPED", "BOWLED").
 * Preview and save call this same method (AGENTS rule 4).
 */
public final class DeliveryOutcome {

    private DeliveryOutcome() {
    }

    public record Derived(
            boolean legalBall,
            int teamRuns,
            int batterRuns,
            int extraRuns,
            boolean strikeChanges,
            boolean wicketFalls,
            boolean wicketToBowler,
            boolean freeHitNext
    ) {
    }

    public static Derived derive(Control control, Integer runs, String dismissalType, boolean freeHitActive) {
        int r = runs == null ? 0 : runs;
        return switch (control) {
            case ONE -> new Derived(true, 1, 1, 0, false, false, false, false);
            case TWO -> new Derived(true, 2, 2, 0, false, false, false, false);
            case DOT -> new Derived(true, 0, 0, 0, false, false, false, false);
            case BOX_OUT -> freeHitActive
                    // BR-SCO-07: direct hit out of the box on a free hit - not out, free hit used up.
                    ? new Derived(true, 0, 0, 0, false, false, false, false)
                    // BR-SCO-03: ordinary legal ball, wicket credited to the bowler.
                    : new Derived(true, 0, 0, 0, false, true, true, false);
            case NO_BALL -> {
                // BR-SCO-04/05: 1 penalty run always, 0 legal balls, only a run-out can dismiss.
                // BR-SCO-02a: completed runs go to the batter in addition to the penalty.
                boolean wicket = dismissalType != null;
                if (wicket && !"RUN_OUT".equals(dismissalType)) {
                    throw new IllegalArgumentException("A no-ball can only be dismissed by a run-out.");
                }
                yield new Derived(false, 1 + r, r, 1, r % 2 == 1, wicket, false, true);
            }
            case WIDE -> {
                // BR-SCO-08: 1 penalty run, 0 legal balls, completed runs added as wide extras.
                if (freeHitActive && dismissalType != null && !"RUN_OUT".equals(dismissalType)) {
                    throw new IllegalArgumentException("A wide on a free hit can only be dismissed by a run-out.");
                }
                boolean wicket = dismissalType != null;
                boolean wicketToBowler = wicket && "STUMPED".equals(dismissalType);
                // BR-SCO-06: a wide carries a pending free hit forward; it doesn't create a new one.
                yield new Derived(false, 1 + r, 0, 1 + r, r % 2 == 1, wicket, wicketToBowler, freeHitActive);
            }
            // BR-SCO-02a: legal ball, striker gets the completed runs, odd runs change ends.
            case RUNS -> new Derived(true, r, r, 0, r % 2 == 1, false, false, false);
            case WICKET -> {
                boolean wicketToBowler = !"RUN_OUT".equals(dismissalType);
                yield new Derived(true, r, r, 0, false, true, wicketToBowler, false);
            }
        };
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/rules/InningsCompletion.java -->
### `app/src/main/java/com/bolibazz/scoring/rules/InningsCompletion.java`
```java
package com.bolibazz.scoring.rules;

import java.util.List;
import java.util.UUID;

/** Innings-completion and solo-last-batter rules (BR-MAT-08/09, BR-WDR-06). */
public final class InningsCompletion {

    private InningsCompletion() {
    }

    /**
     * True when the overs are complete, the target is reached, or enough batters are out (BR-MAT-08).
     * With the default last-batter rule the innings ends with one batter left (lineupSize - 1 wickets); with
     * "last batter plays alone" it ends only when every batter is out (lineupSize wickets).
     */
    public static boolean isInningsOver(
            List<Ball> deliveries, int oversLimit, Integer target, int lineupSize, boolean lastBatterPlaysAlone) {
        int legalBalls = 0;
        int wickets = 0;
        int runs = 0;
        for (Ball ball : deliveries) {
            if (ball.voided()) {
                continue;
            }
            if (ball.legal()) {
                legalBalls++;
            }
            if (ball.isWicket()) {
                wickets++;
            }
            runs += ball.totalRuns();
        }
        if (legalBalls >= oversLimit * 6) {
            return true;
        }
        if (target != null && runs >= target) {
            return true;
        }
        int wicketsToEnd = lastBatterPlaysAlone ? lineupSize : lineupSize - 1;
        return wickets >= wicketsToEnd;
    }

    /**
     * The batter who must be on strike for the next ball when a dismissal leaves only one batter available to
     * continue (BR-MAT-09): that sole survivor, regardless of who was on strike or how many runs were just
     * completed. Returns {@code null} when a new batter is still coming in (not a solo-last-batter situation).
     */
    public static UUID nextBatterOnStrike(
            UUID strikerId, UUID nonStrikerId, UUID dismissedBatterId, boolean soloBatterRemaining) {
        if (!soloBatterRemaining) {
            return null;
        }
        return dismissedBatterId.equals(strikerId) ? nonStrikerId : strikerId;
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/rules/MatchFigures.java -->
### `app/src/main/java/com/bolibazz/scoring/rules/MatchFigures.java`
```java
package com.bolibazz.scoring.rules;

import java.util.Map;
import java.util.UUID;

/** Recalculated per-innings figures (BR-SCO-17, C-14). Output of {@link CorrectionImpact#recalculate}. */
public record MatchFigures(
        int runs,
        int wickets,
        int legalBalls,
        Map<UUID, BatterFigures> batterFigures,
        Map<UUID, BowlerFigures> bowlerFigures,
        boolean freeHitPending
) {
    /** A wide isn't a ball faced; a no-ball is (BR-SCO-17). */
    public record BatterFigures(int runs, int ballsFaced) {
    }

    /** Wide/no-ball penalties and runs are charged to the bowler; run-outs aren't credited to the bowler. */
    public record BowlerFigures(int legalBalls, int runsConceded, int wickets, int dots) {
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/rules/MatchResultCalculator.java -->
### `app/src/main/java/com/bolibazz/scoring/rules/MatchResultCalculator.java`
```java
package com.bolibazz.scoring.rules;

import com.bolibazz.standings.rules.TieResolution;
import com.bolibazz.standings.rules.TieResolver;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.tournament.rules.Rules.BowlingPatternType;
import com.bolibazz.tournament.rules.Rules.TiePolicy;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Pure-Java normal-match result and tie-policy resolution once innings 2 finishes (BR-MAT-10, BR-SO-04/05).
 * No Spring or SQL.
 */
public final class MatchResultCalculator {

    private MatchResultCalculator() {
    }

    public record Outcome(String resultType, String tieResolution, UUID winnerTeamId, boolean needsSuperOver) {
    }

    /**
     * Resolves a completed two-innings match into a winner or tie outcome.
     * For a tie, delegates to {@link TieResolver} using the tournament's {@link TiePolicy} and match stage.
     */
    public static Outcome resolve(
            int innings1Runs, int innings2Runs, UUID firstBattingTeamId, UUID secondBattingTeamId,
            TiePolicy tiePolicy, String stage, boolean canPlayFurther) {
        if (innings2Runs > innings1Runs) {
            return new Outcome("NORMAL", null, secondBattingTeamId, false);
        }
        if (innings1Runs > innings2Runs) {
            return new Outcome("NORMAL", null, firstBattingTeamId, false);
        }
        String policy = tiePolicy == TiePolicy.SUPER_OVER_ALWAYS ? "SUPER_OVER_FOR_EVERY_TIE" : "DEFAULT";
        TieResolution resolution = TieResolver.resolve(policy, stage, canPlayFurther);
        return switch (resolution) {
            case SUPER_OVER -> new Outcome("SUPER_OVER", "SUPER_OVER", null, true);
            case SHARED_POINT -> new Outcome("SHARED_POINT", "SHARED_POINT", null, false);
            case HIGHER_SEED -> new Outcome("NORMAL", "HIGHER_SEED", null, false);
            case RANDOM_DRAW -> new Outcome("NORMAL", "RANDOM_DRAW", null, false);
        };
    }

    /** Effective per-over bowling pattern list for {@link BowlerEligibility#repeatBowlerOverNeedsConfirmation}. */
    public static List<Integer> bowlingPattern(Rules rules) {
        if (rules.bowlingPatternType() == BowlingPatternType.CUSTOM && rules.bowlingPattern() != null) {
            return rules.bowlingPattern();
        }
        int overs = rules.oversPerSide() == null ? 0 : rules.oversPerSide();
        return overs <= 0 ? List.of() : Collections.nCopies(overs, 1);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/rules/OfficialMatchResult.java -->
### `app/src/main/java/com/bolibazz/scoring/rules/OfficialMatchResult.java`
```java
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
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/rules/OverHistory.java -->
### `app/src/main/java/com/bolibazz/scoring/rules/OverHistory.java`
```java
package com.bolibazz.scoring.rules;

import java.util.List;
import java.util.UUID;

/** Finds the most recent completed over's bowler, for the no-consecutive-overs check (BR-MAT-04). */
public final class OverHistory {

    private OverHistory() {
    }

    public static UUID lastOverBowler(List<Ball> deliveries) {
        int lastOver = -1;
        UUID bowler = null;
        for (Ball ball : deliveries) {
            if (ball.voided()) {
                continue;
            }
            if (ball.overNumber() > lastOver) {
                lastOver = ball.overNumber();
                bowler = ball.bowlerId();
            }
        }
        return bowler;
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/rules/RunCounting.java -->
### `app/src/main/java/com/bolibazz/scoring/rules/RunCounting.java`
```java
package com.bolibazz.scoring.rules;

/**
 * Pairs-only run counting (BR-MAT-09, C-25). Applies only to physically completed running runs (including on
 * wides and no-balls); the caller never applies this to 1D/2D awards or penalty runs, which always count in
 * full - this method just rounds a completed-run count down to the nearest even number when pairs-only is on.
 */
public final class RunCounting {

    private RunCounting() {
    }

    public static int scoredRuns(int completedRuns, boolean pairsOnly) {
        return pairsOnly ? completedRuns - (completedRuns % 2) : completedRuns;
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/scoring/rules/SuperOverEligibility.java -->
### `app/src/main/java/com/bolibazz/scoring/rules/SuperOverEligibility.java`
```java
package com.bolibazz.scoring.rules;

import java.util.List;
import java.util.UUID;

/** Super Over nomination rules across repeated tied Super Overs (BR-SO-01/02/03). */
public final class SuperOverEligibility {

    private SuperOverEligibility() {
    }

    /** One completed round: one team's single over, bowled by {@code bowlerId}, in Super Over {@code roundNumber}. */
    public record SuperOverRound(int roundNumber, UUID teamId, UUID bowlerId, List<UUID> dismissedBatterIds) {
    }

    /** False once {@code bowlerId} has bowled in any earlier Super Over (BR-SO-03). */
    public static boolean canBowl(UUID bowlerId, List<SuperOverRound> rounds) {
        return rounds.stream().noneMatch(round -> round.bowlerId().equals(bowlerId));
    }

    /** False once {@code batterId} has been dismissed in any earlier Super Over (BR-SO-03). */
    public static boolean canBat(UUID batterId, List<SuperOverRound> rounds) {
        return rounds.stream().noneMatch(round -> round.dismissedBatterIds().contains(batterId));
    }
}
```
