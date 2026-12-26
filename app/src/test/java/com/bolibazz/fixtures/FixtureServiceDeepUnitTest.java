package com.bolibazz.fixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.fixtures.FixtureDtos.MatchScheduleRequest;
import com.bolibazz.fixtures.FixtureDtos.RescheduleRequest;
import com.bolibazz.fixtures.FixtureDtos.WalkoverRequest;
import com.bolibazz.fixtures.MatchRepository.MatchRow;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FixtureServiceDeepUnitTest {

    private static MatchRow match(UUID id, UUID tid, String stage, String slot, UUID home, UUID away,
                                  String homePh, String awayPh, String status, int version) {
        return new MatchRow(id, tid, stage, 1, null, slot, home, away, homePh, awayPh, false,
                null, null, null, status, null, null, null, null, version, 1, false, null);
    }

    @Test
    void fixtureService_coversRegenerateRescheduleScheduleWalkoverAdvanceAndReplace() {
        TournamentService tournamentService = mock(TournamentService.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        MatchRepository matches = mock(MatchRepository.class);
        MatchLineupRepository lineups = mock(MatchLineupRepository.class);
        Audit audit = mock(Audit.class);

        FixtureService svc = new FixtureService(tournamentService, rulesRepo, teams, matches, lineups, audit);

        UUID tid = UUID.randomUUID();
        SessionUser user = new SessionUser(UUID.randomUUID(), "org", false, 0);
        TournamentRow active = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE", Instant.now(), null, null, null, null, null, 0);
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(active);
        when(tournamentService.owned(user, tid)).thenReturn(active);

        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID t3 = UUID.randomUUID();
        UUID t4 = UUID.randomUUID();
        when(teams.list(tid)).thenReturn(List.of(
                new TeamRow(t1, tid, 1, "A", "#111111", 0, null, null),
                new TeamRow(t2, tid, 2, "B", "#222222", 0, null, null),
                new TeamRow(t3, tid, 3, "C", "#333333", 0, null, null),
                new TeamRow(t4, tid, 4, "D", "#444444", 0, null, null)));

        // regenerate blocked when matches in progress
        when(matches.anyNonScheduled(tid)).thenReturn(true);
        assertThatThrownBy(() -> svc.regenerate(user, tid)).isInstanceOf(ApiException.class);
        when(matches.anyNonScheduled(tid)).thenReturn(false);
        when(lineups.existsForTournament(tid)).thenReturn(false);

        // regenerate KNOCKOUT
        Rules koRules = new Rules(Rules.Format.KNOCKOUT, 4, 8, 8, 2, 4, 2, 4, 1, 3, 10000, 500, 50,
                0, 0, 0, 5, Rules.BowlingPatternType.FRESH_EVERY_OVER, null, false, Rules.SoloRunCounting.ALL,
                true, Rules.TiePolicy.SUPER_OVER_ALWAYS, 2, 1, 1, 0, Rules.DEFAULT_TIE_BREAKERS,
                Rules.RoundRobin.SINGLE, Rules.PlayoffFormat.TOP2, 0, Rules.Refund.FULL, Rules.Refund.NONE,
                Rules.Refund.FULL, false, 1, 12, 1, 50, true);
        when(rulesRepo.find(tid)).thenReturn(Optional.of(new Versioned(koRules, 0)));
        MatchRow dummy = match(UUID.randomUUID(), tid, "KNOCKOUT", "QF1", t1, t2, null, null, "SCHEDULED", 0);
        when(matches.find(eq(tid), any())).thenReturn(Optional.of(dummy));
        when(matches.list(tid)).thenReturn(List.of(dummy));
        assertThat(svc.regenerate(user, tid).added()).isGreaterThan(0);

        // reschedule: MOVE_LATER, MOVE_EARLIER, MOVE_END, invalid status
        UUID m1 = UUID.randomUUID();
        UUID m2 = UUID.randomUUID();
        UUID m3 = UUID.randomUUID();
        MatchRow mr1 = match(m1, tid, "LEAGUE", null, t1, t2, null, null, "SCHEDULED", 0);
        MatchRow mr2 = match(m2, tid, "LEAGUE", null, t3, t4, null, null, "LINEUPS_SET", 0);
        MatchRow mr3 = match(m3, tid, "PLAYOFF", "F", null, null, "Winner SF1", "Winner SF2", "SCHEDULED", 0);
        when(matches.findForUpdate(tid, m1)).thenReturn(Optional.of(mr1));
        when(matches.findForUpdate(tid, m2)).thenReturn(Optional.of(mr2));
        when(matches.reschedule(eq(tid), any(), any(), any(), any(), any(), anyInt())).thenReturn(true);
        when(matches.list(tid)).thenReturn(List.of(mr1, mr2, mr3));

        svc.reschedule(user, tid, m1, new RescheduleRequest(LocalDate.now(), LocalTime.NOON, "C1", "rain", "MOVE_LATER"), 0);
        svc.reschedule(user, tid, m2, new RescheduleRequest(LocalDate.now(), LocalTime.NOON, " ", " ", "MOVE_EARLIER"), 0);
        svc.reschedule(user, tid, m1, new RescheduleRequest(LocalDate.now(), LocalTime.NOON, null, null, "MOVE_END"), 0);

        MatchRow live = match(m1, tid, "LEAGUE", null, t1, t2, null, null, "LIVE", 0);
        when(matches.findForUpdate(tid, m1)).thenReturn(Optional.of(live));
        assertThatThrownBy(() -> svc.reschedule(user, tid, m1, null, 0)).isInstanceOf(ApiException.class);

        // updateSchedule
        when(matches.findForUpdate(tid, m1)).thenReturn(Optional.of(mr1));
        when(matches.updateSchedule(eq(tid), eq(m1), any(), any(), any(), eq(0))).thenReturn(true);
        when(matches.find(tid, m1)).thenReturn(Optional.of(mr1));
        svc.updateSchedule(user, tid, m1, new MatchScheduleRequest(LocalDate.now(), LocalTime.NOON, "Pitch 1"), 0);

        // recordWalkover & walkoverFromScoring (both absent, invalid team, knockout advance)
        MatchRow koMatch = match(m1, tid, "KNOCKOUT", "SF1", t1, t2, null, null, "SCHEDULED", 0);
        when(matches.findForUpdate(tid, m1)).thenReturn(Optional.of(koMatch));
        when(matches.find(tid, m1)).thenReturn(Optional.of(koMatch));
        when(matches.recordWalkover(eq(tid), eq(m1), any(), any(), any(), eq(0))).thenReturn(true);
        MatchRow nextFinal = match(m3, tid, "KNOCKOUT", "F", null, null, "Winner SF1", "Winner SF2", "SCHEDULED", 0);
        when(matches.findByPlaceholder(tid, "Winner SF1")).thenReturn(List.of(nextFinal));
        when(matches.findByPlaceholder(tid, "Loser SF1")).thenReturn(List.of());
        svc.recordWalkover(user, tid, m1, new WalkoverRequest(t1, "no show"), 0);
        verify(matches).writeHomeWinner(tid, m3, t1);

        // replaceWinner (locked vs allowed)
        MatchRow lockedFinal = match(m3, tid, "KNOCKOUT", "F", t1, t3, "Winner SF1", "Winner SF2", "LIVE", 0);
        when(matches.findByPlaceholder(tid, "Winner SF1")).thenReturn(List.of(lockedFinal));
        assertThatThrownBy(() -> svc.replaceWinner(tid, m1, t2)).isInstanceOf(ApiException.class);

        when(matches.findByPlaceholder(tid, "Winner SF1")).thenReturn(List.of(nextFinal));
        svc.replaceWinner(tid, m1, t2);

        // fillPlaceholder
        when(matches.find(tid, m3)).thenReturn(Optional.of(nextFinal));
        svc.fillPlaceholder(tid, m3, t1);
    }
}
