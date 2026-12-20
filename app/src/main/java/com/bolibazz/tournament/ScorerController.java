package com.bolibazz.tournament;

import com.bolibazz.fixtures.FixtureDtos.MatchView;
import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.identity.ScorerUser;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Scorer API (role SCORER only). Strictly scoped to {@link ScorerUser#tournamentId()} (BR-ACC-03). */
@RestController
@RequestMapping("/api/v1/scorer")
public class ScorerController {

    public record ScorerHome(UUID tournamentId, String tournamentName, String username, String viewerCode) {
    }

    private final ScorerService scorers;
    private final FixtureService fixtures;

    public ScorerController(ScorerService scorers, FixtureService fixtures) {
        this.scorers = scorers;
        this.fixtures = fixtures;
    }

    @GetMapping("/me")
    public ScorerHome me(@AuthenticationPrincipal ScorerUser scorer) {
        UUID tid = scorer.tournamentId();
        return new ScorerHome(tid, scorers.tournamentName(tid), scorer.username(), scorers.viewerCode(tid));
    }

    @GetMapping("/fixtures")
    public List<MatchView> fixtures(@AuthenticationPrincipal ScorerUser scorer) {
        return fixtures.listForTournament(scorer.tournamentId());
    }
}
