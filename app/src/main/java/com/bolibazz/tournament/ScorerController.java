package com.bolibazz.tournament;

import com.bolibazz.fixtures.FixtureController;
import com.bolibazz.fixtures.FixtureDtos.EligiblePlayerView;
import com.bolibazz.fixtures.FixtureDtos.LineupSubmitRequest;
import com.bolibazz.fixtures.FixtureDtos.LineupSubmitResult;
import com.bolibazz.fixtures.FixtureDtos.MatchView;
import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.fixtures.LineupService;
import com.bolibazz.identity.ScorerUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.RequestHeaders;
import com.bolibazz.standings.LeaderboardService;
import com.bolibazz.tournament.rules.Rules;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Scorer API (role SCORER only). Strictly scoped to {@link ScorerUser#tournamentId()} (BR-ACC-03). */
@RestController
@RequestMapping("/api/v1/scorer")
public class ScorerController {

    public record ScorerHome(UUID tournamentId, String tournamentName, String username, String viewerCode) {
    }

    public record ScorerRulesView(Rules rules) {
    }

    private final ScorerService scorers;
    private final FixtureService fixtures;
    private final LineupService lineups;
    private final RulesRepository rulesRepo;
    private final LeaderboardService leaderboards;

    public ScorerController(ScorerService scorers, FixtureService fixtures, LineupService lineups,
                            RulesRepository rulesRepo, LeaderboardService leaderboards) {
        this.scorers = scorers;
        this.fixtures = fixtures;
        this.lineups = lineups;
        this.rulesRepo = rulesRepo;
        this.leaderboards = leaderboards;
    }

    @GetMapping("/me")
    public ScorerHome me(@AuthenticationPrincipal ScorerUser scorer) {
        UUID tid = scorer.tournamentId();
        return new ScorerHome(tid, scorers.tournamentName(tid), scorer.username(), scorers.viewerCode(tid));
    }

    @GetMapping("/rules")
    public ScorerRulesView rules(@AuthenticationPrincipal ScorerUser scorer) {
        Rules rules = rulesRepo.find(scorer.tournamentId()).orElseThrow(TournamentService::notFound).rules();
        return new ScorerRulesView(rules);
    }

    @GetMapping("/fixtures")
    public List<MatchView> fixtures(@AuthenticationPrincipal ScorerUser scorer) {
        UUID tid = scorer.tournamentId();
        return FixtureController.attachManOfTheMatch(leaderboards, tid, fixtures.listForTournament(tid));
    }

    @GetMapping("/fixtures/{matchId}/lineups/{teamId}/eligible-players")
    public List<EligiblePlayerView> eligiblePlayers(@AuthenticationPrincipal ScorerUser scorer,
                                                    @PathVariable UUID matchId, @PathVariable UUID teamId) {
        return lineups.eligiblePlayersForTournament(scorer.tournamentId(), matchId, teamId);
    }

    @PostMapping("/fixtures/{matchId}/lineups/{teamId}")
    public LineupSubmitResult submitLineup(@AuthenticationPrincipal ScorerUser scorer,
                                           @PathVariable UUID matchId, @PathVariable UUID teamId,
                                           @RequestHeader("If-Match") String ifMatch,
                                           @RequestBody(required = false) LineupSubmitRequest body) {
        if (body == null || body.squadMemberIds() == null) {
            throw ApiException.unprocessable("LINEUP_INVALID", "A list of players is required.");
        }
        return lineups.submitForTournament(scorer.tournamentId(), matchId, teamId, body.squadMemberIds(),
                RequestHeaders.parseVersion(ifMatch), Audit.Actor.SCORER, scorer.id());
    }
}
