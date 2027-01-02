package com.bolibazz.auction;

import com.bolibazz.auction.SquadDtos.*;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.RequestHeaders;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Organizer API for squads and post-auction withdrawal/replacement (LLD §B.5). */
@RestController
@RequestMapping("/api/v1/tournaments/{tid}/squads")
public class SquadController {

    private final SquadService service;

    public SquadController(SquadService service) {
        this.service = service;
    }

    @GetMapping
    public List<SquadView> squads(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.squads(user, tid);
    }

    @PostMapping("/assign-captain")
    public SquadView assignCaptain(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                   @RequestHeader("Idempotency-Key") String key,
                                   @RequestBody AssignCaptainRequest body) {
        if (body == null || body.teamId() == null || body.applicantId() == null) {
            throw ApiException.unprocessable("CAPTAIN_INVALID", "Choose both a team and a player.");
        }
        return service.assignCaptain(user, tid, body.teamId(), body.applicantId(), RequestHeaders.parseIdempotencyKey(key));
    }

    @GetMapping("/teams/{teamId}/purse-history")
    public List<SquadPurseEntryView> purseHistory(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                                  @PathVariable UUID teamId) {
        return service.purseHistory(user, tid, teamId);
    }

    @PostMapping("/members/{memberId}/withdraw")
    public SquadAlreadyRecorded withdraw(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                         @PathVariable UUID memberId, @RequestBody(required = false) SquadWithdrawRequest body) {
        return service.withdrawSold(user, tid, memberId, body == null ? null : body.reason(),
                body == null ? null : body.refundAmount());
    }

    @GetMapping("/members/{memberId}/replacement-candidates")
    public List<SquadReplacementCandidate> replacementCandidates(@AuthenticationPrincipal SessionUser user,
                                                                 @PathVariable UUID tid, @PathVariable UUID memberId) {
        return service.replacementCandidates(user, tid, memberId);
    }

    @PostMapping("/members/{memberId}/replace")
    public SquadReplaceResult replace(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                      @PathVariable UUID memberId, @RequestHeader("Idempotency-Key") String idempotencyKey,
                                      @RequestBody SquadReplaceRequest body) {
        if (body == null || body.applicantId() == null || body.role() == null) {
            throw ApiException.unprocessable("REPLACEMENT_INVALID", "An applicant and a role are required.");
        }
        return service.replace(user, tid, memberId, body.applicantId(), body.role(), RequestHeaders.parseIdempotencyKey(idempotencyKey));
    }
}
