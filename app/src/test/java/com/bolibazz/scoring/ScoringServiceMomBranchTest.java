package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.standings.StandingsService;
import com.bolibazz.tournament.IdempotencyRepository;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.viewer.TournamentEventService;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ScoringServiceMomBranchTest {

    private static ScoringMatchRow match(UUID tid, UUID mid, UUID t1, UUID t2, String status, int ver) {
        return new ScoringMatchRow(mid, tid, "LEAGUE", null, t1, t2, status, null, null, t1, "BAT",
                "1", false, null, null, null, ver, null, null, null, null);
    }

    @Test
    void setManOfTheMatch_coversAllBranches() {
        ScoringMatchRepository matches = mock(ScoringMatchRepository.class);
        SquadMemberRepository squadMembers = mock(SquadMemberRepository.class);
        Audit audit = mock(Audit.class);
        TournamentEventService events = mock(TournamentEventService.class);

        ScoringService svc = new ScoringService(matches, mock(DeliveryRepository.class),
                mock(CorrectionRequestRepository.class), mock(IdempotencyRepository.class),
                mock(FixtureService.class), mock(StandingsService.class), squadMembers,
                mock(RulesRepository.class), mock(MatchLineupRepository.class), audit, events);

        UUID tid = UUID.randomUUID();
        UUID mid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID t3 = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();

        // match not found
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.setManOfTheMatch(tid, mid, 1, p1, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);

        // live match -> MOM_NOT_ALLOWED
        ScoringMatchRow live = match(tid, mid, t1, t2, "LIVE", 1);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(live));
        assertThatThrownBy(() -> svc.setManOfTheMatch(tid, mid, 1, p1, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class).hasMessageContaining("awaiting confirmation");

        // official match, player not found
        ScoringMatchRow official = match(tid, mid, t1, t2, "OFFICIAL", 1);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(official));
        when(squadMembers.find(tid, p1)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.setManOfTheMatch(tid, mid, 1, p1, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class).hasMessageContaining("not found");

        // player from third team -> INVALID_MOM_PLAYER
        MemberRow outsider = new MemberRow(p1, tid, t3, UUID.randomUUID(), "BATSMAN", 0, "BID", 1, null, "ACTIVE", Instant.now(), null, null, null);
        when(squadMembers.find(tid, p1)).thenReturn(Optional.of(outsider));
        assertThatThrownBy(() -> svc.setManOfTheMatch(tid, mid, 1, p1, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class).hasMessageContaining("two teams");

        // stale version on update
        MemberRow home = new MemberRow(p1, tid, t1, UUID.randomUUID(), "BATSMAN", 0, "BID", 1, null, "ACTIVE", Instant.now(), null, null, null);
        when(squadMembers.find(tid, p1)).thenReturn(Optional.of(home));
        when(matches.setManOfTheMatch(tid, mid, p1, 1)).thenReturn(false);
        when(matches.find(tid, mid)).thenReturn(Optional.of(official));
        assertThatThrownBy(() -> svc.setManOfTheMatch(tid, mid, 1, p1, Audit.Actor.ORGANIZER, actorId))
                .isInstanceOf(ApiException.class);

        // happy path: set player from home team
        when(matches.setManOfTheMatch(tid, mid, p1, 1)).thenReturn(true);
        assertThat(svc.setManOfTheMatch(tid, mid, 1, p1, Audit.Actor.ORGANIZER, actorId)).isNotNull();

        // happy path: set player from away team while AWAITING_CONFIRMATION
        ScoringMatchRow awaiting = match(tid, mid, t1, t2, "AWAITING_CONFIRMATION", 2);
        MemberRow away = new MemberRow(p1, tid, t2, UUID.randomUUID(), "BATSMAN", 0, "BID", 1, null, "ACTIVE", Instant.now(), null, null, null);
        when(matches.findForUpdate(tid, mid)).thenReturn(Optional.of(awaiting));
        when(squadMembers.find(tid, p1)).thenReturn(Optional.of(away));
        when(matches.setManOfTheMatch(tid, mid, p1, 2)).thenReturn(true);
        assertThat(svc.setManOfTheMatch(tid, mid, 2, p1, Audit.Actor.ORGANIZER, actorId)).isNotNull();

        // happy path: clear MoM (null)
        when(matches.setManOfTheMatch(eq(tid), eq(mid), any(), eq(2))).thenReturn(true);
        assertThat(svc.setManOfTheMatch(tid, mid, 2, null, Audit.Actor.ORGANIZER, actorId)).isNotNull();
    }
}
