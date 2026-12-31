package com.bolibazz.fixtures;

import com.bolibazz.fixtures.MatchRepository.MatchRow;
import com.bolibazz.fixtures.PublicFixtureDtos.PublicFixturesView;
import com.bolibazz.fixtures.PublicFixtureDtos.PublicManOfTheMatch;
import com.bolibazz.fixtures.PublicFixtureDtos.PublicMatchTeamRef;
import com.bolibazz.fixtures.PublicFixtureDtos.PublicMatchView;
import com.bolibazz.standings.LeaderboardService;
import com.bolibazz.standings.rules.LeaderboardCalculator.TopPerformer;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.viewer.ViewerService;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public fixture list by viewer code (LLD §B.4/B.5): same shape as the organizer view, allow-listed. */
@Service
public class FixtureViewService {

    private final ViewerService viewerService;
    private final TeamRepository teams;
    private final MatchRepository matches;
    private final LeaderboardService leaderboards;

    public FixtureViewService(ViewerService viewerService, TeamRepository teams, MatchRepository matches,
                              LeaderboardService leaderboards) {
        this.viewerService = viewerService;
        this.teams = teams;
        this.matches = matches;
        this.leaderboards = leaderboards;
    }

    @Transactional(readOnly = true)
    public PublicFixturesView fixtures(String code) {
        UUID tid = viewerService.resolve(code).tournamentId();
        Map<UUID, String> teamNames = teams.list(tid).stream().collect(java.util.stream.Collectors.toMap(TeamRow::id, TeamRow::name));
        Map<UUID, TopPerformer> momByMatch = leaderboards.manOfTheMatchByMatch(tid);
        return new PublicFixturesView(matches.list(tid).stream().map(m -> view(m, teamNames, momByMatch.get(m.id()))).toList());
    }

    private PublicMatchView view(MatchRow m, Map<UUID, String> teamNames, TopPerformer mom) {
        Integer round = m.roundRobinRound() != null ? m.roundRobinRound() : m.knockoutRound();
        boolean lineupSet = "LINEUPS_SET".equals(m.status()) || m.lineupLockedAt() != null;
        PublicManOfTheMatch pubMom = mom == null ? null
                : new PublicManOfTheMatch(mom.playerName(), mom.teamName(), mom.mvpPoints(),
                        mom.runs(), mom.wickets(), mom.dots(), mom.manual(), mom.photoUrl());
        return new PublicMatchView(m.id(), m.stage(), round, m.slotLabel(), ref(m.homeTeamId(), teamNames), m.homePlaceholder(),
                ref(m.awayTeamId(), teamNames), m.awayPlaceholder(), m.bye(), m.scheduledDate(), m.scheduledTime(),
                m.court(), m.status(), ref(m.winnerTeamId(), teamNames), m.walkoverReason(), lineupSet,
                m.matchOrder(), m.rescheduled(), m.rescheduleReason(), pubMom);
    }

    private static PublicMatchTeamRef ref(UUID teamId, Map<UUID, String> teamNames) {
        return teamId == null ? null : new PublicMatchTeamRef(teamNames.get(teamId));
    }
}
