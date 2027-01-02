package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.CaptainDrawService.ManualEntry;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.viewer.ViewerService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class CaptainDrawServiceRegisterAllTest {

    private static ApplicantRow approved(UUID tid, UUID id, String name, String status, String role) {
        return new ApplicantRow(id, tid, name, "9999999999", true, false, "SELF", null,
                status, Instant.now(), null, role, Instant.now(), null, null, null, null, null, Instant.now(), 0, null);
    }

    @Test
    void registerAll_coversValidationAndHappyPath() {
        UUID tid = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID key = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID c1 = UUID.randomUUID();
        UUID c2 = UUID.randomUUID();
        SessionUser user = new SessionUser(ownerId, "org", false, 1);

        TournamentService tournaments = mock(TournamentService.class);
        CaptainDrawRepository draws = mock(CaptainDrawRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        ApplicantRepository applicants = mock(ApplicantRepository.class);
        SquadMemberRepository members = mock(SquadMemberRepository.class);
        SquadService squads = mock(SquadService.class);
        Audit audit = mock(Audit.class);
        CaptainDrawInviteRepository invites = mock(CaptainDrawInviteRepository.class);
        TournamentRepository tournamentRows = mock(TournamentRepository.class);
        ViewerService viewer = mock(ViewerService.class);
        TournamentOwnerRepository owners = mock(TournamentOwnerRepository.class);

        CaptainDrawService svc = new CaptainDrawService(tournaments, draws, teams, applicants, members, squads,
                audit, invites, tournamentRows, viewer, owners);

        TournamentRow open = new TournamentRow(tid, ownerId, "Cup", "SETUP", "CODE", 1, "TOK",
                null, null, null, null, null, Instant.now(), 1);
        TournamentRow started = new TournamentRow(tid, ownerId, "Cup", "AUCTION", "CODE", 1, "TOK",
                Instant.now(), null, null, null, null, Instant.now(), 1);
        CaptainDraw idle = new CaptainDraw(1, CaptainDraw.Stage.SETUP, false,
                List.of(), List.of(), List.of(), null, List.of());

        when(tournaments.ownedForUpdate(user, tid)).thenReturn(open);
        when(draws.latest(tid)).thenReturn(idle);
        when(draws.recorded(tid, key)).thenReturn(false);
        when(teams.list(tid)).thenReturn(List.of(
                new TeamRow(t1, tid, 1, "Kings", "KNG", 0, null, null),
                new TeamRow(t2, tid, 2, "Titans", "TTN", 0, null, null)));
        when(members.listByTournament(tid)).thenReturn(List.of());

        // idempotency replay
        when(draws.recorded(tid, key)).thenReturn(true);
        assertThat(svc.registerAll(user, tid, key, 99, null)).isSameAs(idle);
        when(draws.recorded(tid, key)).thenReturn(false);

        // auction started
        when(tournaments.ownedForUpdate(user, tid)).thenReturn(started);
        assertThatThrownBy(() -> svc.registerAll(user, tid, key, 1, List.of()))
                .isInstanceOf(ApiException.class).hasMessageContaining("already started");
        when(tournaments.ownedForUpdate(user, tid)).thenReturn(open);

        // version mismatch
        assertThatThrownBy(() -> svc.registerAll(user, tid, key, 2, List.of()))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).status()).isEqualTo(HttpStatus.PRECONDITION_FAILED);

        // draw active
        CaptainDraw activeDraw = new CaptainDraw(1, CaptainDraw.Stage.OWNER, false,
                List.of("A"), List.of(t1), List.of(c1), null, List.of());
        when(draws.latest(tid)).thenReturn(activeDraw);
        assertThatThrownBy(() -> svc.registerAll(user, tid, key, 1, List.of()))
                .isInstanceOf(ApiException.class).hasMessageContaining("Close or finish");
        when(draws.latest(tid)).thenReturn(idle);

        // wrong entry count / null
        assertThatThrownBy(() -> svc.registerAll(user, tid, key, 1, null))
                .isInstanceOf(ApiException.class).hasMessageContaining("all 2 available teams");
        assertThatThrownBy(() -> svc.registerAll(user, tid, key, 1, List.of(new ManualEntry("O1", t1, c1))))
                .isInstanceOf(ApiException.class).hasMessageContaining("all 2 available teams");

        // blank owner / missing team / missing captain
        assertThatThrownBy(() -> svc.registerAll(user, tid, key, 1,
                List.of(new ManualEntry("  ", t1, c1), new ManualEntry("O2", t2, c2))))
                .isInstanceOf(ApiException.class).hasMessageContaining("owner name");
        assertThatThrownBy(() -> svc.registerAll(user, tid, key, 1,
                List.of(new ManualEntry("O1", null, c1), new ManualEntry("O2", t2, c2))))
                .isInstanceOf(ApiException.class).hasMessageContaining("owner name");

        // duplicate owners (stub c1 as valid so loop reaches row 2)
        when(applicants.find(tid, c1)).thenReturn(Optional.of(approved(tid, c1, "C1", "APPROVED", "BATSMAN")));
        assertThatThrownBy(() -> svc.registerAll(user, tid, key, 1,
                List.of(new ManualEntry("Same", t1, c1), new ManualEntry("same", t2, c2))))
                .isInstanceOf(ApiException.class).hasMessageContaining("unique");

        // duplicate teams
        assertThatThrownBy(() -> svc.registerAll(user, tid, key, 1,
                List.of(new ManualEntry("O1", t1, c1), new ManualEntry("O2", t1, c2))))
                .isInstanceOf(ApiException.class).hasMessageContaining("exactly once");

        // duplicate captains
        assertThatThrownBy(() -> svc.registerAll(user, tid, key, 1,
                List.of(new ManualEntry("O1", t1, c1), new ManualEntry("O2", t2, c1))))
                .isInstanceOf(ApiException.class).hasMessageContaining("only once");

        // captain not found
        when(applicants.find(tid, c1)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.registerAll(user, tid, key, 1,
                List.of(new ManualEntry("O1", t1, c1), new ManualEntry("O2", t2, c2))))
                .isInstanceOf(ApiException.class).hasMessageContaining("not found");

        // captain not approved
        when(applicants.find(tid, c1)).thenReturn(Optional.of(approved(tid, c1, "C1", "SUBMITTED", null)));
        assertThatThrownBy(() -> svc.registerAll(user, tid, key, 1,
                List.of(new ManualEntry("O1", t1, c1), new ManualEntry("O2", t2, c2))))
                .isInstanceOf(ApiException.class).hasMessageContaining("approved players");

        // captain already in active squad
        MemberRow existing = new MemberRow(UUID.randomUUID(), tid, UUID.randomUUID(), c1, "BATSMAN", 0, "CAPTAIN", null, null, "ACTIVE", Instant.now(), null, null, null);
        when(applicants.find(tid, c1)).thenReturn(Optional.of(approved(tid, c1, "C1", "APPROVED", "BATSMAN")));
        when(members.listByTournament(tid)).thenReturn(List.of(existing));
        assertThatThrownBy(() -> svc.registerAll(user, tid, key, 1,
                List.of(new ManualEntry("O1", t1, c1), new ManualEntry("O2", t2, c2))))
                .isInstanceOf(ApiException.class).hasMessageContaining("approved players");

        // happy path
        org.mockito.Mockito.clearInvocations(squads);
        when(members.listByTournament(tid)).thenReturn(List.of());
        when(applicants.find(tid, c2)).thenReturn(Optional.of(approved(tid, c2, "C2", "APPROVED", "BOWLER")));
        CaptainDraw result = svc.registerAll(user, tid, key, 1,
                List.of(new ManualEntry("O1", t1, c1), new ManualEntry("O2", t2, c2)));
        assertThat(result.stage()).isEqualTo(CaptainDraw.Stage.COMPLETE);
        assertThat(result.saved()).hasSize(2);
        verify(squads).commitCaptain(user, tid, t1, c1);
        verify(squads).commitCaptain(user, tid, t2, c2);
        verify(draws).append(eq(tid), eq(key), any(CaptainDraw.class));
    }

    @Test
    void publicView_andDelegatedInvite_coverPhotoAndErrorBranches() {
        UUID tid = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID c1 = UUID.randomUUID();
        UUID c2 = UUID.randomUUID();
        UUID token = UUID.randomUUID();
        UUID key = UUID.randomUUID();
        SessionUser user = new SessionUser(ownerId, "org", false, 1);

        TournamentService tournaments = mock(TournamentService.class);
        CaptainDrawRepository draws = mock(CaptainDrawRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        ApplicantRepository applicants = mock(ApplicantRepository.class);
        SquadMemberRepository members = mock(SquadMemberRepository.class);
        SquadService squads = mock(SquadService.class);
        Audit audit = mock(Audit.class);
        CaptainDrawInviteRepository invites = mock(CaptainDrawInviteRepository.class);
        TournamentRepository tournamentRows = mock(TournamentRepository.class);
        ViewerService viewer = mock(ViewerService.class);
        TournamentOwnerRepository owners = mock(TournamentOwnerRepository.class);

        CaptainDrawService svc = new CaptainDrawService(tournaments, draws, teams, applicants, members, squads,
                audit, invites, tournamentRows, viewer, owners);

        String sha = "12345678901234567890";
        TeamRow teamWithLogo = new TeamRow(t1, tid, 1, "Kings", "KNG", 0, UUID.randomUUID(), sha);
        ApplicantRow approvedWithPhoto = new ApplicantRow(c1, tid, "Cap1", "9999999991", true, false, "SELF",
                UUID.randomUUID(), "APPROVED", Instant.now(), null, "BATSMAN", Instant.now(), null, null, null, null, null, Instant.now(), 0, null);
        ApplicantRow pendingNoPhoto = new ApplicantRow(c2, tid, "Cap2", "9999999992", true, false, "SELF",
                null, "SUBMITTED", null, null, null, null, null, null, null, null, null, Instant.now(), 0, null);
        var ownerWithPhoto = new TournamentOwnerRepository.OwnerRow(UUID.randomUUID(), tid, "Owner One",
                UUID.randomUUID(), sha, Instant.now());

        when(viewer.resolve("CODE")).thenReturn(new ViewerService.Resolved(tid, "Cup"));
        when(teams.list(tid)).thenReturn(List.of(teamWithLogo));
        when(applicants.list(tid, null)).thenReturn(List.of(approvedWithPhoto, pendingNoPhoto));
        when(owners.list(tid)).thenReturn(List.of(ownerWithPhoto));

        // publicView with full photos + partial null pick
        var current = new CaptainDraw.Pick("Owner One", t1, c1);
        var savedNulls = new CaptainDraw.Pick(null, null, null);
        var savedPending = new CaptainDraw.Pick("Unknown", t1, c2);
        when(draws.latest(tid)).thenReturn(new CaptainDraw(3, CaptainDraw.Stage.TEAM, false,
                List.of(), List.of(t1), List.of(c1), current, List.of(savedNulls, savedPending)));
        var pub = svc.publicView("CODE");
        assertThat(pub.current().ownerPhotoUrl()).contains("/owners/" + ownerWithPhoto.id() + "/photo");
        assertThat(pub.current().logoUrl()).contains("/teams/1/logo");
        assertThat(pub.current().captainPhotoUrl()).contains("/applicants/" + c1 + "/photo");
        assertThat(pub.saved().get(0).teamName()).isNull();
        assertThat(pub.saved().get(1).captainPhotoUrl()).isNull();

        // invite / ownerStep / pick error branches
        TournamentRow open = new TournamentRow(tid, ownerId, "Cup", "SETUP", "CODE", 1, "TOK",
                null, null, null, null, null, Instant.now(), 1);
        when(tournaments.ownedForUpdate(user, tid)).thenReturn(open);
        when(invites.activeVersion(tid, token)).thenReturn(Optional.of(99));
        assertThatThrownBy(() -> svc.ownerStep(tid, token)).isInstanceOf(ApiException.class);
        when(invites.activeVersion(tid, token)).thenReturn(Optional.of(3));
        assertThat(svc.ownerStep(tid, token).owner()).isEqualTo("Owner One");

        when(invites.issue(tid, 3, key)).thenReturn(token);
        assertThat(svc.invite(user, tid, 3, key).token()).isEqualTo(token);
        assertThatThrownBy(() -> svc.invite(user, tid, 99, key)).isInstanceOf(ApiException.class);

        when(tournamentRows.findAnyForUpdate(tid)).thenReturn(Optional.of(open));
        when(invites.consume(tid, token, 3)).thenReturn(false);
        assertThatThrownBy(() -> svc.pick(tid, token, 3, key)).isInstanceOf(ApiException.class);
        when(invites.consume(tid, token, 3)).thenReturn(true);
        svc.pick(tid, token, 3, key);
        verify(draws).append(eq(tid), eq(key), any(CaptainDraw.class));
    }
}
