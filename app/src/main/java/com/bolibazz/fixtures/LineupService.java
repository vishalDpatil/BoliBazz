package com.bolibazz.fixtures;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.fixtures.FixtureDtos.EligiblePlayerView;
import com.bolibazz.fixtures.FixtureDtos.LineupSubmitResult;
import com.bolibazz.fixtures.MatchLineupRepository.LineupRow;
import com.bolibazz.fixtures.MatchRepository.MatchRow;
import com.bolibazz.fixtures.rules.BowlingPatternChecker;
import com.bolibazz.fixtures.rules.LineupHeadcountChecker;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lineup selection, headcount and bowling-pattern feasibility (LLD §B.4, BR-MAT-01/05/05a, BR-WDR-05/07). */
@Service
public class LineupService {

    private final TournamentService tournamentService;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final MatchRepository matches;
    private final MatchLineupRepository lineups;
    private final SquadMemberRepository squadMembers;
    private final ApplicantRepository applicants;
    private final FixtureService fixtureService;
    private final Audit audit;

    public LineupService(TournamentService tournamentService, RulesRepository rulesRepo, TeamRepository teams,
                         MatchRepository matches, MatchLineupRepository lineups, SquadMemberRepository squadMembers,
                         ApplicantRepository applicants, FixtureService fixtureService, Audit audit) {
        this.tournamentService = tournamentService;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.matches = matches;
        this.lineups = lineups;
        this.squadMembers = squadMembers;
        this.applicants = applicants;
        this.fixtureService = fixtureService;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<EligiblePlayerView> eligiblePlayers(SessionUser user, UUID tid, UUID matchId, UUID teamId) {
        tournamentService.owned(user, tid);
        return eligiblePlayersForTournament(tid, matchId, teamId);
    }

    @Transactional(readOnly = true)
    public List<EligiblePlayerView> eligiblePlayersForTournament(UUID tid, UUID matchId, UUID teamId) {
        MatchRow m = matches.find(tid, matchId).orElseThrow(FixtureService::matchNotFound);
        teams.find(tid, teamId).orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
        requireTeamInMatch(m, teamId);
        return activeMembers(tid, teamId).stream()
                .map(member -> {
                    ApplicantRow a = applicants.find(tid, member.applicantId()).orElse(null);
                    String photoUrl = a == null || a.photoImageId() == null ? null
                            : "/api/v1/tournaments/" + tid + "/applicants/" + a.id() + "/photo?v="
                                    + a.photoImageId().toString().substring(0, 12);
                    return new EligiblePlayerView(member.id(), a == null ? "" : a.name(), member.role(), photoUrl);
                })
                .toList();
    }

    @Transactional
    public LineupSubmitResult submit(SessionUser user, UUID tid, UUID matchId, UUID teamId, List<UUID> squadMemberIds,
                                     int expectedVersion) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        return submitForTournament(tid, matchId, teamId, squadMemberIds, expectedVersion, Audit.Actor.ORGANIZER, user.id());
    }

    @Transactional
    public LineupSubmitResult submitForTournament(UUID tid, UUID matchId, UUID teamId, List<UUID> squadMemberIds,
                                                  int expectedVersion, Audit.Actor actor, UUID actorId) {
        MatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(FixtureService::matchNotFound);
        if (!"SCHEDULED".equals(m.status()) && !"LINEUPS_SET".equals(m.status())) {
            throw ApiException.unprocessable("LINEUP_LOCKED", "Lineups can't be changed after the toss.");
        }
        if (m.version() != expectedVersion) {
            throw staleMatch(m);
        }
        teams.find(tid, teamId).orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
        requireTeamInMatch(m, teamId);
        List<UUID> ids = squadMemberIds == null ? List.of() : squadMemberIds;
        if (new java.util.HashSet<>(ids).size() != ids.size()) {
            throw ApiException.unprocessable("LINEUP_DUPLICATE_PLAYER", "The same player is listed twice.");
        }
        List<MemberRow> activeForTeam = activeMembers(tid, teamId);
        Map<UUID, MemberRow> byId = activeForTeam.stream().collect(java.util.stream.Collectors.toMap(MemberRow::id, x -> x));
        for (UUID id : ids) {
            if (!byId.containsKey(id)) {
                throw ApiException.unprocessable("LINEUP_PLAYER_INVALID", "That player isn't on this team's active roster.");
            }
        }
        Rules rules = currentRules(tid);
        LineupHeadcountChecker.Result headcount = LineupHeadcountChecker.check(activeForTeam.size(), rules.playingSide());
        if (headcount.walkoverRequired()) {
            throw ApiException.unprocessable("WALKOVER_REQUIRED", headcount.reason());
        }
        if (ids.size() != headcount.requiredSize()) {
            throw ApiException.unprocessable("LINEUP_WRONG_SIZE", "Submit exactly " + headcount.requiredSize() + " players.");
        }
        BowlingPatternChecker.Result bowling = BowlingPatternChecker.check(ids.size(), rules.oversPerSide(),
                rules.bowlingPatternType(), rules.bowlingPattern());
        if (bowling.blocked()) {
            throw ApiException.unprocessable("BOWLING_PATTERN_INFEASIBLE", bowling.reason());
        }

        lineups.deleteForTeam(tid, matchId, teamId);
        for (UUID memberId : ids) {
            lineups.insert(Ids.newId(), tid, matchId, teamId, memberId);
        }
        UUID newRepeatBowlerTeam = bowling.needsRepeatBowler() ? teamId
                : (teamId.equals(m.repeatBowlerTeamId()) ? null : m.repeatBowlerTeamId());
        matches.setRepeatBowlerTeam(tid, matchId, newRepeatBowlerTeam);

        MatchRow refreshed = matches.find(tid, matchId).orElseThrow();
        boolean homeSet = refreshed.homeTeamId() != null && !lineups.byMatchAndTeam(tid, matchId, refreshed.homeTeamId()).isEmpty();
        boolean awaySet = refreshed.awayTeamId() != null && !lineups.byMatchAndTeam(tid, matchId, refreshed.awayTeamId()).isEmpty();
        if (homeSet && awaySet) {
            matches.setLineupLocked(tid, matchId);
        }

        audit.record(tid, actor, actorId, "LINEUP_SUBMITTED", "match", matchId,
                null, Map.of("teamId", teamId, "size", ids.size()));
        MatchRow finalRow = matches.find(tid, matchId).orElseThrow();
        return new LineupSubmitResult(fixtureService.view(tid, finalRow), ids.size(), headcount.requiredSize(),
                bowling.needsRepeatBowler());
    }

    private static void requireTeamInMatch(MatchRow m, UUID teamId) {
        if (!teamId.equals(m.homeTeamId()) && !teamId.equals(m.awayTeamId())) {
            throw ApiException.notFound("TEAM_NOT_IN_MATCH", "That team isn't playing in this fixture.");
        }
    }

    private List<MemberRow> activeMembers(UUID tid, UUID teamId) {
        return squadMembers.listByTeam(tid, teamId).stream().filter(m -> "ACTIVE".equals(m.status())).toList();
    }

    private Rules currentRules(UUID tid) {
        return rulesRepo.find(tid).orElseThrow(TournamentService::notFound).rules();
    }

    private static ApiException staleMatch(MatchRow m) {
        return new ApiException(HttpStatus.CONFLICT, "STALE_MATCH",
                "Someone changed this match in another tab. Reload to see it.", List.of(), Map.of("currentVersion", m.version()));
    }
}
