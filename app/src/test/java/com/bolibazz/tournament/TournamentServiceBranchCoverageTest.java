package com.bolibazz.tournament;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentDtos.CreateTournamentRequest;
import com.bolibazz.tournament.TournamentDtos.TeamUpdateRequest;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.ViewerStreamHub;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TournamentServiceBranchCoverageTest {

    @Test
    void tournamentService_coversCreatePreviewSaveRulesAndUpdateTeamBranches() {
        TournamentRepository tournaments = mock(TournamentRepository.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        IdempotencyRepository idempotency = mock(IdempotencyRepository.class);
        PriceGroupRepository priceGroups = mock(PriceGroupRepository.class);
        ImageRepository images = mock(ImageRepository.class);
        TemplateRepository templates = mock(TemplateRepository.class);
        ScorerRepository scorers = mock(ScorerRepository.class);
        Snapshots snapshots = mock(Snapshots.class);
        Audit audit = mock(Audit.class);
        ViewerStreamHub streamHub = mock(ViewerStreamHub.class);

        TournamentService svc = new TournamentService(tournaments, rulesRepo, teams, idempotency,
                priceGroups, images, templates, scorers, snapshots, audit, streamHub, "http://localhost:8080");

        UUID tid = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        SessionUser user = new SessionUser(ownerId, "org", false, 0);
        SessionUser admin = new SessionUser(UUID.randomUUID(), "admin", true, 0);
        TournamentRow active = new TournamentRow(tid, ownerId, "Cup", "V1", "R1", 0, "ACTIVE", null, null, null, null, null, null, 0);

        assertThatThrownBy(() -> svc.owned(admin, tid)).isInstanceOf(ApiException.class);
        when(tournaments.findOwned(tid, ownerId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.owned(user, tid)).isInstanceOf(ApiException.class);

        when(idempotency.claim(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(true);
        when(tournaments.nameTaken(ownerId, "Cup", null)).thenReturn(true);
        assertThatThrownBy(() -> svc.create(user, new CreateTournamentRequest("Cup", null, null), UUID.randomUUID()))
                .isInstanceOf(ApiException.class);
        when(tournaments.nameTaken(ownerId, "Cup", null)).thenReturn(false);
        assertThatThrownBy(() -> svc.create(user, new CreateTournamentRequest("Cup", new TournamentDtos.Source("TOURNAMENT", null), null), UUID.randomUUID()))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.list(user, "INVALID")).isInstanceOf(ApiException.class);

        when(tournaments.findOwned(tid, ownerId)).thenReturn(Optional.of(active));
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));
        when(priceGroups.list(tid)).thenReturn(List.of());
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        List<TeamRow> sixTeams = List.of(
                new TeamRow(t1, tid, 1, "Team 1", "T1", 0, null, null),
                new TeamRow(t2, tid, 2, "Team 2", "T2", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 3, "Team 3", "T3", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 4, "Team 4", "T4", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 5, "Custom 5", "C5", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 6, "Team 6", "T6", 0, null, null)
        );
        when(teams.list(tid)).thenReturn(sixTeams);
        var preview = svc.preview(user, tid, Rules.defaults().withTeamCount(4));
        assertThat(preview.warnings()).isNotEmpty();

        when(tournaments.findOwnedForUpdate(tid, ownerId)).thenReturn(Optional.of(active));
        assertThatThrownBy(() -> svc.saveRules(user, tid, Rules.defaults(), 99, false))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.saveRules(user, tid, Rules.defaults().withTeamCount(1), 0, false))
                .isInstanceOf(ApiException.class);

        TournamentRow started = new TournamentRow(tid, ownerId, "Cup", "V1", "R1", 0, "ACTIVE", Instant.now(), null, null, null, null, null, 0);
        when(tournaments.findOwnedForUpdate(tid, ownerId)).thenReturn(Optional.of(started));
        assertThatThrownBy(() -> svc.saveRules(user, tid, Rules.defaults().withTeamCount(8), 0, false))
                .isInstanceOf(ApiException.class);

        when(tournaments.findOwnedForUpdate(tid, ownerId)).thenReturn(Optional.of(active));
        assertThatThrownBy(() -> svc.saveRules(user, tid, Rules.defaults().withTeamCount(4), 0, false))
                .isInstanceOf(ApiException.class);

        when(rulesRepo.update(tid, Rules.defaults().withTeamCount(4), 0)).thenReturn(true);
        svc.saveRules(user, tid, Rules.defaults().withTeamCount(4), 0, true);
        verify(teams).deleteAbove(tid, 4);

        assertThatThrownBy(() -> svc.updateTeam(user, tid, UUID.randomUUID(), new TeamUpdateRequest("X", "XX"), 0))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.updateTeam(user, tid, t1, new TeamUpdateRequest("X", "XX"), 99))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.updateTeam(user, tid, t1, null, 0))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.updateTeam(user, tid, t1, new TeamUpdateRequest("Team 2", "T2"), 0))
                .isInstanceOf(ApiException.class);
        when(teams.rename(tid, t1, "Kings", "KNG", 0)).thenReturn(false);
        assertThatThrownBy(() -> svc.updateTeam(user, tid, t1, new TeamUpdateRequest("Kings", "KNG"), 0))
                .isInstanceOf(ApiException.class);
    }
}
