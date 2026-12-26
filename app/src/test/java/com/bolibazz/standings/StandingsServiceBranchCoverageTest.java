package com.bolibazz.standings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.scoring.DeliveryRepository;
import com.bolibazz.scoring.ScoringMatchRepository;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.standings.StandingsDrawRepository.DrawRow;
import com.bolibazz.standings.StandingsDtos.RecordDrawRequest;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.TournamentEventService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class StandingsServiceBranchCoverageTest {

    @Test
    void standingsService_coversSnapshotDrawValidationAndPlayoffFillBranches() {
        ScoringMatchRepository matches = mock(ScoringMatchRepository.class);
        DeliveryRepository deliveries = mock(DeliveryRepository.class);
        MatchLineupRepository lineups = mock(MatchLineupRepository.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        TournamentRepository tournaments = mock(TournamentRepository.class);
        TournamentService tournamentService = mock(TournamentService.class);
        FixtureService fixtures = mock(FixtureService.class);
        StandingsDrawRepository draws = mock(StandingsDrawRepository.class);
        TournamentEventService events = mock(TournamentEventService.class);
        Audit audit = mock(Audit.class);
        JsonMapper json = JsonMapper.builder().build();

        StandingsService svc = new StandingsService(matches, deliveries, lineups, rulesRepo, teams,
                tournaments, tournamentService, fixtures, draws, events, audit, json);

        UUID tid = UUID.randomUUID();
        UUID mid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();

        when(matches.find(tid, mid)).thenReturn(Optional.empty());
        svc.snapshotMatch(tid, mid);
        svc.ensureSnapshotBeforeReopen(tid, mid);
        assertThat(svc.readSnapshot(new ScoringMatchRow(
                mid, tid, "LEAGUE", null, t1, t2, "OFFICIAL", null, null, null, null, null,
                false, null, null, null, 0, null, null, null, null)))
                .isNull();

        Rules rules = Rules.defaults();
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(rules, 0)));
        when(teams.list(tid)).thenReturn(List.of(
                new TeamRow(t1, tid, 1, "Kings", "KNG", 0, UUID.randomUUID(), "abcdef1234567890"),
                new TeamRow(t2, tid, 2, "Titans", "TTN", 0, null, null)));
        when(matches.listOfficialLeague(tid)).thenReturn(List.of());
        when(draws.listByTournament(tid)).thenReturn(List.of());

        var detail = svc.detailedTable(tid, "VCODE");
        assertThat(detail.rows()).hasSize(2);
        assertThat(detail.rows()).anyMatch(r -> r.logoUrl() != null && r.logoUrl().contains("/api/v1/viewer/VCODE/teams/1/logo"));

        SessionUser user = new SessionUser(UUID.randomUUID(), "org", false, 0);
        assertThatThrownBy(() -> svc.recordDraw(user, tid, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordDraw(user, tid, new RecordDrawRequest(null, List.of(), "r"))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordDraw(user, tid, new RecordDrawRequest("k", null, "r"))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordDraw(user, tid, new RecordDrawRequest("k", List.of(), "  "))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordDraw(user, tid, new RecordDrawRequest("0:nonexistent", List.of(t1, t2), "draw")))
                .isInstanceOf(ApiException.class);

        String validKey = detail.unresolvedTiedGroups().get(0).tiedGroupKey();
        assertThatThrownBy(() -> svc.recordDraw(user, tid, new RecordDrawRequest(validKey, List.of(t1), "draw")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.recordDraw(user, tid, new RecordDrawRequest(validKey, List.of(t1, UUID.randomUUID()), "draw")))
                .isInstanceOf(ApiException.class);

        when(draws.listByTournament(tid)).thenReturn(List.of(
                new DrawRow(UUID.randomUUID(), tid, validKey, "[]", "stale-fp", "r", user.id(), Instant.now())));
        when(matches.listByStage(tid, "LEAGUE")).thenReturn(List.of());
        svc.onResultOfficial(tid, null);
        verify(draws).deleteAll(tid);
    }
}
