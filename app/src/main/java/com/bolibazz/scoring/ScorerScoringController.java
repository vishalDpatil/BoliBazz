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

    @PostMapping("/takeover")
    public MatchScoringView takeover(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId,
                                     @RequestHeader(value = "If-Match", required = false) String ifMatch,
                                     HttpSession session) {
        Integer expectedVersion = ifMatch == null || ifMatch.isBlank() ? null : RequestHeaders.parseVersion(ifMatch);
        scoring.takeoverScoring(scorer.tournamentId(), matchId, expectedVersion,
                Audit.Actor.SCORER, scorer.id(), device(scorer, session));
        return views.view(scorer.tournamentId(), matchId);
    }

    @PostMapping("/toss")
    public MatchScoringView toss(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId,
                                 @RequestHeader("If-Match") String ifMatch, @RequestBody TossRequest body,
                                 HttpSession session) {
        scoring.startMatch(scorer.tournamentId(), matchId, RequestHeaders.parseVersion(ifMatch), body,
                Audit.Actor.SCORER, scorer.id(), device(scorer, session));
        return views.view(scorer.tournamentId(), matchId);
    }

    @PostMapping("/overs")
    public MatchScoringView overs(@AuthenticationPrincipal ScorerUser scorer, @PathVariable UUID matchId,
                                  @RequestHeader("If-Match") String ifMatch, @RequestBody OversRequest body) {
        scoring.setOvers(scorer.tournamentId(), matchId, RequestHeaders.parseVersion(ifMatch), body.overs(),
                Audit.Actor.SCORER, scorer.id());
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
