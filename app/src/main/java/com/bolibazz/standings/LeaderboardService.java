package com.bolibazz.standings;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.scoring.DeliveryRepository;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.ScoringMatchRepository;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.standings.StandingsDtos.FieldingLeaderView;
import com.bolibazz.scoring.rules.Ball;
import com.bolibazz.scoring.rules.Control;
import com.bolibazz.standings.StandingsDtos.BattingLeaderView;
import com.bolibazz.standings.StandingsDtos.BowlingLeaderView;
import com.bolibazz.standings.StandingsDtos.LeaderboardsView;
import com.bolibazz.standings.StandingsDtos.MvpLeaderView;
import com.bolibazz.standings.rules.LeaderboardCalculator;
import com.bolibazz.standings.rules.LeaderboardCalculator.Leaderboards;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchBallInput;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchPlayerCards;
import com.bolibazz.standings.rules.LeaderboardCalculator.MvpConfig;
import com.bolibazz.standings.rules.LeaderboardCalculator.PlayerIdentity;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.rules.Rules;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Computes Most runs, Most wickets, and MVP leaderboards plus per-match player cards (BR-LDR-01 to 05, A-07).
 * Uses frozen {@link OfficialMatchSnapshot}s during {@code UNDER_CORRECTION} (AC-LDR-04, E-49).
 */
@Service
public class LeaderboardService {

    private final ScoringMatchRepository matches;
    private final DeliveryRepository deliveries;
    private final SquadMemberRepository squadMembers;
    private final ApplicantRepository applicants;
    private final TeamRepository teams;
    private final RulesRepository rulesRepo;
    private final StandingsService standings;
    private final TournamentRepository tournaments;

    public LeaderboardService(ScoringMatchRepository matches, DeliveryRepository deliveries,
                              SquadMemberRepository squadMembers, ApplicantRepository applicants,
                              TeamRepository teams, RulesRepository rulesRepo, StandingsService standings,
                              TournamentRepository tournaments) {
        this.matches = matches;
        this.deliveries = deliveries;
        this.squadMembers = squadMembers;
        this.applicants = applicants;
        this.teams = teams;
        this.rulesRepo = rulesRepo;
        this.standings = standings;
        this.tournaments = tournaments;
    }

    @Transactional(readOnly = true)
    public LeaderboardsView leaderboards(UUID tid) {
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        MvpConfig mvp = mvpConfig(rules);
        Map<UUID, TeamRow> teamById = teams.list(tid).stream().collect(Collectors.toMap(TeamRow::id, t -> t));
        Map<UUID, PlayerIdentity> players = playerIdentities(tid, teamById);

        List<MatchBallInput> inputs = matches.listOfficial(tid).stream()
                .map(m -> {
                    String label = matchLabel(m, teamById);
                    String resultType = effectiveResultType(m);
                    List<Ball> balls;
                    if (m.officialSnapshotJson() != null) {
                        balls = standings.readSnapshot(m).toBalls();
                    } else {
                        balls = toBalls(deliveries.byMatch(tid, m.id()));
                    }
                    return new MatchBallInput(m.id(), label, m.stage(), resultType, balls);
                })
                .toList();

        Leaderboards lb = LeaderboardCalculator.calculate(inputs, players, mvp);
        return new LeaderboardsView(
                lb.mostRuns().stream().map(r -> new BattingLeaderView(r.rank(), r.squadMemberId(), r.playerName(),
                        r.teamName(), r.matches(), r.runs(), r.ballsFaced(), r.ones(), r.twos(),
                        r.fours(), r.runningFours(), r.strikeRate(),
                        r.matchLines(), r.photoUrl())).toList(),
                lb.mostWickets().stream().map(r -> new BowlingLeaderView(r.rank(), r.squadMemberId(), r.playerName(),
                        r.teamName(), r.matches(), r.wickets(), r.legalBalls(), r.runsConceded(), r.dots(),
                        r.wides(), r.noBalls(), r.economy(), r.matchLines(), r.photoUrl())).toList(),
                lb.mvp().stream().map(r -> new MvpLeaderView(r.rank(), r.squadMemberId(), r.playerName(),
                        r.teamName(), r.matches(), r.mvpPoints(), r.runs(), r.wickets(), r.dots(),
                        r.matchLines(), r.photoUrl())).toList(),
                LeaderboardCalculator.fielding(inputs, players).stream()
                        .map(r -> new FieldingLeaderView(r.player().name(), r.player().teamName(), r.catches(),
                                r.stumpings(), r.caughtAndBowled(), r.dismissals(), r.player().photoUrl())).toList());
    }

    @Transactional(readOnly = true)
    public MatchPlayerCards matchCards(UUID tid, ScoringMatchRow m) {
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        Map<UUID, TeamRow> teamById = teams.list(tid).stream().collect(Collectors.toMap(TeamRow::id, t -> t));
        Map<UUID, PlayerIdentity> players = playerIdentities(tid, teamById);
        boolean isOfficial = "OFFICIAL".equals(m.status());
        List<Ball> balls = toBalls(deliveries.byMatch(tid, m.id()));
        return LeaderboardCalculator.matchCards(balls, players, mvpConfig(rules), isOfficial,
                m.manOfTheMatchSquadMemberId());
    }

    /** Batch-computes Man of the Match for all Official matches (no N+1 team/player lookups). */
    @Transactional(readOnly = true)
    public Map<UUID, LeaderboardCalculator.TopPerformer> manOfTheMatchByMatch(UUID tid) {
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        MvpConfig mvp = mvpConfig(rules);
        Map<UUID, TeamRow> teamById = teams.list(tid).stream().collect(Collectors.toMap(TeamRow::id, t -> t));
        Map<UUID, PlayerIdentity> players = playerIdentities(tid, teamById);
        Map<UUID, LeaderboardCalculator.TopPerformer> out = new HashMap<>();
        for (ScoringMatchRow m : matches.listOfficial(tid)) {
            if (!"OFFICIAL".equals(m.status())) {
                continue;
            }
            List<Ball> balls = m.officialSnapshotJson() != null
                    ? standings.readSnapshot(m).toBalls()
                    : toBalls(deliveries.byMatch(tid, m.id()));
            LeaderboardCalculator.TopPerformer mom = LeaderboardCalculator.matchCards(
                    balls, players, mvp, true, m.manOfTheMatchSquadMemberId()).topPerformer();
            if (mom != null) {
                out.put(m.id(), mom);
            }
        }
        return out;
    }

    private Map<UUID, PlayerIdentity> playerIdentities(UUID tid, Map<UUID, TeamRow> teamById) {
        String viewerCode = tournaments.findById(tid).map(t -> t.viewerCode()).orElse(null);
        Map<UUID, ApplicantRow> applicantById = applicants.list(tid, null).stream()
                .collect(Collectors.toMap(ApplicantRow::id, a -> a, (a, b) -> a));
        Map<UUID, PlayerIdentity> out = new HashMap<>();
        for (MemberRow m : squadMembers.listByTournament(tid)) {
            ApplicantRow app = applicantById.get(m.applicantId());
            String pName = app == null ? "" : app.name();
            String photoUrl = (viewerCode != null && app != null
                    && "APPROVED".equals(app.status()) && app.photoImageId() != null)
                    ? "/api/v1/viewer/" + viewerCode + "/applicants/" + app.id() + "/photo"
                    : null;
            String tName = teamById.containsKey(m.teamId()) ? teamById.get(m.teamId()).name() : "";
            out.put(m.id(), new PlayerIdentity(m.id(), pName, m.teamId(), tName, photoUrl));
        }
        return out;
    }

    private static MvpConfig mvpConfig(Rules rules) {
        int r = rules.mvpPointsRun() == null ? 1 : rules.mvpPointsRun();
        int w = rules.mvpPointsWicket() == null ? 12 : rules.mvpPointsWicket();
        int d = rules.mvpPointsDot() == null ? 1 : rules.mvpPointsDot();
        return new MvpConfig(r, w, d);
    }

    private static String matchLabel(ScoringMatchRow m, Map<UUID, TeamRow> teamById) {
        String home = m.homeTeamId() != null && teamById.containsKey(m.homeTeamId())
                ? teamById.get(m.homeTeamId()).shortCode() : "TBD";
        String away = m.awayTeamId() != null && teamById.containsKey(m.awayTeamId())
                ? teamById.get(m.awayTeamId()).shortCode() : "TBD";
        return home + " v " + away;
    }

    private static String effectiveResultType(ScoringMatchRow m) {
        if (m.resultType() != null) {
            return m.resultType();
        }
        return switch (m.status()) {
            case "WALKOVER" -> "WALKOVER";
            case "ABANDONED_BOTH_ABSENT" -> "ABANDONED";
            default -> "NORMAL";
        };
    }

    private static List<Ball> toBalls(List<DeliveryRow> rows) {
        return rows.stream().map(r -> new Ball(r.id(), r.innings(), r.overNumber(), r.ballInOver(), r.sequence(),
                r.bowlerSquadMemberId(), r.strikerSquadMemberId(), r.nonStrikerSquadMemberId(),
                Control.valueOf(r.outcome()), r.runsBatter(), r.runsExtra(), r.isLegal(), r.freeHit(),
                r.dismissedSquadMemberId(), r.dismissalType(), r.repeatBowlerConfirmed(), r.voided(), r.fielderSquadMemberId())).toList();
    }
}
