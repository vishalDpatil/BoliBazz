package com.bolibazz.fixtures;

import com.bolibazz.fixtures.FixtureDtos.*;
import com.bolibazz.fixtures.PublicFixtureDtos.PublicManOfTheMatch;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.RequestHeaders;
import com.bolibazz.standings.LeaderboardService;
import com.bolibazz.standings.rules.LeaderboardCalculator.TopPerformer;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Organizer API for fixtures and lineups (LLD §B.5). Ownership is checked in the service on every call. */
@RestController
@RequestMapping("/api/v1/tournaments/{tid}/fixtures")
public class FixtureController {

    private final FixtureService fixtures;
    private final LineupService lineups;
    private final LeaderboardService leaderboards;

    public FixtureController(FixtureService fixtures, LineupService lineups, LeaderboardService leaderboards) {
        this.fixtures = fixtures;
        this.lineups = lineups;
        this.leaderboards = leaderboards;
    }

    @GetMapping
    public List<MatchView> list(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return attachManOfTheMatch(leaderboards, tid, fixtures.list(user, tid));
    }

    public static List<MatchView> attachManOfTheMatch(LeaderboardService leaderboards, UUID tid, List<MatchView> views) {
        boolean anyOfficial = views.stream().anyMatch(m -> "OFFICIAL".equals(m.status()));
        if (!anyOfficial) {
            return views;
        }
        Map<UUID, TopPerformer> momByMatch = leaderboards.manOfTheMatchByMatch(tid);
        return views.stream().map(m -> {
            TopPerformer mom = momByMatch.get(m.id());
            if (mom == null) {
                return m;
            }
            return m.withManOfTheMatch(new PublicManOfTheMatch(
                    mom.playerName(), mom.teamName(), mom.mvpPoints(),
                    mom.runs(), mom.wickets(), mom.dots(), mom.manual(), mom.photoUrl()));
        }).toList();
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

    @PostMapping("/{matchId}/reschedule")
    public List<MatchView> reschedule(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                      @PathVariable UUID matchId, @RequestHeader("If-Match") String ifMatch,
                                      @RequestBody(required = false) RescheduleRequest body) {
        return fixtures.reschedule(user, tid, matchId, body, RequestHeaders.parseVersion(ifMatch));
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
