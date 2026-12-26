package com.bolibazz.fixtures;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.fixtures.MatchRepository.MatchRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TournamentService;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FixtureServiceBranchUnitTest {

    private static MatchRow match(UUID id, UUID tid, String stage, Integer rrRound, String slot,
                                  UUID home, UUID away, String homePh, String awayPh, String status,
                                  UUID winner, int order) {
        return new MatchRow(id, tid, stage, rrRound, null, slot, home, away, homePh, awayPh, false,
                null, null, null, status, winner, null, null, null, 0, order, false, null);
    }

    @Test
    void fixtureService_coversAdvanceWinnerReplaceWinnerAndFillPlaceholder() {
        TournamentService tournamentService = mock(TournamentService.class);
        RulesRepository rulesRepo = mock(RulesRepository.class);
        TeamRepository teams = mock(TeamRepository.class);
        MatchRepository matches = mock(MatchRepository.class);
        MatchLineupRepository lineups = mock(MatchLineupRepository.class);
        Audit audit = mock(Audit.class);

        FixtureService svc = new FixtureService(tournamentService, rulesRepo, teams, matches, lineups, audit);

        UUID tid = UUID.randomUUID();
        UUID mid = UUID.randomUUID();
        UUID nextId = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID t3 = UUID.randomUUID();

        MatchRow league = match(mid, tid, "LEAGUE", 1, null, t1, t2, null, null, "OFFICIAL", null, 1);
        when(matches.find(tid, mid)).thenReturn(Optional.of(league));
        svc.advanceWinner(tid, mid, t1);

        MatchRow sf1 = match(mid, tid, "PLAYOFF", null, "SF1", t1, t2, null, null, "OFFICIAL", t1, 1);
        when(matches.find(tid, mid)).thenReturn(Optional.of(sf1));
        MatchRow finalSame = match(nextId, tid, "PLAYOFF", null, "Final", t1, null, null, "Winner SF2", "SCHEDULED", null, 2);
        when(matches.findByPlaceholder(tid, "Winner SF1")).thenReturn(List.of(finalSame));
        when(matches.findByPlaceholder(tid, "Loser SF1")).thenReturn(List.of());
        svc.advanceWinner(tid, mid, t1);

        MatchRow finalDiff = match(nextId, tid, "PLAYOFF", null, "Final", t3, null, null, "Winner SF2", "SCHEDULED", null, 2);
        when(matches.findByPlaceholder(tid, "Winner SF1")).thenReturn(List.of(finalDiff));
        assertThatThrownBy(() -> svc.advanceWinner(tid, mid, t1)).isInstanceOf(IllegalStateException.class);

        MatchRow nextLive = match(nextId, tid, "PLAYOFF", null, "Final", t1, null, null, "Winner SF2", "LIVE", null, 2);
        when(matches.findByPlaceholder(tid, "Winner SF1")).thenReturn(List.of(nextLive));
        assertThatThrownBy(() -> svc.replaceWinner(tid, mid, t2)).isInstanceOf(ApiException.class);

        MatchRow nextAway = match(nextId, tid, "PLAYOFF", null, "Final", t3, null, null, "Winner SF1", "SCHEDULED", null, 2);
        when(matches.findByPlaceholder(tid, "Winner SF1")).thenReturn(List.of(nextAway));
        svc.replaceWinner(tid, mid, t2);
        verify(matches).writeAwayWinner(tid, nextId, t2);

        when(matches.find(tid, nextId)).thenReturn(Optional.empty());
        svc.fillPlaceholder(tid, nextId, t1);
        when(matches.find(tid, nextId)).thenReturn(Optional.of(nextAway));
        svc.fillPlaceholder(tid, nextId, t1);
        verify(matches).writeAwayWinner(tid, nextId, t1);
    }
}
