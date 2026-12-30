package com.bolibazz.tournament;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentDtos.CreateTournamentRequest;
import com.bolibazz.tournament.TournamentDtos.Source;
import com.bolibazz.tournament.TournamentDtos.TeamUpdateRequest;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.ViewerStreamHub;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TournamentServiceDeepUnitTest {

    @Test
    void tournamentService_coversCreateListUpdateTeamRegenerateAndProgressHelpers() {
        TournamentRepository tournaments = mock(TournamentRepository.class);
        RulesRepository rules = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        IdempotencyRepository idempotency = mock(IdempotencyRepository.class);
        PriceGroupRepository groups = mock(PriceGroupRepository.class);
        ImageRepository images = mock(ImageRepository.class);
        TemplateRepository templates = mock(TemplateRepository.class);
        ScorerRepository scorers = mock(ScorerRepository.class);
        Snapshots snapshots = mock(Snapshots.class);
        Audit audit = mock(Audit.class);
        ViewerStreamHub streamHub = mock(ViewerStreamHub.class);

        TournamentService svc = new TournamentService(tournaments, rules, teams, idempotency, groups, images,
                templates, scorers, snapshots, audit, streamHub, "http://localhost:8080/");

        SessionUser user = new SessionUser(UUID.randomUUID(), "org", false, 0);
        UUID tid = UUID.randomUUID();
        UUID ikey = UUID.randomUUID();

        // create: invalid source, missing source id, idempotency conflict
        when(idempotency.claim(eq(user.id()), eq(ikey), any())).thenReturn(true);
        assertThatThrownBy(() -> svc.create(user, new CreateTournamentRequest("Cup", new Source("BOGUS", null), false), ikey))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.create(user, new CreateTournamentRequest("Cup", new Source("TOURNAMENT", null), false), ikey))
                .isInstanceOf(ApiException.class);
        when(idempotency.claim(eq(user.id()), eq(ikey), any())).thenReturn(false);
        when(idempotency.find(user.id(), ikey)).thenReturn(Optional.of(new IdempotencyRepository.Entry("other", tid)));
        assertThatThrownBy(() -> svc.create(user, new CreateTournamentRequest("Cup", null, false), ikey))
                .isInstanceOf(ApiException.class);

        // create: nameTaken
        when(idempotency.claim(eq(user.id()), eq(ikey), any())).thenReturn(true);
        when(tournaments.nameTaken(user.id(), "Cup", null)).thenReturn(true);
        assertThatThrownBy(() -> svc.create(user, new CreateTournamentRequest("Cup", null, false), ikey))
                .isInstanceOf(ApiException.class);

        // list: invalid status & valid ACTIVE with >4 default team names
        assertThatThrownBy(() -> svc.list(user, "BAD")).isInstanceOf(ApiException.class);
        TournamentRow active = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE", Instant.now(), null, null, null, null, null, 0);
        when(tournaments.listByOwner(user.id(), "ACTIVE")).thenReturn(List.of(active));
        when(rules.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));
        when(teams.list(tid)).thenReturn(List.of(
                new TeamRow(UUID.randomUUID(), tid, 1, "Team 1", "TA", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 2, "Team 2", "TB", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 3, "Team 3", "TC", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 4, "Team 4", "TD", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 5, "Team 5", "TE", 0, null, null)));
        assertThat(svc.list(user, "ACTIVE")).hasSize(1);

        // updateTeam: stale version, invalid name/code, duplicate name/code, success
        UUID team1 = UUID.randomUUID();
        UUID team2 = UUID.randomUUID();
        TeamRow tr1 = new TeamRow(team1, tid, 1, "Kings", "KNG", 0, null, null);
        TeamRow tr2 = new TeamRow(team2, tid, 2, "Titans", "TTN", 0, null, null);
        when(tournaments.findOwnedForUpdate(tid, user.id())).thenReturn(Optional.of(active));
        when(tournaments.findOwned(tid, user.id())).thenReturn(Optional.of(active));
        when(teams.list(tid)).thenReturn(List.of(tr1, tr2));

        assertThatThrownBy(() -> svc.updateTeam(user, tid, team1, new TeamUpdateRequest("A", "AA"), 1))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.updateTeam(user, tid, team1, new TeamUpdateRequest("", "1"), 0))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.updateTeam(user, tid, team1, new TeamUpdateRequest("Titans", "TTN"), 0))
                .isInstanceOf(ApiException.class);
        when(teams.rename(tid, team1, "Royals", "RYL", 0)).thenReturn(true);
        when(teams.find(tid, team1)).thenReturn(Optional.of(new TeamRow(team1, tid, 1, "Royals", "RYL", 1, null, null)));
        assertThat(svc.updateTeam(user, tid, team1, new TeamUpdateRequest("Royals", "ryl"), 0).shortCode()).isEqualTo("RYL");

        // regenerateViewerCode
        svc.regenerateViewerCode(user, tid);
        verify(streamHub).disconnectAll(tid);

        // letters
        assertThat(TournamentService.letters(1)).isEqualTo("A");
        assertThat(TournamentService.letters(26)).isEqualTo("Z");
        assertThat(TournamentService.letters(27)).isEqualTo("AA");
    }
}
