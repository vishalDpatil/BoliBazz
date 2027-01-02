package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.AuctionRepository.AuctionRow;
import com.bolibazz.auction.PurseEntryRepository.EntryRow;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.identity.PasswordCheck;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.registration.RefundRepository;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.ScorerRepository;
import com.bolibazz.tournament.ScorerRepository.ScorerRow;
import com.bolibazz.tournament.ScorerService;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.TournamentEventService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class SquadAndScorerDeepUnitTest {

    @Test
    void squadService_coversWithdrawCandidatesAndReplaceGuardsAndSuccess() {
        TournamentService tournamentService = mock(TournamentService.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        ApplicantRepository applicants = mock(ApplicantRepository.class);
        RefundRepository refunds = mock(RefundRepository.class);
        AuctionRepository auctions = mock(AuctionRepository.class);
        AuctionEventRepository events = mock(AuctionEventRepository.class);
        SquadMemberRepository squadMembers = mock(SquadMemberRepository.class);
        PurseEntryRepository purseEntries = mock(PurseEntryRepository.class);
        Audit audit = mock(Audit.class);
        TournamentEventService streamEvents = mock(TournamentEventService.class);

        SquadService svc = new SquadService(tournamentService, rulesRepo, teams, applicants, refunds,
                auctions, events, squadMembers, purseEntries, audit, streamEvents,
                mock(com.bolibazz.tournament.IdempotencyRepository.class),
                mock(com.bolibazz.tournament.PriceGroupRepository.class));

        SessionUser user = new SessionUser(UUID.randomUUID(), "org", false, 0);
        UUID tid = UUID.randomUUID();
        UUID team1 = UUID.randomUUID();
        UUID m1 = UUID.randomUUID();
        UUID app1 = UUID.randomUUID();
        UUID app2 = UUID.randomUUID();

        TournamentRow active = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE", Instant.now(), null, null, null, null, null, 0);
        when(tournamentService.owned(user, tid)).thenReturn(active);
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(active);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(Rules.defaults(), 0)));

        // withdrawSold: auction not finished, already withdrawn, negative refund, override without reason, success
        AuctionRow liveAuc = new AuctionRow(tid, "LIVE", 1, List.of("BATSMAN"), null, null, 0, Instant.now(), null, 0);
        when(auctions.findForUpdate(tid)).thenReturn(Optional.of(liveAuc));
        assertThatThrownBy(() -> svc.withdrawSold(user, tid, m1, null, null)).isInstanceOf(ApiException.class);

        AuctionRow finAuc = new AuctionRow(tid, "FINISHED", 2, List.of("BATSMAN"), null, null, 0, Instant.now(), Instant.now(), 0);
        when(auctions.findForUpdate(tid)).thenReturn(Optional.of(finAuc));

        MemberRow withdrawn = new MemberRow(m1, tid, team1, app1, "BATSMAN", 500, "AUCTION", 1, null, "WITHDRAWN", Instant.now(), Instant.now(), "inj", null);
        when(squadMembers.findForUpdate(tid, m1)).thenReturn(Optional.of(withdrawn));
        assertThat(svc.withdrawSold(user, tid, m1, null, null).alreadyRecorded()).isTrue();

        MemberRow activeMem = new MemberRow(m1, tid, team1, app1, "BATSMAN", 500, "AUCTION", 1, null, "ACTIVE", Instant.now(), null, null, null);
        when(squadMembers.findForUpdate(tid, m1)).thenReturn(Optional.of(activeMem));
        when(squadMembers.find(tid, m1)).thenReturn(Optional.of(withdrawn));
        assertThatThrownBy(() -> svc.withdrawSold(user, tid, m1, null, -1)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.withdrawSold(user, tid, m1, " ", 100)).isInstanceOf(ApiException.class);
        assertThat(svc.withdrawSold(user, tid, m1, "hurt", 100).alreadyRecorded()).isFalse();

        // replacementCandidates & replace
        when(squadMembers.find(tid, m1)).thenReturn(Optional.of(activeMem));
        assertThatThrownBy(() -> svc.replacementCandidates(user, tid, m1)).isInstanceOf(ApiException.class);

        when(squadMembers.find(tid, m1)).thenReturn(Optional.of(withdrawn));
        ApplicantRow cand = new ApplicantRow(app2, tid, "Bala", "999", true, true, "SELF", null, "PAYMENT_VERIFIED",
                Instant.now(), user.id(), null, null, null, null, null, null, null, Instant.now(), 0, "L");
        when(applicants.list(tid, List.of("PAYMENT_VERIFIED"))).thenReturn(List.of(cand));
        when(squadMembers.listByTeam(tid, team1)).thenReturn(List.of(
                new MemberRow(UUID.randomUUID(), tid, team1, UUID.randomUUID(), "BATSMAN", 500, "AUCTION", 1, null, "ACTIVE", Instant.now(), null, null, null),
                new MemberRow(UUID.randomUUID(), tid, team1, UUID.randomUUID(), "BATSMAN", 500, "AUCTION", 1, null, "ACTIVE", Instant.now(), null, null, null),
                new MemberRow(UUID.randomUUID(), tid, team1, UUID.randomUUID(), "BATSMAN", 500, "AUCTION", 1, null, "ACTIVE", Instant.now(), null, null, null),
                new MemberRow(UUID.randomUUID(), tid, team1, UUID.randomUUID(), "BATSMAN", 500, "AUCTION", 1, null, "ACTIVE", Instant.now(), null, null, null)));
        assertThat(svc.replacementCandidates(user, tid, m1).get(0).blockedRoles()).isNotEmpty();

        // replace guards & success
        UUID ikey = UUID.randomUUID();
        when(events.existsByIdempotencyKey(tid, ikey)).thenReturn(true);
        when(teams.find(tid, team1)).thenReturn(Optional.of(new TeamRow(team1, tid, 1, "Kings", "#111", 0, null, null)));
        assertThat(svc.replace(user, tid, m1, app2, "BOWLER", ikey).alreadyRecorded()).isTrue();

        when(events.existsByIdempotencyKey(tid, ikey)).thenReturn(false);
        when(squadMembers.alreadyReplaced(tid, m1)).thenReturn(false);
        when(applicants.findForUpdate(tid, app2)).thenReturn(Optional.of(cand));
        when(applicants.approvedCounts(tid)).thenReturn(RoleCounts.ZERO);
        assertThatThrownBy(() -> svc.replace(user, tid, m1, app2, "INVALID", ikey)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.replace(user, tid, m1, app2, "BATSMAN", ikey)).isInstanceOf(ApiException.class);
        svc.replace(user, tid, m1, app2, "BOWLER", ikey);
        verify(purseEntries).insert(any(), eq(tid), eq(team1), eq("REPLACEMENT_CHARGE"), eq(-500), any(), eq(null));
    }

    @Test
    void scorerService_coversCreateSuggestResetActiveAuthAndChangePassword() {
        TournamentService tournamentService = mock(TournamentService.class);
        TournamentRepository tournamentRows = mock(TournamentRepository.class);
        ScorerRepository scorers = mock(ScorerRepository.class);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
        PasswordCheck passwords = mock(PasswordCheck.class);
        Audit audit = mock(Audit.class);

        ScorerService svc = new ScorerService(tournamentService, tournamentRows, scorers, encoder, passwords, audit);

        SessionUser user = new SessionUser(UUID.randomUUID(), "org", false, 0);
        UUID tid = UUID.randomUUID();
        TournamentRow active = new TournamentRow(tid, user.id(), "Mumbai Box Cricket League 2026", "V1", "R1", 0, "ACTIVE", Instant.now(), null, null, null, null, null, 0);
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(active);

        when(scorers.find(tid)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.create(user, tid, "bad!")).isInstanceOf(ApiException.class);
        when(scorers.usernameTaken("custom")).thenReturn(true);
        assertThatThrownBy(() -> svc.create(user, tid, "custom")).isInstanceOf(ApiException.class);
        assertThat(svc.create(user, tid, null).username()).endsWith("-scorer");

        UUID sid = UUID.randomUUID();
        String hash = encoder.encode("OldPass123!");
        ScorerRow disabled = new ScorerRow(sid, tid, "cup-scorer", hash, false, "DISABLED", 0);
        when(scorers.find(tid)).thenReturn(Optional.of(disabled));
        assertThatThrownBy(() -> svc.create(user, tid, "other")).isInstanceOf(ApiException.class);
        svc.resetPassword(user, tid);
        svc.setActive(user, tid, true);

        when(scorers.findByUsername("cup-scorer")).thenReturn(Optional.of(disabled));
        assertThatThrownBy(() -> svc.authenticate("cup-scorer", "OldPass123!", "1.2.3.4")).isInstanceOf(ApiException.class);

        ScorerRow enabled = new ScorerRow(sid, tid, "cup-scorer", hash, false, "ACTIVE", 0);
        when(scorers.findByUsername("cup-scorer")).thenReturn(Optional.of(enabled));
        when(tournamentRows.findName(tid)).thenReturn(Optional.of("Cup"));
        assertThat(svc.authenticate("cup-scorer", "OldPass123!", "1.2.3.4").tournamentName()).isEqualTo("Cup");

        when(scorers.findById(sid)).thenReturn(Optional.of(enabled));
        assertThatThrownBy(() -> svc.changePassword(sid, "wrong", "NewPass123!")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.changePassword(sid, "OldPass123!", "OldPass123!")).isInstanceOf(ApiException.class);
        svc.changePassword(sid, "OldPass123!", "NewPass123!");
        verify(scorers).setPassword(eq(sid), any(), eq(false));
    }
}
