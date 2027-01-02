package com.bolibazz.tournament;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ImageResponses;
import com.bolibazz.shared.RequestHeaders;
import com.bolibazz.tournament.TournamentDtos.*;
import com.bolibazz.tournament.rules.Rules;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Organizer API for module 1 (LLD §4.3 to §4.6). Ownership is checked in the service on every call. */
@RestController
@RequestMapping("/api/v1/tournaments")
public class TournamentController {

    private final TournamentService service;
    private final SetupExtrasService extras;
    private final ScorerService scorers;
    private final TemplateService templates;
    private final LifecycleService lifecycle;

    public TournamentController(TournamentService service, SetupExtrasService extras, ScorerService scorers,
                                TemplateService templates, LifecycleService lifecycle) {
        this.service = service;
        this.extras = extras;
        this.scorers = scorers;
        this.templates = templates;
        this.lifecycle = lifecycle;
    }

    @GetMapping
    public List<TournamentSummary> list(@AuthenticationPrincipal SessionUser user,
                                        @RequestParam(required = false) String status) {
        return service.list(user, status);
    }

    @PostMapping
    public ResponseEntity<TournamentDetail> create(@AuthenticationPrincipal SessionUser user,
                                                   @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                   @RequestBody CreateTournamentRequest body) {
        TournamentDetail created = service.create(user, body, RequestHeaders.parseIdempotencyKey(idempotencyKey));
        return ResponseEntity.created(URI.create("/api/v1/tournaments/" + created.id())).body(created);
    }

    @GetMapping("/{tid}")
    public TournamentDetail get(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.get(user, tid);
    }

    @PatchMapping("/{tid}")
    public TournamentDetail rename(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                   @RequestBody RenameRequest body) {
        return service.rename(user, tid, body == null ? null : body.name());
    }

    @GetMapping("/{tid}/progress")
    public Progress progress(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.progress(user, tid);
    }

    @GetMapping("/{tid}/rules")
    public ResponseEntity<RulesView> rules(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        RulesView view = service.getRules(user, tid);
        return ResponseEntity.ok().eTag(String.valueOf(view.version())).body(view);
    }

    @PostMapping("/{tid}/rules/preview")
    public Preview preview(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @RequestBody Rules draft) {
        return service.preview(user, tid, draft);
    }

    @PutMapping("/{tid}/rules")
    public ResponseEntity<RulesView> saveRules(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                               @RequestHeader("If-Match") String ifMatch,
                                               @RequestParam(defaultValue = "false") boolean confirmTeamRemoval,
                                               @RequestBody Rules draft) {
        RulesView view = service.saveRules(user, tid, draft, RequestHeaders.parseVersion(ifMatch), confirmTeamRemoval);
        return ResponseEntity.ok().eTag(String.valueOf(view.version())).body(view);
    }

    @GetMapping("/{tid}/teams")
    public List<TeamView> teams(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.teams(user, tid);
    }

    @PatchMapping("/{tid}/teams/{teamId}")
    public TeamView updateTeam(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                               @PathVariable UUID teamId, @RequestHeader("If-Match") String ifMatch,
                               @RequestBody TeamUpdateRequest body) {
        return service.updateTeam(user, tid, teamId, body, RequestHeaders.parseVersion(ifMatch));
    }

    @GetMapping("/{tid}/access")
    public AccessView access(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.access(user, tid);
    }

    @PostMapping("/{tid}/access/viewer-code/regenerate")
    public AccessView regenerate(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.regenerateViewerCode(user, tid);
    }

    @PostMapping("/{tid}/archive")
    public TournamentDetail archive(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return lifecycle.setArchived(user, tid, true);
    }

    @PostMapping("/{tid}/unarchive")
    public TournamentDetail unarchive(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return lifecycle.setArchived(user, tid, false);
    }

    @DeleteMapping("/{tid}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        lifecycle.deleteByOrganizer(user, tid);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{tid}/save-as-template")
    @ResponseStatus(HttpStatus.CREATED)
    public TemplateService.TemplateSummary saveAsTemplate(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                                          @RequestBody TemplateService.SaveRequest body) {
        return templates.saveFromTournament(user, tid, body);
    }

    // ---- price groups (BR-SET-04)

    @GetMapping("/{tid}/price-groups")
    public List<PriceGroupRepository.PriceGroup> priceGroups(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return extras.listGroups(user, tid);
    }

    @PostMapping("/{tid}/price-groups")
    @ResponseStatus(HttpStatus.CREATED)
    public PriceGroupRepository.PriceGroup addPriceGroup(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                                         @RequestBody SetupExtrasService.PriceGroupRequest body) {
        return extras.addGroup(user, tid, body);
    }

    @PatchMapping("/{tid}/price-groups/{groupId}")
    public PriceGroupRepository.PriceGroup updatePriceGroup(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                                            @PathVariable UUID groupId, @RequestHeader("If-Match") String ifMatch,
                                                            @RequestBody SetupExtrasService.PriceGroupRequest body) {
        return extras.updateGroup(user, tid, groupId, body, RequestHeaders.parseVersion(ifMatch));
    }

    @DeleteMapping("/{tid}/price-groups/{groupId}")
    public ResponseEntity<Void> deletePriceGroup(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                                 @PathVariable UUID groupId) {
        extras.deleteGroup(user, tid, groupId);
        return ResponseEntity.noContent().build();
    }

    // ---- logos

    @PutMapping(value = "/{tid}/teams/{teamId}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public TeamView setLogo(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID teamId,
                            @RequestParam("file") MultipartFile file) throws IOException {
        return extras.setLogo(user, tid, teamId, file.getBytes());
    }

    @DeleteMapping("/{tid}/teams/{teamId}/logo")
    public TeamView removeLogo(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID teamId) {
        return extras.removeLogo(user, tid, teamId);
    }

    @GetMapping("/{tid}/teams/{teamId}/logo")
    public ResponseEntity<byte[]> logo(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID teamId) {
        return ImageResponses.privateCached(extras.logo(user, tid, teamId));
    }

    // ---- owner photos

    @PutMapping(value = "/{tid}/teams/{teamId}/owner-photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public TeamView setOwnerPhoto(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID teamId,
                                  @RequestParam("file") MultipartFile file) throws IOException {
        return extras.setOwnerPhoto(user, tid, teamId, file.getBytes());
    }

    @DeleteMapping("/{tid}/teams/{teamId}/owner-photo")
    public TeamView removeOwnerPhoto(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID teamId) {
        return extras.removeOwnerPhoto(user, tid, teamId);
    }

    @GetMapping("/{tid}/teams/{teamId}/owner-photo")
    public ResponseEntity<byte[]> ownerPhoto(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID teamId) {
        return ImageResponses.privateCached(extras.ownerPhoto(user, tid, teamId));
    }

    // ---- scorer login (BR-ACC-03, C-39)

    public record ScorerCreateRequest(String username) {
    }

    @PostMapping("/{tid}/access/scorer")
    @ResponseStatus(HttpStatus.CREATED)
    public ScorerService.Credentials createScorer(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                                  @RequestBody(required = false) ScorerCreateRequest body) {
        return scorers.create(user, tid, body == null ? null : body.username());
    }

    @PostMapping("/{tid}/access/scorer/reset-password")
    public ScorerService.Credentials resetScorer(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return scorers.resetPassword(user, tid);
    }

    @PostMapping("/{tid}/access/scorer/disable")
    public AccessView disableScorer(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        scorers.setActive(user, tid, false);
        return service.access(user, tid);
    }

    @PostMapping("/{tid}/access/scorer/enable")
    public AccessView enableScorer(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        scorers.setActive(user, tid, true);
        return service.access(user, tid);
    }

}
