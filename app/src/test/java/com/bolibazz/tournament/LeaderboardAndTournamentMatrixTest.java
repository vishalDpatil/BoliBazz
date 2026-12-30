package com.bolibazz.tournament;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.scoring.rules.Ball;
import com.bolibazz.scoring.rules.Control;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.standings.rules.LeaderboardCalculator;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchBallInput;
import com.bolibazz.standings.rules.LeaderboardCalculator.MvpConfig;
import com.bolibazz.standings.rules.LeaderboardCalculator.PlayerIdentity;
import com.bolibazz.tournament.RulesRepository.Versioned;
import com.bolibazz.tournament.ScorerRepository.ScorerRow;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentDtos.CreateTournamentRequest;
import com.bolibazz.tournament.TournamentDtos.Source;
import com.bolibazz.tournament.TournamentDtos.TeamUpdateRequest;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.ViewerStreamHub;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LeaderboardAndTournamentMatrixTest {

    @Test
    void leaderboardCalculator_coversMvpTieBreakerAndMissingPlayerMapEntries() {
        UUID t1 = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        UUID unknown = UUID.randomUUID();
        Map<UUID, PlayerIdentity> players = Map.of(
                p1, new PlayerIdentity(p1, "P1", t1, "T1"),
                p2, new PlayerIdentity(p2, "P2", t1, "T1"),
                p3, new PlayerIdentity(p3, "P3", t1, "T1"));

        // p1 scores 12 runs (12 MVP), p2 scores 12 runs (12 MVP, same runs), p3 scores 4 runs + 1 dot? Wait: p3 bowls 12 dots (12 MVP, 0 runs)
        List<Ball> balls = List.of(
                new Ball(UUID.randomUUID(), "1", 1, 1, 1, b1, p1, p2, Control.FOUR, 4, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 2, 2, b1, p1, p2, Control.FOUR, 4, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 3, 3, b1, p1, p2, Control.FOUR, 4, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 4, 4, p3, p2, p1, Control.FOUR, 4, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 5, 5, p3, p2, p1, Control.FOUR, 4, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 1, 6, 6, p3, p2, p1, Control.FOUR, 4, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 2, 1, 7, p3, unknown, null, Control.DOT, 0, 0, true, false, null, null, false, false),
                new Ball(UUID.randomUUID(), "1", 2, 2, 8, p3, null, unknown, Control.WICKET, 0, 0, true, false, null, null, false, false));

        var cards = LeaderboardCalculator.matchCards(balls, players, MvpConfig.defaults(), true);
        assertThat(cards.topPerformer()).isNotNull();
        var lb = LeaderboardCalculator.calculate(List.of(
                new MatchBallInput(UUID.randomUUID(), "M1", "LEAGUE", "NORMAL", balls)), players, MvpConfig.defaults());
        assertThat(lb.mvp()).isNotEmpty();
    }

    @Test
    void tournamentService_coversProgressVariantsCreateFromTemplateAndUpdateTeamNulls() {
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
                templates, scorers, snapshots, audit, streamHub, "http://localhost:8080");

        SessionUser user = new SessionUser(UUID.randomUUID(), "org", false, 0);
        UUID tid = UUID.randomUUID();
        UUID ikey = UUID.randomUUID();
        TournamentRow active = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE", null, null, null, null, null, Instant.now(), 0);

        // create from TEMPLATE with teamSpecs + logo
        UUID tmplId = UUID.randomUUID();
        Snapshots.Logo logo = new Snapshots.Logo("image/png", 256, 256, "abc", new byte[]{1, 2, 3});
        Rules d = Rules.defaults();
        Rules twoTeamRules = new Rules(Rules.Format.KNOCKOUT, 2, d.squadSize(), d.playingSide(),
                d.batMin(), d.batMax(), d.bowlMin(), d.bowlMax(), d.arMin(), d.arMax(),
                d.purse(), d.basePrice(), d.minIncrement(), d.topupFeeInr(), d.topupPoints(), d.topupMax(),
                d.oversPerSide(), d.bowlingPatternType(), d.bowlingPattern(), d.lastBatterPlaysAlone(),
                d.soloRunCounting(), d.freeHit(), d.tiePolicy(), d.pointsWin(), d.pointsTie(), d.pointsNoResult(),
                d.pointsLoss(), d.tieBreakers(), d.roundRobin(), Rules.PlayoffFormat.TOP2, d.registrationFeeInr(),
                d.refundBeforeAuction(), d.refundAfterAuctionStart(), d.refundReleasedUnapproved(),
                d.photoRequired(), d.mvpPointsRun(), d.mvpPointsWicket(), d.mvpPointsDot(),
                d.outlookThresholdPct(), true);
        Snapshots.Snapshot snap = new Snapshots.Snapshot(twoTeamRules, List.of(), List.of(
                new Snapshots.TeamSpec(1, "Kings", "KNG", logo),
                new Snapshots.TeamSpec(2, "Titans", "TTN", null)));
        when(idempotency.claim(eq(user.id()), eq(ikey), any())).thenReturn(true);
        when(templates.find(user.id(), tmplId)).thenReturn(Optional.of(
                new TemplateRepository.TemplateRow(tmplId, "MyTmpl", "{}", "[]", "[]", Instant.now(), 0)));
        when(snapshots.fromTemplate("{}", "[]", "[]", true)).thenReturn(snap);
        when(tournaments.findOwned(any(), eq(user.id()))).thenReturn(Optional.of(active));
        when(rules.find(any())).thenReturn(Optional.of(new Versioned(twoTeamRules, 0)));
        svc.create(user, new CreateTournamentRequest("NewCup", new Source("TEMPLATE", tmplId), true), ikey);

        // list(user, null) & progress variants: 1 default team, 2-4 default teams, all done with active scorer
        when(tournaments.listByOwner(user.id(), null)).thenReturn(List.of(active));
        when(teams.list(tid)).thenReturn(List.of(new TeamRow(UUID.randomUUID(), tid, 1, "Team 1", "TA", 0, null, null)));
        assertThat(svc.list(user, null)).hasSize(1);

        when(teams.list(tid)).thenReturn(List.of(
                new TeamRow(UUID.randomUUID(), tid, 1, "Kings", "KNG", 0, UUID.randomUUID(), null),
                new TeamRow(UUID.randomUUID(), tid, 2, "Titans", "TTN", 0, null, null)));
        when(scorers.find(tid)).thenReturn(Optional.of(new ScorerRow(UUID.randomUUID(), tid, "sc", "h", false, "ACTIVE", 0)));
        assertThat(svc.list(user, "  ").get(0).nextStep().label()).contains("Open registration");

        // updateTeam null body & stale rename
        UUID team1 = UUID.randomUUID();
        TeamRow tr1 = new TeamRow(team1, tid, 1, "Kings", "KNG", 0, null, null);
        when(tournaments.findOwnedForUpdate(tid, user.id())).thenReturn(Optional.of(active));
        when(teams.list(tid)).thenReturn(List.of(tr1));
        assertThatThrownBy(() -> svc.updateTeam(user, tid, team1, null, 0)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.updateTeam(user, tid, team1, new TeamUpdateRequest(null, null), 0))
                .isInstanceOf(ApiException.class);
        when(teams.rename(tid, team1, "Royals", "RYL", 0)).thenReturn(false);
        assertThatThrownBy(() -> svc.updateTeam(user, tid, team1, new TeamUpdateRequest("Royals", "RYL"), 0))
                .isInstanceOf(ApiException.class);
    }
}
