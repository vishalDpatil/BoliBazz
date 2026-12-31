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

    /** C-79: sets or clears (null squadMemberId) an organizer Man of the Match override. */
    @PutMapping("/matches/{matchId}/scoring/man-of-the-match")
    public MatchScoringView manOfTheMatch(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                          @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch,
                                          @RequestBody(required = false) ManOfTheMatchRequest body) {
        tournaments.owned(user, tid);
        scoring.setManOfTheMatch(tid, matchId, RequestHeaders.parseVersion(ifMatch),
                body == null ? null : body.squadMemberId(), Audit.Actor.ORGANIZER, user.id());
        return views.view(tid, matchId);
    }
}
