# Backend source: package com.bolibazz.fixtures

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/main/java/com/bolibazz/fixtures/FixtureController.java` | 65 |
| `app/src/main/java/com/bolibazz/fixtures/FixtureDtos.java` | 40 |
| `app/src/main/java/com/bolibazz/fixtures/FixtureService.java` | 322 |
| `app/src/main/java/com/bolibazz/fixtures/FixtureViewService.java` | 47 |
| `app/src/main/java/com/bolibazz/fixtures/FixtureViewerController.java` | 31 |
| `app/src/main/java/com/bolibazz/fixtures/LineupService.java` | 150 |
| `app/src/main/java/com/bolibazz/fixtures/MatchLineupRepository.java` | 59 |
| `app/src/main/java/com/bolibazz/fixtures/MatchRepository.java` | 146 |
| `app/src/main/java/com/bolibazz/fixtures/PublicFixtureDtos.java` | 28 |
| `app/src/main/java/com/bolibazz/fixtures/rules/BowlingPatternChecker.java` | 39 |
| `app/src/main/java/com/bolibazz/fixtures/rules/KnockoutBracketGenerator.java` | 99 |
| `app/src/main/java/com/bolibazz/fixtures/rules/LineupHeadcountChecker.java` | 31 |
| `app/src/main/java/com/bolibazz/fixtures/rules/PlayoffShapeGenerator.java` | 57 |
| `app/src/main/java/com/bolibazz/fixtures/rules/RoundRobinGenerator.java` | 57 |

<!-- FILE: app/src/main/java/com/bolibazz/fixtures/FixtureController.java -->
### `app/src/main/java/com/bolibazz/fixtures/FixtureController.java`
```java
package com.bolibazz.fixtures;

import com.bolibazz.fixtures.FixtureDtos.*;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.RequestHeaders;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Organizer API for fixtures and lineups (LLD §B.5). Ownership is checked in the service on every call. */
@RestController
@RequestMapping("/api/v1/tournaments/{tid}/fixtures")
public class FixtureController {

    private final FixtureService fixtures;
    private final LineupService lineups;

    public FixtureController(FixtureService fixtures, LineupService lineups) {
        this.fixtures = fixtures;
        this.lineups = lineups;
    }

    @GetMapping
    public List<MatchView> list(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return fixtures.list(user, tid);
    }

    @PostMapping("/regenerate")
    public RegenerateResult regenerate(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return fixtures.regenerate(user, tid);
    }

    @PatchMapping("/{matchId}")
    public MatchView updateSchedule(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                    @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch,
                                    @RequestBody(required = false) MatchScheduleRequest body) {
        return fixtures.updateSchedule(user, tid, matchId, body, RequestHeaders.parseVersion(ifMatch));
    }

    @PostMapping("/{matchId}/walkover")
    public MatchView walkover(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                              @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch,
                              @RequestBody(required = false) WalkoverRequest body) {
        return fixtures.recordWalkover(user, tid, matchId, body, RequestHeaders.parseVersion(ifMatch));
    }

    @GetMapping("/{matchId}/lineups/{teamId}/eligible-players")
    public List<EligiblePlayerView> eligiblePlayers(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                                    @PathVariable UUID matchId, @PathVariable UUID teamId) {
        return lineups.eligiblePlayers(user, tid, matchId, teamId);
    }

    @PostMapping("/{matchId}/lineups/{teamId}")
    public LineupSubmitResult submitLineup(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                           @PathVariable UUID matchId, @PathVariable UUID teamId,
                                           @RequestHeader("If-Match") String ifMatch,
                                           @RequestBody(required = false) LineupSubmitRequest body) {
        if (body == null || body.squadMemberIds() == null) {
            throw ApiException.unprocessable("LINEUP_INVALID", "A list of players is required.");
        }
        return lineups.submit(user, tid, matchId, teamId, body.squadMemberIds(), RequestHeaders.parseVersion(ifMatch));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/fixtures/FixtureDtos.java -->
### `app/src/main/java/com/bolibazz/fixtures/FixtureDtos.java`
```java
package com.bolibazz.fixtures;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/** Organizer-facing API records for module 4 (LLD §B.5). Entities never leave the service layer. */
public final class FixtureDtos {

    private FixtureDtos() {
    }

    public record MatchTeamRef(UUID teamId, String name) {
    }

    public record MatchView(UUID id, String stage, Integer round, String slotLabel, MatchTeamRef homeTeam,
                            String homePlaceholder, MatchTeamRef awayTeam, String awayPlaceholder, boolean bye,
                            LocalDate date, LocalTime time, String court, String status, MatchTeamRef winnerTeam,
                            String walkoverReason, MatchTeamRef repeatBowlerTeam, int version) {
    }

    public record RegenerateResult(List<MatchView> matches, int added, int removed) {
    }

    public record MatchScheduleRequest(LocalDate date, LocalTime time, String court) {
    }

    public record WalkoverRequest(UUID presentTeamId, String reason) {
    }

    public record EligiblePlayerView(UUID squadMemberId, String name, String role, String photoUrl) {
    }

    public record LineupSubmitRequest(List<UUID> squadMemberIds) {
    }

    public record LineupSubmitResult(MatchView match, int accepted, int requiredSize, boolean repeatBowlerNeeded) {
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/fixtures/FixtureService.java -->
### `app/src/main/java/com/bolibazz/fixtures/FixtureService.java`
```java
package com.bolibazz.fixtures;

import com.bolibazz.fixtures.FixtureDtos.MatchScheduleRequest;
import com.bolibazz.fixtures.FixtureDtos.MatchTeamRef;
import com.bolibazz.fixtures.FixtureDtos.MatchView;
import com.bolibazz.fixtures.FixtureDtos.RegenerateResult;
import com.bolibazz.fixtures.FixtureDtos.WalkoverRequest;
import com.bolibazz.fixtures.MatchRepository.MatchRow;
import com.bolibazz.fixtures.rules.KnockoutBracketGenerator;
import com.bolibazz.fixtures.rules.KnockoutBracketGenerator.Slot;
import com.bolibazz.fixtures.rules.PlayoffShapeGenerator;
import com.bolibazz.fixtures.rules.PlayoffShapeGenerator.PlaceholderSlot;
import com.bolibazz.fixtures.rules.RoundRobinGenerator;
import com.bolibazz.fixtures.rules.RoundRobinGenerator.Pairing;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.random.RandomGenerator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Fixture generation, editing and walkover (LLD §B.4). */
@Service
public class FixtureService {

    private final TournamentService tournamentService;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final MatchRepository matches;
    private final MatchLineupRepository lineups;
    private final Audit audit;
    private final RandomGenerator rng = new Random();

    public FixtureService(TournamentService tournamentService, RulesRepository rulesRepo, TeamRepository teams,
                          MatchRepository matches, MatchLineupRepository lineups, Audit audit) {
        this.tournamentService = tournamentService;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.matches = matches;
        this.lineups = lineups;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<MatchView> list(SessionUser user, UUID tid) {
        tournamentService.owned(user, tid);
        return views(tid, matches.list(tid));
    }

    /** Read-only fixture list for a tournament already authorized by the caller (e.g. a scorer session). */
    @Transactional(readOnly = true)
    public List<MatchView> listForTournament(UUID tid) {
        return views(tid, matches.list(tid));
    }

    @Transactional
    public RegenerateResult regenerate(SessionUser user, UUID tid) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        if (matches.anyNonScheduled(tid) || lineups.existsForTournament(tid)) {
            throw new ApiException(HttpStatus.CONFLICT, "FIXTURES_IN_PROGRESS",
                    "Fixtures can't be regenerated once a match has moved past the schedule, has a walkover, or a lineup is set.");
        }
        int removed = matches.list(tid).size();
        matches.deleteScheduled(tid);

        Rules rules = currentRules(tid);
        List<TeamRow> teamRows = teams.list(tid);
        List<UUID> teamIds = teamRows.stream().map(TeamRow::id).toList();

        List<MatchRow> created = new ArrayList<>();
        if (rules.format() == Rules.Format.KNOCKOUT) {
            created.addAll(insertKnockout(tid, teamIds));
        } else {
            created.addAll(insertLeague(tid, teamIds, rules));
            if (rules.format() == Rules.Format.LEAGUE_PLAYOFFS) {
                created.addAll(insertPlayoffShape(tid, rules, teamRows.size()));
            }
        }
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "FIXTURES_REGENERATED", "match", tid,
                Map.of("removed", removed), Map.of("added", created.size()));
        return new RegenerateResult(views(tid, matches.list(tid)), created.size(), removed);
    }

    private List<MatchRow> insertLeague(UUID tid, List<UUID> teamIds, Rules rules) {
        List<Pairing> pairings = rules.roundRobin() == Rules.RoundRobin.DOUBLE
                ? RoundRobinGenerator.doubleRoundRobin(teamIds) : RoundRobinGenerator.singleRoundRobin(teamIds);
        List<MatchRow> created = new ArrayList<>();
        for (Pairing p : pairings) {
            UUID id = Ids.newId();
            matches.insert(id, tid, "LEAGUE", p.round(), null, null, p.homeTeamId(), p.awayTeamId(), null, null, false);
            created.add(matches.find(tid, id).orElseThrow());
        }
        return created;
    }

    private List<MatchRow> insertKnockout(UUID tid, List<UUID> teamIds) {
        KnockoutBracketGenerator.Bracket bracket = KnockoutBracketGenerator.draw(teamIds, rng);
        List<MatchRow> created = new ArrayList<>();
        for (Slot s : bracket.slots()) {
            UUID id = Ids.newId();
            matches.insert(id, tid, "KNOCKOUT", null, s.round(), s.slotLabel(), s.homeTeamId(), s.awayTeamId(),
                    s.homePlaceholder(), s.awayPlaceholder(), s.bye());
            created.add(matches.find(tid, id).orElseThrow());
        }
        return created;
    }

    private List<MatchRow> insertPlayoffShape(UUID tid, Rules rules, int teamCount) {
        PlayoffShapeGenerator.Result result = PlayoffShapeGenerator.shape(rules.playoffFormat(), teamCount);
        if (!result.valid()) {
            throw ApiException.unprocessable(result.violation().code(), result.violation().message());
        }
        List<MatchRow> created = new ArrayList<>();
        for (PlaceholderSlot s : result.slots()) {
            UUID id = Ids.newId();
            matches.insert(id, tid, "PLAYOFF", null, null, s.slotLabel(), null, null, s.homePlaceholder(),
                    s.awayPlaceholder(), false);
            created.add(matches.find(tid, id).orElseThrow());
        }
        return created;
    }

    @Transactional
    public MatchView updateSchedule(SessionUser user, UUID tid, UUID matchId, MatchScheduleRequest body, int expectedVersion) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        MatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(FixtureService::matchNotFound);
        if (m.version() != expectedVersion) {
            throw staleMatch(m);
        }
        if (!matches.updateSchedule(tid, matchId, body == null ? null : body.date(), body == null ? null : body.time(),
                body == null ? null : body.court(), expectedVersion)) {
            throw staleMatch(matches.find(tid, matchId).orElseThrow());
        }
        var after = new java.util.LinkedHashMap<String, Object>();
        after.put("date", body == null ? null : body.date());
        after.put("time", body == null ? null : body.time());
        after.put("court", body == null ? null : body.court());
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "MATCH_SCHEDULE_UPDATED", "match", matchId, null, after);
        return view(tid, matches.find(tid, matchId).orElseThrow());
    }

    @Transactional
    public MatchView recordWalkover(SessionUser user, UUID tid, UUID matchId, WalkoverRequest body, int expectedVersion) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        MatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(FixtureService::matchNotFound);
        if (m.version() != expectedVersion) {
            throw staleMatch(m);
        }
        if (!("SCHEDULED".equals(m.status()) || "LINEUPS_SET".equals(m.status()))) {
            throw ApiException.unprocessable("WALKOVER_NOT_ALLOWED", "A walkover can't be recorded for this match anymore.");
        }
        UUID presentTeamId = body == null ? null : body.presentTeamId();
        String reason = body == null ? null : (body.reason() == null || body.reason().isBlank() ? null : body.reason().trim());
        walkoverFromScoring(tid, matchId, presentTeamId, reason);
        var after = new java.util.LinkedHashMap<String, Object>();
        after.put("presentTeamId", presentTeamId);
        after.put("reason", reason == null ? "" : reason);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "MATCH_WALKOVER_RECORDED", "match", matchId, null, after);
        return view(tid, matches.find(tid, matchId).orElseThrow());
    }

    /**
     * Core walkover logic (R4, module 5 contract): reusable from a scoring-triggered walkover (C-69's declined
     * repeat-bowler confirmation, BR-WDR-07), which has no {@link SessionUser}/If-Match of its own. The organizer
     * {@link #recordWalkover} path above delegates here after its own status/version checks.
     */
    @Transactional
    public MatchView walkoverFromScoring(UUID tid, UUID matchId, UUID presentTeamId, String reason) {
        MatchRow m = matches.find(tid, matchId).orElseThrow(FixtureService::matchNotFound);
        String status;
        UUID winnerTeamId;
        if (presentTeamId == null) {
            status = "ABANDONED_BOTH_ABSENT";
            winnerTeamId = null;
        } else {
            if (m.homeTeamId() == null || m.awayTeamId() == null) {
                throw ApiException.unprocessable("WALKOVER_NOT_ALLOWED", "Both teams must be known before recording a walkover.");
            }
            if (!presentTeamId.equals(m.homeTeamId()) && !presentTeamId.equals(m.awayTeamId())) {
                throw ApiException.unprocessable("WALKOVER_NOT_ALLOWED", "That team isn't in this match.");
            }
            status = "WALKOVER";
            winnerTeamId = presentTeamId;
        }
        if (!matches.recordWalkover(tid, matchId, status, winnerTeamId, reason, m.version())) {
            throw staleMatch(matches.find(tid, matchId).orElseThrow());
        }
        if (winnerTeamId != null && ("KNOCKOUT".equals(m.stage()) || "PLAYOFF".equals(m.stage()))) {
            advanceWinner(tid, matchId, winnerTeamId);
        }
        return view(tid, matches.find(tid, matchId).orElseThrow());
    }

    /** Writes the known winner (and loser for IPL-style Q1->Q2 brackets) into the next round's slot (BR-FIX-06). */
    public void advanceWinner(UUID tid, UUID matchId, UUID winnerTeamId) {
        MatchRow m = matches.find(tid, matchId).orElseThrow();
        if (m.slotLabel() == null) {
            return;
        }
        advanceSlot(tid, "Winner " + m.slotLabel(), winnerTeamId);
        if (m.homeTeamId() != null && m.awayTeamId() != null) {
            UUID loserTeamId = winnerTeamId.equals(m.homeTeamId()) ? m.awayTeamId() : m.homeTeamId();
            advanceSlot(tid, "Loser " + m.slotLabel(), loserTeamId);
        }
    }

    private void advanceSlot(UUID tid, String placeholder, UUID teamId) {
        for (MatchRow next : matches.findByPlaceholder(tid, placeholder)) {
            if (placeholder.equals(next.homePlaceholder())) {
                matches.writeHomeWinner(tid, next.id(), teamId);
            } else if (placeholder.equals(next.awayPlaceholder())) {
                matches.writeAwayWinner(tid, next.id(), teamId);
            } else if (teamId.equals(next.homeTeamId()) || teamId.equals(next.awayTeamId())) {
                // Already advanced with this same team - re-running advanceWinner is a no-op (LLD §B.4).
            } else {
                // The slot was already filled with a DIFFERENT team. Overwriting it silently would clobber
                // a previously advanced bracket slot; that must go through a correction flow instead (module 5).
                throw new IllegalStateException(
                        "Match " + next.id() + "'s slot for \"" + placeholder + "\" already has a different team.");
            }
        }
    }

    /**
     * R5/BR-COR-07: a reopened-and-re-approved result that changes the winner. Allowed only if the next-round
     * fixture that the old winner advanced into hasn't itself started (still SCHEDULED/LINEUPS_SET); otherwise the
     * bracket is locked and the caller must reject the reopen outright.
     */
    @Transactional
    public void replaceWinner(UUID tid, UUID matchId, UUID newWinnerTeamId) {
        MatchRow m = matches.find(tid, matchId).orElseThrow(FixtureService::matchNotFound);
        if (m.slotLabel() == null) {
            return;
        }
        String placeholder = "Winner " + m.slotLabel();
        for (MatchRow next : matches.findByPlaceholder(tid, placeholder)) {
            if (!("SCHEDULED".equals(next.status()) || "LINEUPS_SET".equals(next.status()))) {
                throw new ApiException(HttpStatus.CONFLICT, "BRACKET_LOCKED",
                        "The next round's match has already started, so the winner here can't be changed.");
            }
        }
        for (MatchRow next : matches.findByPlaceholder(tid, placeholder)) {
            if (placeholder.equals(next.homePlaceholder()) || newWinnerTeamId.equals(next.homeTeamId())) {
                matches.writeHomeWinner(tid, next.id(), newWinnerTeamId);
            } else if (placeholder.equals(next.awayPlaceholder()) || newWinnerTeamId.equals(next.awayTeamId())) {
                matches.writeAwayWinner(tid, next.id(), newWinnerTeamId);
            }
        }
    }

    /**
     * C-74: writes a standings-resolved playoff slot's real team onto its placeholder match row, called from
     * {@code StandingsService.onResultOfficial} once {@code StandingsEngine.fillPlayoffPlaceholders} resolves it.
     * Fills whichever side (home/away) is still a placeholder; a no-op if both sides are already filled.
     */
    @Transactional
    public void fillPlaceholder(UUID tid, UUID matchId, UUID teamId) {
        MatchRow next = matches.find(tid, matchId).orElse(null);
        if (next == null) {
            return;
        }
        if (next.homePlaceholder() != null && next.homeTeamId() == null) {
            matches.writeHomeWinner(tid, matchId, teamId);
        } else if (next.awayPlaceholder() != null && next.awayTeamId() == null) {
            matches.writeAwayWinner(tid, matchId, teamId);
        }
    }

    // ---------------------------------------------------------------- helpers

    List<MatchView> views(UUID tid, List<MatchRow> rows) {
        Map<UUID, String> teamNames = teams.list(tid).stream().collect(java.util.stream.Collectors.toMap(TeamRow::id, TeamRow::name));
        return rows.stream().map(m -> view(m, teamNames)).toList();
    }

    MatchView view(UUID tid, MatchRow m) {
        Map<UUID, String> teamNames = teams.list(tid).stream().collect(java.util.stream.Collectors.toMap(TeamRow::id, TeamRow::name));
        return view(m, teamNames);
    }

    private static MatchView view(MatchRow m, Map<UUID, String> teamNames) {
        Integer round = m.roundRobinRound() != null ? m.roundRobinRound() : m.knockoutRound();
        return new MatchView(m.id(), m.stage(), round, m.slotLabel(), ref(m.homeTeamId(), teamNames),
                m.homePlaceholder(), ref(m.awayTeamId(), teamNames), m.awayPlaceholder(), m.bye(), m.scheduledDate(),
                m.scheduledTime(), m.court(), m.status(), ref(m.winnerTeamId(), teamNames), m.walkoverReason(),
                ref(m.repeatBowlerTeamId(), teamNames), m.version());
    }

    private static MatchTeamRef ref(UUID teamId, Map<UUID, String> teamNames) {
        return teamId == null ? null : new MatchTeamRef(teamId, teamNames.get(teamId));
    }

    Rules currentRules(UUID tid) {
        return rulesRepo.find(tid).orElseThrow(TournamentService::notFound).rules();
    }

    static ApiException matchNotFound() {
        return ApiException.notFound("MATCH_NOT_FOUND", "Match not found.");
    }

    private static ApiException staleMatch(MatchRow m) {
        return new ApiException(HttpStatus.CONFLICT, "STALE_MATCH",
                "Someone changed this match in another tab. Reload to see it.", List.of(), Map.of("currentVersion", m.version()));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/fixtures/FixtureViewService.java -->
### `app/src/main/java/com/bolibazz/fixtures/FixtureViewService.java`
```java
package com.bolibazz.fixtures;

import com.bolibazz.fixtures.MatchRepository.MatchRow;
import com.bolibazz.fixtures.PublicFixtureDtos.PublicFixturesView;
import com.bolibazz.fixtures.PublicFixtureDtos.PublicMatchTeamRef;
import com.bolibazz.fixtures.PublicFixtureDtos.PublicMatchView;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.viewer.ViewerService;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public fixture list by viewer code (LLD §B.4/B.5): same shape as the organizer view, allow-listed. */
@Service
public class FixtureViewService {

    private final ViewerService viewerService;
    private final TeamRepository teams;
    private final MatchRepository matches;

    public FixtureViewService(ViewerService viewerService, TeamRepository teams, MatchRepository matches) {
        this.viewerService = viewerService;
        this.teams = teams;
        this.matches = matches;
    }

    @Transactional(readOnly = true)
    public PublicFixturesView fixtures(String code) {
        UUID tid = viewerService.resolve(code).tournamentId();
        Map<UUID, String> teamNames = teams.list(tid).stream().collect(java.util.stream.Collectors.toMap(TeamRow::id, TeamRow::name));
        return new PublicFixturesView(matches.list(tid).stream().map(m -> view(m, teamNames)).toList());
    }

    private PublicMatchView view(MatchRow m, Map<UUID, String> teamNames) {
        Integer round = m.roundRobinRound() != null ? m.roundRobinRound() : m.knockoutRound();
        boolean lineupSet = "LINEUPS_SET".equals(m.status()) || m.lineupLockedAt() != null;
        return new PublicMatchView(m.id(), m.stage(), round, m.slotLabel(), ref(m.homeTeamId(), teamNames), m.homePlaceholder(),
                ref(m.awayTeamId(), teamNames), m.awayPlaceholder(), m.bye(), m.scheduledDate(), m.scheduledTime(),
                m.court(), m.status(), ref(m.winnerTeamId(), teamNames), m.walkoverReason(), lineupSet);
    }

    private static PublicMatchTeamRef ref(UUID teamId, Map<UUID, String> teamNames) {
        return teamId == null ? null : new PublicMatchTeamRef(teamNames.get(teamId));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/fixtures/FixtureViewerController.java -->
### `app/src/main/java/com/bolibazz/fixtures/FixtureViewerController.java`
```java
package com.bolibazz.fixtures;

import com.bolibazz.fixtures.PublicFixtureDtos.PublicFixturesView;
import com.bolibazz.viewer.ViewerCodeGuard;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public viewer endpoint for fixtures (LLD §B.5), following {@code AuctionViewerController}'s pattern. */
@RestController
@RequestMapping("/api/v1/viewer/{code}")
public class FixtureViewerController {

    private final FixtureViewService service;
    private final ViewerCodeGuard guard;

    public FixtureViewerController(FixtureViewService service, ViewerCodeGuard guard) {
        this.service = service;
        this.guard = guard;
    }

    @GetMapping("/fixtures")
    public ResponseEntity<PublicFixturesView> fixtures(@PathVariable String code, HttpServletRequest request) {
        PublicFixturesView v = guard.run(request, () -> service.fixtures(code));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(v);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/fixtures/LineupService.java -->
### `app/src/main/java/com/bolibazz/fixtures/LineupService.java`
```java
package com.bolibazz.fixtures;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.fixtures.FixtureDtos.EligiblePlayerView;
import com.bolibazz.fixtures.FixtureDtos.LineupSubmitResult;
import com.bolibazz.fixtures.MatchLineupRepository.LineupRow;
import com.bolibazz.fixtures.MatchRepository.MatchRow;
import com.bolibazz.fixtures.rules.BowlingPatternChecker;
import com.bolibazz.fixtures.rules.LineupHeadcountChecker;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lineup selection, headcount and bowling-pattern feasibility (LLD §B.4, BR-MAT-01/05/05a, BR-WDR-05/07). */
@Service
public class LineupService {

    private final TournamentService tournamentService;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final MatchRepository matches;
    private final MatchLineupRepository lineups;
    private final SquadMemberRepository squadMembers;
    private final ApplicantRepository applicants;
    private final FixtureService fixtureService;
    private final Audit audit;

    public LineupService(TournamentService tournamentService, RulesRepository rulesRepo, TeamRepository teams,
                         MatchRepository matches, MatchLineupRepository lineups, SquadMemberRepository squadMembers,
                         ApplicantRepository applicants, FixtureService fixtureService, Audit audit) {
        this.tournamentService = tournamentService;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.matches = matches;
        this.lineups = lineups;
        this.squadMembers = squadMembers;
        this.applicants = applicants;
        this.fixtureService = fixtureService;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<EligiblePlayerView> eligiblePlayers(SessionUser user, UUID tid, UUID matchId, UUID teamId) {
        tournamentService.owned(user, tid);
        MatchRow m = matches.find(tid, matchId).orElseThrow(FixtureService::matchNotFound);
        teams.find(tid, teamId).orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
        requireTeamInMatch(m, teamId);
        return activeMembers(tid, teamId).stream()
                .map(member -> {
                    ApplicantRow a = applicants.find(tid, member.applicantId()).orElse(null);
                    String photoUrl = a == null || a.photoImageId() == null ? null
                            : "/api/v1/tournaments/" + tid + "/applicants/" + a.id() + "/photo?v="
                                    + a.photoImageId().toString().substring(0, 12);
                    return new EligiblePlayerView(member.id(), a == null ? "" : a.name(), member.role(), photoUrl);
                })
                .toList();
    }

    @Transactional
    public LineupSubmitResult submit(SessionUser user, UUID tid, UUID matchId, UUID teamId, List<UUID> squadMemberIds,
                                     int expectedVersion) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        MatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(FixtureService::matchNotFound);
        if (m.version() != expectedVersion) {
            throw staleMatch(m);
        }
        teams.find(tid, teamId).orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
        requireTeamInMatch(m, teamId);
        List<UUID> ids = squadMemberIds == null ? List.of() : squadMemberIds;
        if (new java.util.HashSet<>(ids).size() != ids.size()) {
            throw ApiException.unprocessable("LINEUP_DUPLICATE_PLAYER", "The same player is listed twice.");
        }
        List<MemberRow> activeForTeam = activeMembers(tid, teamId);
        Map<UUID, MemberRow> byId = activeForTeam.stream().collect(java.util.stream.Collectors.toMap(MemberRow::id, x -> x));
        for (UUID id : ids) {
            if (!byId.containsKey(id)) {
                throw ApiException.unprocessable("LINEUP_PLAYER_INVALID", "That player isn't on this team's active roster.");
            }
        }
        Rules rules = currentRules(tid);
        LineupHeadcountChecker.Result headcount = LineupHeadcountChecker.check(activeForTeam.size(), rules.playingSide());
        if (headcount.walkoverRequired()) {
            throw ApiException.unprocessable("WALKOVER_REQUIRED", headcount.reason());
        }
        if (ids.size() != headcount.requiredSize()) {
            throw ApiException.unprocessable("LINEUP_WRONG_SIZE", "Submit exactly " + headcount.requiredSize() + " players.");
        }
        BowlingPatternChecker.Result bowling = BowlingPatternChecker.check(ids.size(), rules.oversPerSide(),
                rules.bowlingPatternType(), rules.bowlingPattern());
        if (bowling.blocked()) {
            throw ApiException.unprocessable("BOWLING_PATTERN_INFEASIBLE", bowling.reason());
        }

        lineups.deleteForTeam(tid, matchId, teamId);
        for (UUID memberId : ids) {
            lineups.insert(Ids.newId(), tid, matchId, teamId, memberId);
        }
        UUID newRepeatBowlerTeam = bowling.needsRepeatBowler() ? teamId
                : (teamId.equals(m.repeatBowlerTeamId()) ? null : m.repeatBowlerTeamId());
        matches.setRepeatBowlerTeam(tid, matchId, newRepeatBowlerTeam);

        MatchRow refreshed = matches.find(tid, matchId).orElseThrow();
        boolean homeSet = refreshed.homeTeamId() != null && !lineups.byMatchAndTeam(tid, matchId, refreshed.homeTeamId()).isEmpty();
        boolean awaySet = refreshed.awayTeamId() != null && !lineups.byMatchAndTeam(tid, matchId, refreshed.awayTeamId()).isEmpty();
        if (homeSet && awaySet) {
            matches.setLineupLocked(tid, matchId);
        }

        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "LINEUP_SUBMITTED", "match", matchId,
                null, Map.of("teamId", teamId, "size", ids.size()));
        MatchRow finalRow = matches.find(tid, matchId).orElseThrow();
        return new LineupSubmitResult(fixtureService.view(tid, finalRow), ids.size(), headcount.requiredSize(),
                bowling.needsRepeatBowler());
    }

    private static void requireTeamInMatch(MatchRow m, UUID teamId) {
        if (!teamId.equals(m.homeTeamId()) && !teamId.equals(m.awayTeamId())) {
            throw ApiException.notFound("TEAM_NOT_IN_MATCH", "That team isn't playing in this fixture.");
        }
    }

    private List<MemberRow> activeMembers(UUID tid, UUID teamId) {
        return squadMembers.listByTeam(tid, teamId).stream().filter(m -> "ACTIVE".equals(m.status())).toList();
    }

    private Rules currentRules(UUID tid) {
        return rulesRepo.find(tid).orElseThrow(TournamentService::notFound).rules();
    }

    private static ApiException staleMatch(MatchRow m) {
        return new ApiException(HttpStatus.CONFLICT, "STALE_MATCH",
                "Someone changed this match in another tab. Reload to see it.", List.of(), Map.of("currentVersion", m.version()));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/fixtures/MatchLineupRepository.java -->
### `app/src/main/java/com/bolibazz/fixtures/MatchLineupRepository.java`
```java
package com.bolibazz.fixtures;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** `match_lineup` rows: a team's playing side for a fixture (LLD §B.2). */
@Repository
public class MatchLineupRepository {

    public record LineupRow(UUID id, UUID tournamentId, UUID matchId, UUID teamId, UUID squadMemberId, Instant submittedAt) {
    }

    private static final String COLS = "id, tournament_id, match_id, team_id, squad_member_id, submitted_at";

    private final JdbcClient jdbc;

    public MatchLineupRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tid, UUID matchId, UUID teamId, UUID squadMemberId) {
        jdbc.sql("""
                INSERT INTO match_lineup (id, tournament_id, match_id, team_id, squad_member_id)
                VALUES (:id, :tid, :match, :team, :member)""")
                .param("id", id).param("tid", tid).param("match", matchId).param("team", teamId)
                .param("member", squadMemberId).update();
    }

    public List<LineupRow> byMatch(UUID tid, UUID matchId) {
        return jdbc.sql("SELECT " + COLS + " FROM match_lineup WHERE tournament_id = :tid AND match_id = :match")
                .param("tid", tid).param("match", matchId).query(MatchLineupRepository::map).list();
    }

    public List<LineupRow> byMatchAndTeam(UUID tid, UUID matchId, UUID teamId) {
        return jdbc.sql("SELECT " + COLS + " FROM match_lineup WHERE tournament_id = :tid AND match_id = :match AND team_id = :team")
                .param("tid", tid).param("match", matchId).param("team", teamId).query(MatchLineupRepository::map).list();
    }

    public void deleteForTeam(UUID tid, UUID matchId, UUID teamId) {
        jdbc.sql("DELETE FROM match_lineup WHERE tournament_id = :tid AND match_id = :match AND team_id = :team")
                .param("tid", tid).param("match", matchId).param("team", teamId).update();
    }

    public boolean existsForTournament(UUID tid) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM match_lineup WHERE tournament_id = :tid)")
                .param("tid", tid).query(Boolean.class).single();
    }

    static LineupRow map(ResultSet rs, int n) throws SQLException {
        return new LineupRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"),
                (UUID) rs.getObject("match_id"), (UUID) rs.getObject("team_id"), (UUID) rs.getObject("squad_member_id"),
                rs.getTimestamp("submitted_at").toInstant());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/fixtures/MatchRepository.java -->
### `app/src/main/java/com/bolibazz/fixtures/MatchRepository.java`
```java
package com.bolibazz.fixtures;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** `match` rows: one per fixture, covering league, knockout and playoff stages alike (LLD §B.2, P-52). */
@Repository
public class MatchRepository {

    public record MatchRow(UUID id, UUID tournamentId, String stage, Integer roundRobinRound, Integer knockoutRound,
                           String slotLabel, UUID homeTeamId, UUID awayTeamId, String homePlaceholder,
                           String awayPlaceholder, boolean bye, LocalDate scheduledDate, LocalTime scheduledTime,
                           String court, String status, UUID winnerTeamId, String walkoverReason,
                           UUID repeatBowlerTeamId, Instant lineupLockedAt, int version) {
    }

    private static final String COLS = """
            id, tournament_id, stage, round_robin_round, knockout_round, slot_label, home_team_id, away_team_id,
            home_placeholder, away_placeholder, bye, scheduled_date, scheduled_time, court, status, winner_team_id,
            walkover_reason, repeat_bowler_team_id, lineup_locked_at, version""";

    private final JdbcClient jdbc;

    public MatchRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tid, String stage, Integer roundRobinRound, Integer knockoutRound,
                       String slotLabel, UUID homeTeamId, UUID awayTeamId, String homePlaceholder,
                       String awayPlaceholder, boolean bye) {
        jdbc.sql("""
                INSERT INTO match (id, tournament_id, stage, round_robin_round, knockout_round, slot_label,
                                   home_team_id, away_team_id, home_placeholder, away_placeholder, bye)
                VALUES (:id, :tid, :stage, :rr, :kr, :label, :home, :away, :homeP, :awayP, :bye)""")
                .param("id", id).param("tid", tid).param("stage", stage).param("rr", roundRobinRound)
                .param("kr", knockoutRound).param("label", slotLabel).param("home", homeTeamId).param("away", awayTeamId)
                .param("homeP", homePlaceholder).param("awayP", awayPlaceholder).param("bye", bye).update();
    }

    public Optional<MatchRow> find(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid AND id = :id")
                .param("tid", tid).param("id", id).query(MatchRepository::map).optional();
    }

    public Optional<MatchRow> findForUpdate(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid AND id = :id FOR UPDATE")
                .param("tid", tid).param("id", id).query(MatchRepository::map).optional();
    }

    public List<MatchRow> list(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid "
                        + "ORDER BY stage, round_robin_round NULLS LAST, knockout_round NULLS LAST, slot_label NULLS LAST")
                .param("tid", tid).query(MatchRepository::map).list();
    }

    /** True once any match has moved past SCHEDULED - a regenerate must not silently discard recorded work. */
    public boolean anyNonScheduled(UUID tid) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM match WHERE tournament_id = :tid AND status <> 'SCHEDULED')")
                .param("tid", tid).query(Boolean.class).single();
    }

    public int deleteScheduled(UUID tid) {
        return jdbc.sql("DELETE FROM match WHERE tournament_id = :tid AND status = 'SCHEDULED'")
                .param("tid", tid).update();
    }

    public boolean updateSchedule(UUID tid, UUID id, LocalDate date, LocalTime time, String court, int expectedVersion) {
        return jdbc.sql("""
                UPDATE match SET scheduled_date = :date, scheduled_time = :time, court = :court,
                                updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("date", date == null ? null : Date.valueOf(date)).param("time", time == null ? null : Time.valueOf(time))
                .param("court", court).param("tid", tid).param("id", id).param("v", expectedVersion).update() == 1;
    }

    public boolean recordWalkover(UUID tid, UUID id, String status, UUID winnerTeamId, String reason, int expectedVersion) {
        return jdbc.sql("""
                UPDATE match SET status = :status, winner_team_id = :winner, walkover_reason = :reason,
                                updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("status", status).param("winner", winnerTeamId).param("reason", reason)
                .param("tid", tid).param("id", id).param("v", expectedVersion).update() == 1;
    }

    public boolean writeHomeWinner(UUID tid, UUID id, UUID winnerTeamId) {
        // BR-COR-07: the placeholder text is kept (not nulled) so a later reopened result can still find this
        // slot via findByPlaceholder - the view layer already prefers the resolved team name over the placeholder.
        return jdbc.sql("""
                UPDATE match SET home_team_id = :winner, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id""")
                .param("winner", winnerTeamId).param("tid", tid).param("id", id).update() == 1;
    }

    public boolean writeAwayWinner(UUID tid, UUID id, UUID winnerTeamId) {
        return jdbc.sql("""
                UPDATE match SET away_team_id = :winner, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id""")
                .param("winner", winnerTeamId).param("tid", tid).param("id", id).update() == 1;
    }

    /** Next-round slots whose placeholder references this match's result (e.g. "Winner R1M2"). */
    public List<MatchRow> findByPlaceholder(UUID tid, String placeholderText) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid "
                        + "AND (home_placeholder = :p OR away_placeholder = :p)")
                .param("tid", tid).param("p", placeholderText).query(MatchRepository::map).list();
    }

    public boolean setLineupLocked(UUID tid, UUID id) {
        return jdbc.sql("""
                UPDATE match SET status = 'LINEUPS_SET', lineup_locked_at = now(), updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id""")
                .param("tid", tid).param("id", id).update() == 1;
    }

    public void setRepeatBowlerTeam(UUID tid, UUID id, UUID teamId) {
        jdbc.sql("""
                UPDATE match SET repeat_bowler_team_id = :team, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id""")
                .param("team", teamId).param("tid", tid).param("id", id).update();
    }

    static MatchRow map(ResultSet rs, int n) throws SQLException {
        Date date = rs.getDate("scheduled_date");
        Time time = rs.getTime("scheduled_time");
        Timestamp lineupLockedAt = rs.getTimestamp("lineup_locked_at");
        return new MatchRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), rs.getString("stage"),
                (Integer) rs.getObject("round_robin_round"), (Integer) rs.getObject("knockout_round"),
                rs.getString("slot_label"), (UUID) rs.getObject("home_team_id"), (UUID) rs.getObject("away_team_id"),
                rs.getString("home_placeholder"), rs.getString("away_placeholder"), rs.getBoolean("bye"),
                date == null ? null : date.toLocalDate(), time == null ? null : time.toLocalTime(),
                rs.getString("court"), rs.getString("status"), (UUID) rs.getObject("winner_team_id"),
                rs.getString("walkover_reason"), (UUID) rs.getObject("repeat_bowler_team_id"),
                lineupLockedAt == null ? null : lineupLockedAt.toInstant(), rs.getInt("version"));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/fixtures/PublicFixtureDtos.java -->
### `app/src/main/java/com/bolibazz/fixtures/PublicFixtureDtos.java`
```java
package com.bolibazz.fixtures;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Viewer-facing API records for module 4 (LLD §B.5), an explicit allow-list (AGENTS rule 3): schedule,
 * pairing or placeholder, court, status - no squad member IDs, no organizer-only fields.
 */
public final class PublicFixtureDtos {

    private PublicFixtureDtos() {
    }

    public record PublicMatchTeamRef(String name) {
    }

    public record PublicMatchView(UUID id, String stage, Integer round, String slotLabel, PublicMatchTeamRef homeTeam,
                                  String homePlaceholder, PublicMatchTeamRef awayTeam, String awayPlaceholder,
                                  boolean bye, LocalDate date, LocalTime time, String court, String status,
                                  PublicMatchTeamRef winnerTeam, String walkoverReason, boolean lineupSet) {
    }

    public record PublicFixturesView(List<PublicMatchView> matches) {
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/fixtures/rules/BowlingPatternChecker.java -->
### `app/src/main/java/com/bolibazz/fixtures/rules/BowlingPatternChecker.java`
```java
package com.bolibazz.fixtures.rules;

import com.bolibazz.tournament.rules.Rules.BowlingPatternType;
import java.util.List;

/**
 * Bowling-pattern feasibility at lineup submission (BR-MAT-05, new BR-MAT-05a / C-69, LLD §B.3, P-54). A pure
 * function of lineup size and the tournament's pattern fields - no SQL. Preview and save call the same
 * method (AGENTS rule 4).
 */
public final class BowlingPatternChecker {

    private BowlingPatternChecker() {
    }

    public enum Outcome { FEASIBLE, FEASIBLE_NEEDS_REPEAT_BOWLER, REJECTED }

    public record Result(Outcome outcome, String reason) {
        public boolean blocked() {
            return outcome == Outcome.REJECTED;
        }

        public boolean needsRepeatBowler() {
            return outcome == Outcome.FEASIBLE_NEEDS_REPEAT_BOWLER;
        }
    }

    public static Result check(int lineupSize, int oversPerSide, BowlingPatternType patternType, List<Integer> customPattern) {
        int required = patternType == BowlingPatternType.FRESH_EVERY_OVER ? oversPerSide : customPattern.size();
        if (lineupSize >= required) {
            return new Result(Outcome.FEASIBLE, null);
        }
        if (lineupSize == required - 1) {
            return new Result(Outcome.FEASIBLE_NEEDS_REPEAT_BOWLER, null);
        }
        return new Result(Outcome.REJECTED,
                lineupSize + " players can't bowl " + oversPerSide + " fresh-bowler overs.");
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/fixtures/rules/KnockoutBracketGenerator.java -->
### `app/src/main/java/com/bolibazz/fixtures/rules/KnockoutBracketGenerator.java`
```java
package com.bolibazz.fixtures.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * Knockout-only bracket: recorded random draw, byes to one team per round when the remaining count is odd,
 * full bracket fixed at setup (BR-FIX-01/05, C-23, C-24, LLD §B.3). A later round's teams aren't known until
 * module 5 decides a winner, so those slots carry a placeholder label instead of a team ID (P-53).
 */
public final class KnockoutBracketGenerator {

    private KnockoutBracketGenerator() {
    }

    /** One line feeding into a match: either a known team (round 1, or a bye carried forward) or a placeholder. */
    private record Feeder(UUID teamId, String placeholder) {
        static Feeder team(UUID id) {
            return new Feeder(id, null);
        }

        static Feeder placeholder(String text) {
            return new Feeder(null, text);
        }
    }

    public record Slot(int round, String slotLabel, UUID homeTeamId, UUID awayTeamId, String homePlaceholder,
                       String awayPlaceholder, boolean bye) {
    }

    public record Bracket(List<Slot> slots) {
    }

    public static Bracket draw(List<UUID> teamIds, RandomGenerator rng) {
        List<UUID> shuffled = new ArrayList<>(teamIds);
        shuffle(shuffled, rng);

        List<Feeder> feeders = new ArrayList<>();
        for (UUID id : shuffled) {
            feeders.add(Feeder.team(id));
        }
        List<Slot> slots = new ArrayList<>();
        // C-24: no feeder gets a second bye if another arrangement avoids it.
        java.util.Set<Feeder> alreadyByed = new java.util.HashSet<>();
        int round = 1;
        while (feeders.size() > 1) {
            boolean isFinal = feeders.size() == 2;
            List<Feeder> roundFeeders = new ArrayList<>(feeders);
            Feeder byeFeeder = null;
            if (roundFeeders.size() % 2 != 0) {
                int byeIndex = -1;
                for (int i = roundFeeders.size() - 1; i >= 0; i--) {
                    if (!alreadyByed.contains(roundFeeders.get(i))) {
                        byeIndex = i;
                        break;
                    }
                }
                // Defensive fallback only: every remaining feeder has already had a bye, which shouldn't
                // happen because a feeder that already took one always plays its very next round.
                if (byeIndex == -1) {
                    byeIndex = roundFeeders.size() - 1;
                }
                byeFeeder = roundFeeders.remove(byeIndex);
                alreadyByed.add(byeFeeder);
            }
            List<Feeder> next = new ArrayList<>();
            int matches = roundFeeders.size() / 2;
            for (int i = 0; i < matches; i++) {
                Feeder home = roundFeeders.get(2 * i);
                Feeder away = roundFeeders.get(2 * i + 1);
                String label = isFinal ? "Final" : "R" + round + "M" + (i + 1);
                slots.add(new Slot(round, label, home.teamId(), away.teamId(),
                        home.teamId() == null ? home.placeholder() : null,
                        away.teamId() == null ? away.placeholder() : null, false));
                next.add(Feeder.placeholder("Winner " + label));
            }
            if (byeFeeder != null) {
                String label = "R" + round + "Bye";
                slots.add(new Slot(round, label, byeFeeder.teamId(), null,
                        byeFeeder.teamId() == null ? byeFeeder.placeholder() : null, null, true));
                next.add(byeFeeder);
            }
            feeders = next;
            round++;
        }
        return new Bracket(slots);
    }

    private static void shuffle(List<UUID> list, RandomGenerator rng) {
        for (int i = list.size() - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            UUID tmp = list.get(i);
            list.set(i, list.get(j));
            list.set(j, tmp);
        }
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/fixtures/rules/LineupHeadcountChecker.java -->
### `app/src/main/java/com/bolibazz/fixtures/rules/LineupHeadcountChecker.java`
```java
package com.bolibazz.fixtures.rules;

/**
 * Headcount rules for a lineup (BR-WDR-05/07, AC-MAT-01, AC-WDR-04/05/07, LLD §B.3): full playing side when
 * enough players are available; one short accepted only when short by exactly one; anything short of that is
 * a walkover (the team is too depleted to field a side).
 */
public final class LineupHeadcountChecker {

    private LineupHeadcountChecker() {
    }

    public enum Outcome { FULL_SIDE, ONE_SHORT, WALKOVER_REQUIRED }

    public record Result(Outcome outcome, int requiredSize, String reason) {
        public boolean walkoverRequired() {
            return outcome == Outcome.WALKOVER_REQUIRED;
        }
    }

    public static Result check(int available, int required) {
        if (available >= required) {
            return new Result(Outcome.FULL_SIDE, required, null);
        }
        if (available == required - 1) {
            return new Result(Outcome.ONE_SHORT, available, null);
        }
        return new Result(Outcome.WALKOVER_REQUIRED, available,
                "This team has " + available + " available; a walkover is required.");
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/fixtures/rules/PlayoffShapeGenerator.java -->
### `app/src/main/java/com/bolibazz/fixtures/rules/PlayoffShapeGenerator.java`
```java
package com.bolibazz.fixtures.rules;

import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.rules.Rules.PlayoffFormat;
import java.util.List;
import java.util.Optional;

/**
 * Fixed placeholder structure for a league-plus-playoffs format (BR-FIX-03, LLD §B.3). Deterministic per
 * format: no randomness, no real team IDs (filling placeholders from the final table is deferred, P-49).
 */
public final class PlayoffShapeGenerator {

    private PlayoffShapeGenerator() {
    }

    public record PlaceholderSlot(String slotLabel, String homePlaceholder, String awayPlaceholder) {
    }

    public record Result(List<PlaceholderSlot> slots, Violation violation) {
        public boolean valid() {
            return violation == null;
        }
    }

    public static Result shape(PlayoffFormat format, int teamCount) {
        Optional<Violation> tooFew = minimumTeams(format, teamCount);
        if (tooFew.isPresent()) {
            return new Result(List.of(), tooFew.get());
        }
        List<PlaceholderSlot> slots = switch (format) {
            case TOP4 -> List.of(
                    new PlaceholderSlot("SF1", "1st place", "4th place"),
                    new PlaceholderSlot("SF2", "2nd place", "3rd place"),
                    new PlaceholderSlot("Final", "Winner SF1", "Winner SF2"));
            case IPL -> List.of(
                    new PlaceholderSlot("Q1", "1st place", "2nd place"),
                    new PlaceholderSlot("Eliminator", "3rd place", "4th place"),
                    new PlaceholderSlot("Q2", "Loser Q1", "Winner Eliminator"),
                    new PlaceholderSlot("Final", "Winner Q1", "Winner Q2"));
            case TOP2 -> List.of(new PlaceholderSlot("Final", "1st place", "2nd place"));
        };
        return new Result(slots, null);
    }

    private static Optional<Violation> minimumTeams(PlayoffFormat format, int teamCount) {
        int min = switch (format) {
            case TOP4, IPL -> 4;
            case TOP2 -> 3;
        };
        if (teamCount < min) {
            return Optional.of(Violation.of("playoffFormat", "PLAYOFF_FORMAT_NEEDS_MORE_TEAMS",
                    format.name() + " playoffs need at least " + min + " teams (currently " + teamCount + ")."));
        }
        return Optional.empty();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/fixtures/rules/RoundRobinGenerator.java -->
### `app/src/main/java/com/bolibazz/fixtures/rules/RoundRobinGenerator.java`
```java
package com.bolibazz.fixtures.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * League fixtures via the circle method (BR-FIX-02, LLD §B.3). Pure Java, no Spring, no SQL.
 */
public final class RoundRobinGenerator {

    private RoundRobinGenerator() {
    }

    public record Pairing(int round, UUID homeTeamId, UUID awayTeamId) {
    }

    /** Standard circle method. An odd team count gets a rotating bye placeholder dropped from the result. */
    public static List<Pairing> singleRoundRobin(List<UUID> teamIds) {
        List<UUID> teams = new ArrayList<>(teamIds);
        boolean bye = teams.size() % 2 != 0;
        if (bye) {
            teams.add(null); // bye placeholder, never a real pairing
        }
        int n = teams.size();
        int rounds = n - 1;
        UUID fixed = teams.get(0);
        List<UUID> rotating = new ArrayList<>(teams.subList(1, n));
        List<Pairing> result = new ArrayList<>();
        for (int r = 0; r < rounds; r++) {
            List<UUID> arranged = new ArrayList<>();
            arranged.add(fixed);
            arranged.addAll(rotating);
            for (int i = 0; i < n / 2; i++) {
                UUID home = arranged.get(i);
                UUID away = arranged.get(n - 1 - i);
                if (home != null && away != null) {
                    result.add(new Pairing(r + 1, home, away));
                }
            }
            UUID last = rotating.remove(rotating.size() - 1);
            rotating.add(0, last);
        }
        return result;
    }

    /** The single round-robin's fixtures, plus the return leg with home/away swapped (no venue meaning here). */
    public static List<Pairing> doubleRoundRobin(List<UUID> teamIds) {
        List<Pairing> first = singleRoundRobin(teamIds);
        int legRounds = first.stream().mapToInt(Pairing::round).max().orElse(0);
        List<Pairing> result = new ArrayList<>(first);
        for (Pairing p : first) {
            result.add(new Pairing(p.round() + legRounds, p.awayTeamId(), p.homeTeamId()));
        }
        return result;
    }
}
```
