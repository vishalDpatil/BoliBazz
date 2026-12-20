# Backend source: package com.bolibazz.standings

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/main/java/com/bolibazz/standings/LeaderboardService.java` | 151 |
| `app/src/main/java/com/bolibazz/standings/OfficialMatchSnapshot.java` | 51 |
| `app/src/main/java/com/bolibazz/standings/PublicStandingsController.java` | 59 |
| `app/src/main/java/com/bolibazz/standings/QualificationOutlookService.java` | 86 |
| `app/src/main/java/com/bolibazz/standings/StandingsAndOutlookController.java` | 67 |
| `app/src/main/java/com/bolibazz/standings/StandingsDrawRepository.java` | 61 |
| `app/src/main/java/com/bolibazz/standings/StandingsDtos.java` | 145 |
| `app/src/main/java/com/bolibazz/standings/StandingsService.java` | 349 |
| `app/src/main/java/com/bolibazz/standings/rules/DinicFlow.java` | 92 |
| `app/src/main/java/com/bolibazz/standings/rules/LeaderboardCalculator.java` | 365 |
| `app/src/main/java/com/bolibazz/standings/rules/OutlookExplanations.java` | 189 |
| `app/src/main/java/com/bolibazz/standings/rules/QualificationOutlookEngine.java` | 625 |
| `app/src/main/java/com/bolibazz/standings/rules/StandingsEngine.java` | 344 |
| `app/src/main/java/com/bolibazz/standings/rules/TeamStandingsRow.java` | 20 |
| `app/src/main/java/com/bolibazz/standings/rules/TieResolution.java` | 9 |
| `app/src/main/java/com/bolibazz/standings/rules/TieResolver.java` | 24 |

<!-- FILE: app/src/main/java/com/bolibazz/standings/LeaderboardService.java -->
### `app/src/main/java/com/bolibazz/standings/LeaderboardService.java`
```java
package com.bolibazz.standings;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.scoring.DeliveryRepository;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.ScoringMatchRepository;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.standings.StandingsService;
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

    public LeaderboardService(ScoringMatchRepository matches, DeliveryRepository deliveries,
                              SquadMemberRepository squadMembers, ApplicantRepository applicants,
                              TeamRepository teams, RulesRepository rulesRepo, StandingsService standings) {
        this.matches = matches;
        this.deliveries = deliveries;
        this.squadMembers = squadMembers;
        this.applicants = applicants;
        this.teams = teams;
        this.rulesRepo = rulesRepo;
        this.standings = standings;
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
                    if ("UNDER_CORRECTION".equals(m.status()) && m.officialSnapshotJson() != null) {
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
                        r.teamName(), r.matches(), r.runs(), r.ballsFaced(), r.ones(), r.twos(), r.strikeRate(),
                        r.matchLines())).toList(),
                lb.mostWickets().stream().map(r -> new BowlingLeaderView(r.rank(), r.squadMemberId(), r.playerName(),
                        r.teamName(), r.matches(), r.wickets(), r.legalBalls(), r.runsConceded(), r.dots(),
                        r.wides(), r.noBalls(), r.economy(), r.matchLines())).toList(),
                lb.mvp().stream().map(r -> new MvpLeaderView(r.rank(), r.squadMemberId(), r.playerName(),
                        r.teamName(), r.matches(), r.mvpPoints(), r.runs(), r.wickets(), r.dots(),
                        r.matchLines())).toList());
    }

    @Transactional(readOnly = true)
    public MatchPlayerCards matchCards(UUID tid, ScoringMatchRow m) {
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        Map<UUID, TeamRow> teamById = teams.list(tid).stream().collect(Collectors.toMap(TeamRow::id, t -> t));
        Map<UUID, PlayerIdentity> players = playerIdentities(tid, teamById);
        boolean isOfficial = "OFFICIAL".equals(m.status());
        List<Ball> balls = toBalls(deliveries.byMatch(tid, m.id()));
        return LeaderboardCalculator.matchCards(balls, players, mvpConfig(rules), isOfficial);
    }

    private Map<UUID, PlayerIdentity> playerIdentities(UUID tid, Map<UUID, TeamRow> teamById) {
        Map<UUID, String> applicantNames = applicants.list(tid, null).stream()
                .collect(Collectors.toMap(ApplicantRow::id, ApplicantRow::name, (a, b) -> a));
        Map<UUID, PlayerIdentity> out = new HashMap<>();
        for (MemberRow m : squadMembers.listByTournament(tid)) {
            String pName = applicantNames.getOrDefault(m.applicantId(), "");
            String tName = teamById.containsKey(m.teamId()) ? teamById.get(m.teamId()).name() : "";
            out.put(m.id(), new PlayerIdentity(m.id(), pName, m.teamId(), tName));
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
                r.dismissedSquadMemberId(), r.dismissalType(), r.repeatBowlerConfirmed(), r.voided())).toList();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/standings/OfficialMatchSnapshot.java -->
### `app/src/main/java/com/bolibazz/standings/OfficialMatchSnapshot.java`
```java
package com.bolibazz.standings;

import com.bolibazz.scoring.rules.Ball;
import com.bolibazz.scoring.rules.Control;
import com.bolibazz.scoring.rules.OfficialMatchResult;
import java.util.List;
import java.util.UUID;

/**
 * Frozen Official match state stored in {@code match.official_snapshot} (P-64) so reopening an Official result
 * ({@code UNDER_CORRECTION}) preserves prior Official standings, leaderboards, and outlook until re-approved
 * (C-20, AC-LDR-04, E-49).
 */
public record OfficialMatchSnapshot(
        OfficialMatchResult result,
        List<SnapshotBall> mainDeliveries
) {
    public record SnapshotBall(
            UUID id,
            String innings,
            int overNumber,
            int ballInOver,
            int sequence,
            UUID bowlerId,
            UUID strikerId,
            UUID nonStrikerId,
            String control,
            int runsBatter,
            int runsExtra,
            boolean legal,
            boolean freeHit,
            UUID dismissedSquadMemberId,
            String dismissalType
    ) {
        public static SnapshotBall fromBall(Ball b) {
            return new SnapshotBall(b.id(), b.innings(), b.overNumber(), b.ballInOver(), b.sequence(),
                    b.bowlerId(), b.strikerId(), b.nonStrikerId(), b.control().name(), b.runsBatter(),
                    b.runsExtra(), b.legal(), b.freeHit(), b.dismissedSquadMemberId(), b.dismissalType());
        }

        public Ball toBall() {
            return new Ball(id, innings, overNumber, ballInOver, sequence, bowlerId, strikerId, nonStrikerId,
                    Control.valueOf(control), runsBatter, runsExtra, legal, freeHit, dismissedSquadMemberId,
                    dismissalType, false, false);
        }
    }

    public List<Ball> toBalls() {
        return mainDeliveries == null ? List.of() : mainDeliveries.stream().map(SnapshotBall::toBall).toList();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/standings/PublicStandingsController.java -->
### `app/src/main/java/com/bolibazz/standings/PublicStandingsController.java`
```java
package com.bolibazz.standings;

import com.bolibazz.scoring.ScoringDtos.StandingsRow;
import com.bolibazz.standings.StandingsDtos.LeaderboardsView;
import com.bolibazz.standings.StandingsDtos.QualificationOutlookView;
import com.bolibazz.standings.StandingsDtos.StandingsDetailView;
import com.bolibazz.viewer.ViewerCodeGuard;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public viewer endpoints for detailed standings, qualification outlook, and leaderboards (Module 6 LLD Â§B.5). */
@RestController
@RequestMapping("/api/v1/viewer/{code}")
public class PublicStandingsController {

    private final ViewerCodeGuard guard;
    private final StandingsService standings;
    private final QualificationOutlookService outlook;
    private final LeaderboardService leaderboards;

    public PublicStandingsController(ViewerCodeGuard guard, StandingsService standings,
                                     QualificationOutlookService outlook, LeaderboardService leaderboards) {
        this.guard = guard;
        this.standings = standings;
        this.outlook = outlook;
        this.leaderboards = leaderboards;
    }

    @GetMapping("/standings")
    public ResponseEntity<List<StandingsRow>> standings(@PathVariable String code, HttpServletRequest request) {
        UUID tid = guard.resolve(code, request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(standings.table(tid));
    }

    @GetMapping("/standings/detail")
    public ResponseEntity<StandingsDetailView> standingsDetail(@PathVariable String code, HttpServletRequest request) {
        UUID tid = guard.resolve(code, request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(standings.detailedTable(tid, code));
    }

    @GetMapping("/outlook")
    public ResponseEntity<QualificationOutlookView> outlook(@PathVariable String code, HttpServletRequest request) {
        UUID tid = guard.resolve(code, request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(outlook.outlook(tid));
    }

    @GetMapping("/leaderboards")
    public ResponseEntity<LeaderboardsView> leaderboards(@PathVariable String code, HttpServletRequest request) {
        UUID tid = guard.resolve(code, request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(leaderboards.leaderboards(tid));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/standings/QualificationOutlookService.java -->
### `app/src/main/java/com/bolibazz/standings/QualificationOutlookService.java`
```java
package com.bolibazz.standings;

import com.bolibazz.scoring.ScoringMatchRepository;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.standings.StandingsService;
import com.bolibazz.standings.rules.StandingsEngine.DetailedStandings;
import com.bolibazz.standings.rules.StandingsEngine.PointsConfig;
import com.bolibazz.standings.StandingsDtos.QualificationOutlookView;
import com.bolibazz.standings.StandingsDtos.TeamOutlookView;
import com.bolibazz.standings.rules.QualificationOutlookEngine;
import com.bolibazz.standings.rules.QualificationOutlookEngine.OutlookReport;
import com.bolibazz.standings.rules.QualificationOutlookEngine.RemainingMatch;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.rules.Rules;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Computes the tournament qualification outlook from Official league results (BR-QUA-01 to 08, C-49). */
@Service
public class QualificationOutlookService {

    private static final Set<String> OFFICIAL_STATUSES = Set.of("OFFICIAL", "WALKOVER", "ABANDONED_BOTH_ABSENT");

    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final ScoringMatchRepository matches;
    private final StandingsService standings;

    public QualificationOutlookService(RulesRepository rulesRepo, TeamRepository teams,
                                       ScoringMatchRepository matches, StandingsService standings) {
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.matches = matches;
        this.standings = standings;
    }

    @Transactional(readOnly = true)
    public QualificationOutlookView outlook(UUID tid) {
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        Map<UUID, TeamRow> teamById = teams.list(tid).stream().collect(Collectors.toMap(TeamRow::id, t -> t));
        Map<UUID, String> names = teamById.values().stream()
                .collect(Collectors.toMap(TeamRow::id, TeamRow::name));

        List<ScoringMatchRow> leagueMatches = matches.listByStage(tid, "LEAGUE");
        int officialCount = 0;
        List<RemainingMatch> remaining = new ArrayList<>();
        for (ScoringMatchRow m : leagueMatches) {
            boolean isOfficialOrFrozen = OFFICIAL_STATUSES.contains(m.status())
                    || ("UNDER_CORRECTION".equals(m.status()) && m.officialSnapshotJson() != null);
            if (isOfficialOrFrozen) {
                officialCount++;
            } else if (m.homeTeamId() != null && m.awayTeamId() != null) {
                remaining.add(new RemainingMatch(m.id(), m.homeTeamId(), m.awayTeamId()));
            }
        }

        DetailedStandings ds = standings.computeDetailed(tid, rules);
        PointsConfig cfg = new PointsConfig(rules.pointsWin(), rules.pointsTie(), rules.pointsNoResult(),
                rules.pointsLoss());
        int thresholdPct = rules.outlookThresholdPct() == null ? 50 : rules.outlookThresholdPct();
        int oversPerSide = rules.oversPerSide() == null ? 5 : rules.oversPerSide();

        OutlookReport report = QualificationOutlookEngine.evaluate(
                rules.format(), rules.playoffFormat(), thresholdPct, oversPerSide, cfg, rules.tieBreakers(),
                ds, remaining, leagueMatches.size(), officialCount, names);

        List<TeamOutlookView> teamViews = report.teams().stream().map(t -> {
            TeamRow tr = teamById.get(t.teamId());
            return new TeamOutlookView(t.teamId(), tr == null ? "" : tr.name(), tr == null ? "" : tr.shortCode(),
                    t.status().name(), t.statusLabel(), t.currentPoints(), t.remainingMatches(),
                    t.maxPossiblePoints(), t.winsNeededToGuarantee(), t.mayComeDownToNrr(),
                    t.summary(), t.dependencies(), t.nrrMarginHint());
        }).toList();

        return new QualificationOutlookView(report.active(), report.inactiveReason(), report.officialMatches(),
                report.totalMatches(), report.requiredMatches(), report.cutoff(), teamViews);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/standings/StandingsAndOutlookController.java -->
### `app/src/main/java/com/bolibazz/standings/StandingsAndOutlookController.java`
```java
package com.bolibazz.standings;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.scoring.ScoringDtos.StandingsRow;
import com.bolibazz.standings.StandingsDtos.LeaderboardsView;
import com.bolibazz.standings.StandingsDtos.QualificationOutlookView;
import com.bolibazz.standings.StandingsDtos.RecordDrawRequest;
import com.bolibazz.standings.StandingsDtos.StandingsDetailView;
import com.bolibazz.tournament.TournamentService;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Organizer endpoints for detailed standings, recorded random draws, qualification outlook, and leaderboards. */
@RestController
@RequestMapping("/api/v1/tournaments/{tid}")
public class StandingsAndOutlookController {

    private final TournamentService tournaments;
    private final StandingsService standings;
    private final QualificationOutlookService outlook;
    private final LeaderboardService leaderboards;

    public StandingsAndOutlookController(TournamentService tournaments, StandingsService standings,
                                         QualificationOutlookService outlook, LeaderboardService leaderboards) {
        this.tournaments = tournaments;
        this.standings = standings;
        this.outlook = outlook;
        this.leaderboards = leaderboards;
    }

    @GetMapping("/standings")
    public List<StandingsRow> standings(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        tournaments.owned(user, tid);
        return standings.table(tid);
    }

    @GetMapping("/standings/detail")
    public StandingsDetailView detailedStandings(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        tournaments.owned(user, tid);
        return standings.detailedTable(tid, null);
    }

    @PostMapping("/standings/draw")
    public StandingsDetailView recordDraw(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                          @RequestBody RecordDrawRequest body) {
        return standings.recordDraw(user, tid, body);
    }

    @GetMapping("/outlook")
    public QualificationOutlookView outlook(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        tournaments.owned(user, tid);
        return outlook.outlook(tid);
    }

    @GetMapping("/leaderboards")
    public LeaderboardsView leaderboards(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        tournaments.owned(user, tid);
        return leaderboards.leaderboards(tid);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/standings/StandingsDrawRepository.java -->
### `app/src/main/java/com/bolibazz/standings/StandingsDrawRepository.java`
```java
package com.bolibazz.standings;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Organizer-recorded random draws breaking level standings ties (BR-STD-06, V010). */
@Repository
public class StandingsDrawRepository {

    public record DrawRow(UUID id, UUID tournamentId, String tiedGroupKey, String orderedTeamIdsJson,
                          String resultsFingerprint, String reason, UUID recordedBy, Instant recordedAt) {
    }

    private final JdbcClient jdbc;

    public StandingsDrawRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<DrawRow> listByTournament(UUID tid) {
        return jdbc.sql("""
                SELECT id, tournament_id, tied_group_key, ordered_team_ids::text AS ordered_json,
                       results_fingerprint, reason, recorded_by, recorded_at
                FROM standings_draw
                WHERE tournament_id = :tid
                ORDER BY recorded_at ASC""")
                .param("tid", tid).query(StandingsDrawRepository::map).list();
    }

    public void upsert(UUID id, UUID tid, String tiedGroupKey, String orderedTeamIdsJson,
                       String resultsFingerprint, String reason, UUID recordedBy) {
        jdbc.sql("""
                INSERT INTO standings_draw (id, tournament_id, tied_group_key, ordered_team_ids, results_fingerprint, reason, recorded_by)
                VALUES (:id, :tid, :key, CAST(:teams AS jsonb), :fp, :reason, :by)
                ON CONFLICT (tournament_id, tied_group_key) DO UPDATE SET
                    ordered_team_ids = EXCLUDED.ordered_team_ids,
                    results_fingerprint = EXCLUDED.results_fingerprint,
                    reason = EXCLUDED.reason,
                    recorded_by = EXCLUDED.recorded_by,
                    recorded_at = now()""")
                .param("id", id).param("tid", tid).param("key", tiedGroupKey)
                .param("teams", orderedTeamIdsJson).param("fp", resultsFingerprint)
                .param("reason", reason).param("by", recordedBy).update();
    }

    public void deleteAll(UUID tid) {
        jdbc.sql("DELETE FROM standings_draw WHERE tournament_id = :tid").param("tid", tid).update();
    }

    private static DrawRow map(ResultSet rs, int n) throws SQLException {
        return new DrawRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"),
                rs.getString("tied_group_key"), rs.getString("ordered_json"),
                rs.getString("results_fingerprint"), rs.getString("reason"),
                (UUID) rs.getObject("recorded_by"), rs.getTimestamp("recorded_at").toInstant());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/standings/StandingsDtos.java -->
### `app/src/main/java/com/bolibazz/standings/StandingsDtos.java`
```java
package com.bolibazz.standings;

import com.bolibazz.standings.rules.LeaderboardCalculator.PlayerMatchLine;
import com.bolibazz.standings.rules.QualificationOutlookEngine.NrrMarginHint;
import java.util.List;
import java.util.UUID;

/** API DTOs for detailed standings, recorded draws, qualification outlook, and leaderboards (Module 6 LLD §B.5). */
public final class StandingsDtos {

    private StandingsDtos() {
    }

    public record StandingsMatchNrrView(
            UUID matchId,
            String opponentName,
            String resultType,
            String outcomeCode,
            int runsScored,
            double ballsFaced,
            boolean allOutQuotaApplied,
            int runsConceded,
            double ballsBowled,
            boolean excludedFromNrr
    ) {
    }

    public record StandingsDetailedRowView(
            int rank,
            UUID teamId,
            String teamName,
            String shortCode,
            String logoUrl,
            int played,
            int won,
            int lost,
            int tied,
            int noResult,
            int points,
            double nrr,
            int soWins,
            int soLosses,
            int woWins,
            int woLosses,
            String tiedGroupKey,
            boolean drawApplied,
            List<StandingsMatchNrrView> nrrDetails
    ) {
    }

    public record StandingsTiedGroupView(String tiedGroupKey, List<UUID> teamIds, List<String> teamNames) {
    }

    public record StandingsDetailView(
            List<StandingsDetailedRowView> rows,
            boolean hasUnresolvedTie,
            boolean hasUnresolvedCutoffTie,
            List<StandingsTiedGroupView> unresolvedTiedGroups
    ) {
    }

    public record RecordDrawRequest(String tiedGroupKey, List<UUID> orderedTeamIds, String reason) {
    }

    public record TeamOutlookView(
            UUID teamId,
            String teamName,
            String shortCode,
            String status,
            String statusLabel,
            int currentPoints,
            int remainingMatches,
            int maxPossiblePoints,
            Integer winsNeededToGuarantee,
            boolean mayComeDownToNrr,
            String summary,
            List<String> dependencies,
            NrrMarginHint nrrMarginHint
    ) {
    }

    public record QualificationOutlookView(
            boolean active,
            String inactiveReason,
            int officialMatches,
            int totalMatches,
            int requiredMatches,
            int cutoff,
            List<TeamOutlookView> teams
    ) {
    }

    public record BattingLeaderView(
            int rank,
            UUID squadMemberId,
            String playerName,
            String teamName,
            int matches,
            int runs,
            int ballsFaced,
            int ones,
            int twos,
            double strikeRate,
            List<PlayerMatchLine> matchLines
    ) {
    }

    public record BowlingLeaderView(
            int rank,
            UUID squadMemberId,
            String playerName,
            String teamName,
            int matches,
            int wickets,
            int legalBalls,
            int runsConceded,
            int dots,
            int wides,
            int noBalls,
            double economy,
            List<PlayerMatchLine> matchLines
    ) {
    }

    public record MvpLeaderView(
            int rank,
            UUID squadMemberId,
            String playerName,
            String teamName,
            int matches,
            int mvpPoints,
            int runs,
            int wickets,
            int dots,
            List<PlayerMatchLine> matchLines
    ) {
    }

    public record LeaderboardsView(
            List<BattingLeaderView> mostRuns,
            List<BowlingLeaderView> mostWickets,
            List<MvpLeaderView> mvp
    ) {
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/standings/StandingsService.java -->
### `app/src/main/java/com/bolibazz/standings/StandingsService.java`
```java
package com.bolibazz.standings;

import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.scoring.DeliveryRepository;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.ScoringDtos.StandingsRow;
import com.bolibazz.scoring.ScoringMatchRepository;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.scoring.ScoringService;
import com.bolibazz.scoring.rules.CorrectionImpact;
import com.bolibazz.scoring.rules.MatchFigures;
import com.bolibazz.scoring.rules.OfficialMatchResult;
import com.bolibazz.standings.OfficialMatchSnapshot.SnapshotBall;
import com.bolibazz.standings.StandingsDrawRepository.DrawRow;
import com.bolibazz.standings.StandingsDtos.RecordDrawRequest;
import com.bolibazz.standings.StandingsDtos.StandingsDetailView;
import com.bolibazz.standings.StandingsDtos.StandingsDetailedRowView;
import com.bolibazz.standings.StandingsDtos.StandingsMatchNrrView;
import com.bolibazz.standings.StandingsDtos.StandingsTiedGroupView;
import com.bolibazz.standings.rules.StandingsEngine;
import com.bolibazz.standings.rules.StandingsEngine.DetailedStandings;
import com.bolibazz.standings.rules.StandingsEngine.DetailedTeamRow;
import com.bolibazz.standings.rules.StandingsEngine.PointsConfig;
import com.bolibazz.standings.rules.TeamStandingsRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.TournamentEventService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Points, NRR, tie-breakers, recorded draws, official snapshots, and playoff-placeholder filling
 * (Module 5 LLD Â§B.4 C-74 + Module 6 LLD Â§B.4).
 */
@Service
public class StandingsService {

    private final ScoringMatchRepository matches;
    private final DeliveryRepository deliveries;
    private final MatchLineupRepository lineups;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final TournamentRepository tournaments;
    private final TournamentService tournamentService;
    private final FixtureService fixtures;
    private final StandingsDrawRepository draws;
    private final TournamentEventService events;
    private final Audit audit;
    private final JsonMapper json;

    public StandingsService(ScoringMatchRepository matches, DeliveryRepository deliveries,
                            MatchLineupRepository lineups, RulesRepository rulesRepo, TeamRepository teams,
                            TournamentRepository tournaments, TournamentService tournamentService,
                            FixtureService fixtures, StandingsDrawRepository draws,
                            TournamentEventService events, Audit audit, JsonMapper json) {
        this.matches = matches;
        this.deliveries = deliveries;
        this.lineups = lineups;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.tournaments = tournaments;
        this.tournamentService = tournamentService;
        this.fixtures = fixtures;
        this.draws = draws;
        this.events = events;
        this.audit = audit;
        this.json = json;
    }

    /** Captures the Official match result + main-innings deliveries into {@code match.official_snapshot} (P-64). */
    @Transactional
    public void snapshotMatch(UUID tid, UUID matchId) {
        ScoringMatchRow m = matches.find(tid, matchId).orElse(null);
        if (m == null) {
            return;
        }
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        OfficialMatchResult res = computeResultFromDeliveries(tid, m, rules);
        List<SnapshotBall> mainBalls = deliveries.byMatch(tid, matchId).stream()
                .filter(d -> !d.voided())
                .filter(d -> "1".equals(d.innings()) || "2".equals(d.innings()))
                .map(ScoringService::toBall)
                .map(SnapshotBall::fromBall)
                .toList();
        OfficialMatchSnapshot snap = new OfficialMatchSnapshot(res, mainBalls);
        matches.setOfficialSnapshot(tid, matchId, json.writeValueAsString(snap));
    }

    /** Ensures {@code official_snapshot} exists before transitioning an Official match to {@code UNDER_CORRECTION}. */
    @Transactional
    public void ensureSnapshotBeforeReopen(UUID tid, UUID matchId) {
        ScoringMatchRow m = matches.find(tid, matchId).orElse(null);
        if (m != null && m.officialSnapshotJson() == null) {
            snapshotMatch(tid, matchId);
        }
    }

    /** Called from {@code confirmResult}, {@code abandon}, {@code walkover}, {@code recordDraw}, and corrections. */
    @Transactional
    public void onResultOfficial(UUID tid, UUID matchId) {
        if (matchId != null) {
            snapshotMatch(tid, matchId);
            tournaments.markFirstOfficialResult(tid);
            ScoringMatchRow row = matches.find(tid, matchId).orElse(null);
            if (row != null && "LEAGUE".equals(row.stage())) {
                tournaments.markFirstOfficialLeagueResult(tid);
            }
        }
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        List<ScoringMatchRow> leagueMatches = matches.listByStage(tid, "LEAGUE");
        List<OfficialMatchResult> officialLeagueResults = officialLeagueResults(tid, rules);
        String fp = fingerprint(officialLeagueResults);
        List<DrawRow> existingDraws = draws.listByTournament(tid);
        if (!existingDraws.isEmpty() && existingDraws.stream().anyMatch(d -> !fp.equals(d.resultsFingerprint()))) {
            draws.deleteAll(tid);
        }

        events.publish(tid, "STANDINGS", matchId, "STANDINGS_UPDATED", Map.of());

        if (rules.format() != Rules.Format.LEAGUE_PLAYOFFS) {
            return;
        }
        boolean allLeagueOfficial = !leagueMatches.isEmpty() && leagueMatches.stream().allMatch(
                m -> "OFFICIAL".equals(m.status()) || "WALKOVER".equals(m.status())
                        || "ABANDONED_BOTH_ABSENT".equals(m.status()));
        if (!allLeagueOfficial) {
            return;
        }
        DetailedStandings detailed = computeDetailed(tid, rules);
        int neededTeams = rules.playoffFormat() == Rules.PlayoffFormat.TOP2 ? 2 : 4;
        if (detailed.rows().size() < neededTeams || StandingsEngine.hasUnresolvedCutoffTie(detailed, neededTeams)) {
            // BR-STD-06 / E-37 / E-51: playoff fixtures aren't filled while a cut-off tie awaits a recorded draw.
            return;
        }
        List<TeamStandingsRow> table = detailed.rows().stream().map(DetailedTeamRow::summary).toList();
        Map<UUID, UUID> fills = StandingsEngine.fillPlayoffPlaceholders(table, rules.playoffFormat().name());
        List<String> slotOrder = switch (rules.playoffFormat()) {
            case TOP4 -> List.of("SF1", "SF2");
            case IPL -> List.of("Q1", "Eliminator");
            case TOP2 -> List.of("Final");
        };
        Map<String, ScoringMatchRow> bySlot = matches.listByStage(tid, "PLAYOFF").stream()
                .filter(m -> m.slotLabel() != null)
                .collect(Collectors.toMap(ScoringMatchRow::slotLabel, m -> m, (a, b) -> a));
        int idx = 0;
        for (Map.Entry<UUID, UUID> pairing : fills.entrySet()) {
            if (idx >= slotOrder.size()) {
                break;
            }
            ScoringMatchRow playoff = bySlot.get(slotOrder.get(idx++));
            if (playoff != null) {
                fixtures.fillPlaceholder(tid, playoff.id(), pairing.getKey());
                fixtures.fillPlaceholder(tid, playoff.id(), pairing.getValue());
            }
        }
    }

    @Transactional(readOnly = true)
    public List<StandingsRow> table(UUID tid) {
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        Map<UUID, String> names = teams.list(tid).stream().collect(Collectors.toMap(TeamRow::id, TeamRow::name));
        return computeDetailed(tid, rules).rows().stream()
                .map(DetailedTeamRow::summary)
                .filter(r -> r.played() > 0)
                .map(r -> new StandingsRow(r.teamId(), names.getOrDefault(r.teamId(), ""), r.played(), r.won(),
                        r.lost(), r.tied(), r.noResult(), r.points(), r.nrr()))
                .toList();
    }

    @Transactional(readOnly = true)
    public StandingsDetailView detailedTable(UUID tid, String viewerCode) {
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        Map<UUID, TeamRow> teamById = teams.list(tid).stream().collect(Collectors.toMap(TeamRow::id, t -> t));
        DetailedStandings ds = computeDetailed(tid, rules);
        int cutoff = rules.format() == Rules.Format.LEAGUE ? 1
                : (rules.playoffFormat() == Rules.PlayoffFormat.TOP2 ? 2 : 4);
        boolean cutoffTie = StandingsEngine.hasUnresolvedCutoffTie(ds, cutoff);

        List<StandingsDetailedRowView> rows = ds.rows().stream().map(dr -> {
            TeamStandingsRow s = dr.summary();
            TeamRow t = teamById.get(s.teamId());
            String logoUrl = null;
            if (t != null && t.logoSha() != null) {
                String sha = t.logoSha().substring(0, Math.min(12, t.logoSha().length()));
                logoUrl = viewerCode != null
                        ? "/api/v1/viewer/" + viewerCode + "/teams/" + t.position() + "/logo?v=" + sha
                        : "/api/v1/tournaments/" + tid + "/teams/" + t.id() + "/logo?v=" + sha;
            }
            List<StandingsMatchNrrView> details = dr.nrrDetails().stream().map(d -> new StandingsMatchNrrView(
                    d.matchId(),
                    teamById.containsKey(d.opponentId()) ? teamById.get(d.opponentId()).name() : "",
                    d.resultType(), d.outcomeCode(), d.runsScored(), d.ballsFaced(), d.allOutQuotaApplied(),
                    d.runsConceded(), d.ballsBowled(), d.excludedFromNrr())).toList();
            return new StandingsDetailedRowView(dr.rank(), s.teamId(), t == null ? "" : t.name(),
                    t == null ? "" : t.shortCode(), logoUrl, s.played(), s.won(), s.lost(), s.tied(), s.noResult(),
                    s.points(), s.nrr(), dr.soWins(), dr.soLosses(), dr.woWins(), dr.woLosses(),
                    dr.tiedGroupKey(), dr.drawApplied(), details);
        }).toList();

        List<StandingsTiedGroupView> tiedGroups = ds.unresolvedTiedGroups().entrySet().stream()
                .map(e -> new StandingsTiedGroupView(e.getKey(), e.getValue(),
                        e.getValue().stream().map(id -> teamById.containsKey(id) ? teamById.get(id).name() : "").toList()))
                .toList();

        return new StandingsDetailView(rows, ds.hasUnresolvedTie(), cutoffTie, tiedGroups);
    }

    @Transactional
    public StandingsDetailView recordDraw(SessionUser user, UUID tid, RecordDrawRequest req) {
        tournamentService.ownedForUpdate(user, tid);
        UUID actorId = user.id();
        if (req == null || req.tiedGroupKey() == null || req.orderedTeamIds() == null || req.reason() == null
                || req.reason().isBlank()) {
            throw ApiException.unprocessable("DRAW_INVALID", "Select the tied group, order, and reason.");
        }
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        DetailedStandings current = computeDetailed(tid, rules);
        List<UUID> expectedGroup = current.unresolvedTiedGroups().get(req.tiedGroupKey());
        if (expectedGroup == null) {
            throw ApiException.unprocessable("DRAW_GROUP_NOT_TIED",
                    "Those teams are not currently level on every criterion.");
        }
        if (req.orderedTeamIds().size() != expectedGroup.size()
                || !Set.copyOf(req.orderedTeamIds()).equals(Set.copyOf(expectedGroup))) {
            throw ApiException.unprocessable("DRAW_TEAMS_MISMATCH",
                    "The draw must order every team in that tied group once.");
        }
        String fp = fingerprint(officialLeagueResults(tid, rules));
        draws.upsert(Ids.newId(), tid, req.tiedGroupKey(), json.writeValueAsString(req.orderedTeamIds()),
                fp, req.reason().trim(), actorId);
        audit.record(tid, Audit.Actor.ORGANIZER, actorId, "STANDINGS_DRAW_RECORDED", "standings_draw", tid, null,
                Map.of("tiedGroupKey", req.tiedGroupKey(), "orderedTeamIds", req.orderedTeamIds(),
                        "reason", req.reason().trim()));
        onResultOfficial(tid, null);
        return detailedTable(tid, null);
    }

    @Transactional(readOnly = true)
    public DetailedStandings computeDetailed(UUID tid, Rules rules) {
        List<UUID> allTeamIds = teams.list(tid).stream().map(TeamRow::id).toList();
        List<OfficialMatchResult> results = officialLeagueResults(tid, rules);
        PointsConfig pointsConfig = new PointsConfig(rules.pointsWin(), rules.pointsTie(), rules.pointsNoResult(),
                rules.pointsLoss());
        String fp = fingerprint(results);
        Map<String, List<UUID>> validDraws = new LinkedHashMap<>();
        for (DrawRow row : draws.listByTournament(tid)) {
            if (fp.equals(row.resultsFingerprint())) {
                validDraws.put(row.tiedGroupKey(), parseUuidList(row.orderedTeamIdsJson()));
            }
        }
        return StandingsEngine.detailedTable(allTeamIds, results, pointsConfig, rules.tieBreakers(), validDraws);
    }

    public OfficialMatchSnapshot readSnapshot(ScoringMatchRow m) {
        if (m.officialSnapshotJson() == null) {
            return null;
        }
        return json.readValue(m.officialSnapshotJson(), OfficialMatchSnapshot.class);
    }

    private List<OfficialMatchResult> officialLeagueResults(UUID tid, Rules rules) {
        return matches.listOfficialLeague(tid).stream()
                .filter(m -> m.homeTeamId() != null && m.awayTeamId() != null)
                .map(m -> {
                    if ("UNDER_CORRECTION".equals(m.status()) && m.officialSnapshotJson() != null) {
                        return readSnapshot(m).result();
                    }
                    return computeResultFromDeliveries(tid, m, rules);
                })
                .toList();
    }

    private OfficialMatchResult computeResultFromDeliveries(UUID tid, ScoringMatchRow m, Rules rules) {
        boolean homeBatsFirst = m.tossWonByTeamId() != null
                && (("BAT".equals(m.tossDecision()) && m.tossWonByTeamId().equals(m.homeTeamId()))
                        || ("BOWL".equals(m.tossDecision()) && !m.tossWonByTeamId().equals(m.homeTeamId())));
        MatchFigures innings1 = figuresFor(tid, m.id(), "1");
        MatchFigures innings2 = figuresFor(tid, m.id(), "2");
        MatchFigures homeFigures = homeBatsFirst ? innings1 : innings2;
        MatchFigures awayFigures = homeBatsFirst ? innings2 : innings1;
        int homeLineupSize = lineups.byMatchAndTeam(tid, m.id(), m.homeTeamId()).size();
        int awayLineupSize = lineups.byMatchAndTeam(tid, m.id(), m.awayTeamId()).size();
        int oversAllotted = m.oversLimit(rules);
        String effectiveResultType = m.resultType();
        if (effectiveResultType == null) {
            effectiveResultType = switch (m.status()) {
                case "WALKOVER" -> "WALKOVER";
                case "ABANDONED_BOTH_ABSENT" -> "ABANDONED";
                default -> "NORMAL";
            };
        }
        boolean bothAbsent = "ABANDONED_BOTH_ABSENT".equals(m.status())
                || ("ABANDONED".equals(effectiveResultType) && m.winnerTeamId() == null
                        && homeFigures.legalBalls() == 0 && awayFigures.legalBalls() == 0);
        return new OfficialMatchResult(m.id(), m.homeTeamId(), m.awayTeamId(), m.winnerTeamId(),
                effectiveResultType, bothAbsent,
                homeFigures.runs(), homeFigures.legalBalls(),
                homeLineupSize > 0 && homeFigures.wickets() >= homeLineupSize, oversAllotted,
                awayFigures.runs(), awayFigures.legalBalls(),
                awayLineupSize > 0 && awayFigures.wickets() >= awayLineupSize, oversAllotted);
    }

    private MatchFigures figuresFor(UUID tid, UUID matchId, String innings) {
        List<DeliveryRow> rows = deliveries.byMatchAndInnings(tid, matchId, innings);
        return CorrectionImpact.recalculate(rows.stream().map(ScoringService::toBall).toList());
    }

    private List<UUID> parseUuidList(String jsonStr) {
        @SuppressWarnings("unchecked")
        List<String> raw = json.readValue(jsonStr, List.class);
        return raw.stream().map(UUID::fromString).toList();
    }

    private static String fingerprint(List<OfficialMatchResult> results) {
        String joined = results.stream()
                .sorted(Comparator.comparing(r -> r.matchId().toString()))
                .map(r -> r.matchId() + "|" + r.resultType() + "|" + r.winnerTeamId() + "|" + r.bothTeamsAbsent()
                        + "|" + r.teamARuns() + "|" + r.teamALegalBallsFaced() + "|" + r.teamAAllOut()
                        + "|" + r.teamBRuns() + "|" + r.teamBLegalBallsFaced() + "|" + r.teamBAllOut())
                .collect(Collectors.joining(";"));
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(joined.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/standings/rules/DinicFlow.java -->
### `app/src/main/java/com/bolibazz/standings/rules/DinicFlow.java`
```java
package com.bolibazz.standings.rules;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Dinic max-flow solver used by {@link QualificationOutlookEngine} for subgraph feasibility. */
final class DinicFlow {

    private static final class Edge {
        final int to;
        final int rev;
        int cap;

        Edge(int to, int rev, int cap) {
            this.to = to;
            this.rev = rev;
            this.cap = cap;
        }
    }

    private final List<List<Edge>> adj;
    private final int[] level;
    private final int[] ptr;

    DinicFlow(int n) {
        adj = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            adj.add(new ArrayList<>());
        }
        level = new int[n];
        ptr = new int[n];
    }

    void addEdge(int from, int to, int cap) {
        Edge fwd = new Edge(to, adj.get(to).size(), cap);
        Edge rev = new Edge(from, adj.get(from).size(), 0);
        adj.get(from).add(fwd);
        adj.get(to).add(rev);
    }

    int maxFlow(int s, int t) {
        int flow = 0;
        int[] q = new int[adj.size()];
        while (bfs(s, t, q)) {
            Arrays.fill(ptr, 0);
            int pushed;
            while ((pushed = dfs(s, t, Integer.MAX_VALUE)) > 0) {
                flow += pushed;
            }
        }
        return flow;
    }

    private boolean bfs(int s, int t, int[] q) {
        Arrays.fill(level, -1);
        level[s] = 0;
        int head = 0;
        int tail = 0;
        q[tail++] = s;
        while (head < tail) {
            int v = q[head++];
            for (Edge e : adj.get(v)) {
                if (e.cap > 0 && level[e.to] == -1) {
                    level[e.to] = level[v] + 1;
                    q[tail++] = e.to;
                }
            }
        }
        return level[t] != -1;
    }

    private int dfs(int v, int t, int pushed) {
        if (pushed == 0 || v == t) {
            return pushed;
        }
        List<Edge> edges = adj.get(v);
        for (; ptr[v] < edges.size(); ptr[v]++) {
            Edge e = edges.get(ptr[v]);
            if (level[v] + 1 != level[e.to] || e.cap == 0) {
                continue;
            }
            int tr = dfs(e.to, t, Math.min(pushed, e.cap));
            if (tr > 0) {
                e.cap -= tr;
                adj.get(e.to).get(e.rev).cap += tr;
                return tr;
            }
        }
        return 0;
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/standings/rules/LeaderboardCalculator.java -->
### `app/src/main/java/com/bolibazz/standings/rules/LeaderboardCalculator.java`
```java
package com.bolibazz.standings.rules;

import com.bolibazz.scoring.rules.Ball;
import com.bolibazz.scoring.rules.Control;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Pure-Java tournament leaderboards and match-level player scorecards (BR-LDR-01 to 05, C-48, P-18, P-19, A-07).
 * No Spring or SQL.
 */
public final class LeaderboardCalculator {

    private LeaderboardCalculator() {
    }

    public record MvpConfig(int pointsPerRun, int pointsPerWicket, int pointsPerDot) {
        public static MvpConfig defaults() {
            return new MvpConfig(1, 12, 1);
        }
    }

    public record PlayerIdentity(UUID squadMemberId, String name, UUID teamId, String teamName) {
    }

    public record MatchBallInput(
            UUID matchId,
            String matchLabel,
            String stage,
            String resultType,
            List<Ball> mainInningsDeliveries
    ) {
    }

    public record PlayerMatchLine(
            UUID matchId,
            String matchLabel,
            int runs,
            int ballsFaced,
            int ones,
            int twos,
            boolean out,
            String dismissalSummary,
            int legalBallsBowled,
            int runsConceded,
            int wickets,
            int dots,
            int wides,
            int noBalls,
            int mvpPoints
    ) {
    }

    public record BattingLeaderRow(
            int rank,
            UUID squadMemberId,
            String playerName,
            UUID teamId,
            String teamName,
            int matches,
            int runs,
            int ballsFaced,
            int ones,
            int twos,
            double strikeRate,
            List<PlayerMatchLine> matchLines
    ) {
    }

    public record BowlingLeaderRow(
            int rank,
            UUID squadMemberId,
            String playerName,
            UUID teamId,
            String teamName,
            int matches,
            int wickets,
            int legalBalls,
            int runsConceded,
            int dots,
            int wides,
            int noBalls,
            double economy,
            List<PlayerMatchLine> matchLines
    ) {
    }

    public record MvpLeaderRow(
            int rank,
            UUID squadMemberId,
            String playerName,
            UUID teamId,
            String teamName,
            int matches,
            int mvpPoints,
            int runs,
            int wickets,
            int dots,
            List<PlayerMatchLine> matchLines
    ) {
    }

    public record TopPerformer(UUID squadMemberId, String playerName, UUID teamId, String teamName,
                               int mvpPoints, int runs, int wickets, int dots) {
    }

    public record MatchPlayerCards(
            List<MatchBatterLine> batters,
            List<MatchBowlerLine> bowlers,
            TopPerformer topPerformer
    ) {
    }

    public record MatchBatterLine(UUID squadMemberId, String playerName, UUID teamId, int runs, int ballsFaced,
                                  int ones, int twos, boolean out, String dismissalSummary) {
    }

    public record MatchBowlerLine(UUID squadMemberId, String playerName, UUID teamId, int legalBalls,
                                  int runsConceded, int wickets, int wides, int noBalls, int dots) {
    }

    public record Leaderboards(
            List<BattingLeaderRow> mostRuns,
            List<BowlingLeaderRow> mostWickets,
            List<MvpLeaderRow> mvp
    ) {
    }

    public static Leaderboards calculate(
            List<MatchBallInput> officialMatches,
            Map<UUID, PlayerIdentity> players,
            MvpConfig mvpConfig) {
        Map<UUID, List<PlayerMatchLine>> linesByPlayer = new HashMap<>();

        for (MatchBallInput match : officialMatches) {
            // BR-LDR-03: walkovers and both-absent abandonments have no ball figures; Super Overs excluded.
            if ("WALKOVER".equals(match.resultType())) {
                continue;
            }
            Map<UUID, PlayerMatchAccumulator> perPlayer = accumulateMatch(match.mainInningsDeliveries(), mvpConfig);
            for (Map.Entry<UUID, PlayerMatchAccumulator> e : perPlayer.entrySet()) {
                linesByPlayer.computeIfAbsent(e.getKey(), k -> new ArrayList<>())
                        .add(e.getValue().toLine(match.matchId(), match.matchLabel()));
            }
        }

        List<BattingLeaderRow> batting = new ArrayList<>();
        List<BowlingLeaderRow> bowling = new ArrayList<>();
        List<MvpLeaderRow> mvp = new ArrayList<>();

        for (Map.Entry<UUID, List<PlayerMatchLine>> e : linesByPlayer.entrySet()) {
            UUID pid = e.getKey();
            PlayerIdentity id = players.get(pid);
            if (id == null) {
                continue;
            }
            List<PlayerMatchLine> lines = List.copyOf(e.getValue());
            int runs = lines.stream().mapToInt(PlayerMatchLine::runs).sum();
            int balls = lines.stream().mapToInt(PlayerMatchLine::ballsFaced).sum();
            int ones = lines.stream().mapToInt(PlayerMatchLine::ones).sum();
            int twos = lines.stream().mapToInt(PlayerMatchLine::twos).sum();
            int bowledBalls = lines.stream().mapToInt(PlayerMatchLine::legalBallsBowled).sum();
            int conceded = lines.stream().mapToInt(PlayerMatchLine::runsConceded).sum();
            int wickets = lines.stream().mapToInt(PlayerMatchLine::wickets).sum();
            int dots = lines.stream().mapToInt(PlayerMatchLine::dots).sum();
            int wides = lines.stream().mapToInt(PlayerMatchLine::wides).sum();
            int noBalls = lines.stream().mapToInt(PlayerMatchLine::noBalls).sum();
            int mvpPts = lines.stream().mapToInt(PlayerMatchLine::mvpPoints).sum();
            double sr = balls == 0 ? 0.0 : (runs * 100.0) / balls;
            double econ = bowledBalls == 0 ? Double.MAX_VALUE : conceded / (bowledBalls / 6.0);

            if (runs > 0 || balls > 0) {
                batting.add(new BattingLeaderRow(0, pid, id.name(), id.teamId(), id.teamName(),
                        lines.size(), runs, balls, ones, twos, sr, lines));
            }
            if (wickets > 0 || bowledBalls > 0 || wides > 0 || noBalls > 0) {
                bowling.add(new BowlingLeaderRow(0, pid, id.name(), id.teamId(), id.teamName(),
                        lines.size(), wickets, bowledBalls, conceded, dots, wides, noBalls,
                        bowledBalls == 0 ? 0.0 : econ, lines));
            }
            if (mvpPts > 0 || runs > 0 || wickets > 0 || dots > 0) {
                mvp.add(new MvpLeaderRow(0, pid, id.name(), id.teamId(), id.teamName(),
                        lines.size(), mvpPts, runs, wickets, dots, lines));
            }
        }

        // P-18: Most runs ties -> higher strike rate, then fewer balls faced.
        batting.sort(Comparator.comparingInt(BattingLeaderRow::runs).reversed()
                .thenComparing(Comparator.comparingDouble(BattingLeaderRow::strikeRate).reversed())
                .thenComparingInt(BattingLeaderRow::ballsFaced)
                .thenComparing(BattingLeaderRow::playerName, String.CASE_INSENSITIVE_ORDER));
        List<BattingLeaderRow> rankedBatting = new ArrayList<>(batting.size());
        for (int i = 0; i < batting.size(); i++) {
            BattingLeaderRow r = batting.get(i);
            rankedBatting.add(new BattingLeaderRow(i + 1, r.squadMemberId(), r.playerName(), r.teamId(),
                    r.teamName(), r.matches(), r.runs(), r.ballsFaced(), r.ones(), r.twos(), r.strikeRate(), r.matchLines()));
        }

        // P-18: Most wickets ties -> lower economy (among bowlers who bowled legal balls), then fewer runs conceded.
        bowling.sort(Comparator.comparingInt(BowlingLeaderRow::wickets).reversed()
                .thenComparingDouble(r -> r.legalBalls() == 0 ? Double.MAX_VALUE : r.economy())
                .thenComparingInt(BowlingLeaderRow::runsConceded)
                .thenComparing(BowlingLeaderRow::playerName, String.CASE_INSENSITIVE_ORDER));
        List<BowlingLeaderRow> rankedBowling = new ArrayList<>(bowling.size());
        for (int i = 0; i < bowling.size(); i++) {
            BowlingLeaderRow r = bowling.get(i);
            rankedBowling.add(new BowlingLeaderRow(i + 1, r.squadMemberId(), r.playerName(), r.teamId(),
                    r.teamName(), r.matches(), r.wickets(), r.legalBalls(), r.runsConceded(), r.dots(),
                    r.wides(), r.noBalls(), r.economy(), r.matchLines()));
        }

        // P-18: Equal MVP points share a rank (1, 1, 3, ...).
        mvp.sort(Comparator.comparingInt(MvpLeaderRow::mvpPoints).reversed()
                .thenComparing(MvpLeaderRow::playerName, String.CASE_INSENSITIVE_ORDER));
        List<MvpLeaderRow> rankedMvp = new ArrayList<>(mvp.size());
        int currentRank = 1;
        for (int i = 0; i < mvp.size(); i++) {
            if (i > 0 && mvp.get(i).mvpPoints() < mvp.get(i - 1).mvpPoints()) {
                currentRank = i + 1;
            }
            MvpLeaderRow r = mvp.get(i);
            rankedMvp.add(new MvpLeaderRow(currentRank, r.squadMemberId(), r.playerName(), r.teamId(),
                    r.teamName(), r.matches(), r.mvpPoints(), r.runs(), r.wickets(), r.dots(), r.matchLines()));
        }

        return new Leaderboards(rankedBatting, rankedBowling, rankedMvp);
    }

    /** Full batting/bowling card (A-07) + Top performer (P-19/AC-LDR-06) for a single match. */
    public static MatchPlayerCards matchCards(
            List<Ball> mainInningsDeliveries,
            Map<UUID, PlayerIdentity> players,
            MvpConfig mvpConfig,
            boolean includeTopPerformer) {
        Map<UUID, PlayerMatchAccumulator> acc = accumulateMatch(mainInningsDeliveries, mvpConfig);
        List<MatchBatterLine> batters = new ArrayList<>();
        List<MatchBowlerLine> bowlers = new ArrayList<>();
        TopPerformer top = null;

        for (Map.Entry<UUID, PlayerMatchAccumulator> e : acc.entrySet()) {
            UUID pid = e.getKey();
            PlayerIdentity id = players.get(pid);
            String name = id != null ? id.name() : "";
            UUID teamId = id != null ? id.teamId() : null;
            String teamName = id != null ? id.teamName() : "";
            PlayerMatchAccumulator a = e.getValue();

            if (a.batted) {
                batters.add(new MatchBatterLine(pid, name, teamId, a.runs, a.ballsFaced, a.ones, a.twos,
                        a.out, a.dismissalSummary));
            }
            if (a.bowledBalls > 0 || a.wides > 0 || a.noBalls > 0 || a.wickets > 0) {
                bowlers.add(new MatchBowlerLine(pid, name, teamId, a.bowledBalls, a.runsConceded, a.wickets,
                        a.wides, a.noBalls, a.dots));
            }
            if (includeTopPerformer && a.mvpPoints(mvpConfig) > 0) {
                int pts = a.mvpPoints(mvpConfig);
                if (top == null || pts > top.mvpPoints()
                        || (pts == top.mvpPoints() && a.runs > top.runs())) {
                    top = new TopPerformer(pid, name, teamId, teamName, pts, a.runs, a.wickets, a.dots);
                }
            }
        }
        return new MatchPlayerCards(batters, bowlers, top);
    }

    private static Map<UUID, PlayerMatchAccumulator> accumulateMatch(List<Ball> deliveries, MvpConfig mvpConfig) {
        List<Ball> sorted = deliveries.stream()
                .filter(b -> !b.voided())
                .filter(b -> "1".equals(b.innings()) || "2".equals(b.innings()))
                .sorted(Comparator.comparing(Ball::innings).thenComparingInt(Ball::sequence))
                .toList();

        Map<UUID, PlayerMatchAccumulator> map = new LinkedHashMap<>();
        for (Ball b : sorted) {
            if (b.strikerId() != null) {
                PlayerMatchAccumulator striker = map.computeIfAbsent(b.strikerId(), k -> new PlayerMatchAccumulator());
                striker.batted = true;
                striker.runs += b.runsBatter();
                if (b.control() != Control.WIDE) {
                    striker.ballsFaced++;
                }
                if (b.control() == Control.ONE && b.runsBatter() == 1) {
                    striker.ones++;
                } else if (b.control() == Control.TWO && b.runsBatter() == 2) {
                    striker.twos++;
                }
            }
            if (b.nonStrikerId() != null) {
                map.computeIfAbsent(b.nonStrikerId(), k -> new PlayerMatchAccumulator()).batted = true;
            }
            if (b.isWicket() && b.dismissedSquadMemberId() != null) {
                PlayerMatchAccumulator dismissed = map.computeIfAbsent(
                        b.dismissedSquadMemberId(), k -> new PlayerMatchAccumulator());
                dismissed.batted = true;
                dismissed.out = true;
                dismissed.dismissalSummary = formatDismissal(b.dismissalType());
            }
            if (b.bowlerId() != null) {
                PlayerMatchAccumulator bowler = map.computeIfAbsent(b.bowlerId(), k -> new PlayerMatchAccumulator());
                if (b.legal()) {
                    bowler.bowledBalls++;
                }
                bowler.runsConceded += b.totalRuns();
                if (b.control() == Control.DOT) {
                    bowler.dots++;
                } else if (b.control() == Control.WIDE) {
                    bowler.wides++;
                } else if (b.control() == Control.NO_BALL) {
                    bowler.noBalls++;
                }
                if (b.isWicket() && !"RUN_OUT".equals(b.dismissalType())) {
                    bowler.wickets++;
                }
            }
        }
        for (PlayerMatchAccumulator a : map.values()) {
            a.cachedMvp = a.mvpPoints(mvpConfig);
        }
        return map;
    }

    private static String formatDismissal(String type) {
        if (type == null) {
            return "Out";
        }
        return switch (type) {
            case "BOX_OUT" -> "Box out";
            case "RUN_OUT" -> "Run out";
            case "STUMPED_WIDE" -> "Stumped (wide)";
            default -> type;
        };
    }

    private static final class PlayerMatchAccumulator {
        boolean batted;
        int runs;
        int ballsFaced;
        int ones;
        int twos;
        boolean out;
        String dismissalSummary;
        int bowledBalls;
        int runsConceded;
        int wickets;
        int dots;
        int wides;
        int noBalls;
        int cachedMvp;

        int mvpPoints(MvpConfig c) {
            return runs * c.pointsPerRun() + wickets * c.pointsPerWicket() + dots * c.pointsPerDot();
        }

        PlayerMatchLine toLine(UUID matchId, String matchLabel) {
            return new PlayerMatchLine(matchId, matchLabel, runs, ballsFaced, ones, twos, out, dismissalSummary,
                    bowledBalls, runsConceded, wickets, dots, wides, noBalls, cachedMvp);
        }
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/standings/rules/OutlookExplanations.java -->
### `app/src/main/java/com/bolibazz/standings/rules/OutlookExplanations.java`
```java
package com.bolibazz.standings.rules;

import com.bolibazz.standings.rules.QualificationOutlookEngine.NrrMarginHint;
import com.bolibazz.standings.rules.StandingsEngine.DetailedTeamRow;
import com.bolibazz.standings.rules.StandingsEngine.PointsConfig;
import com.bolibazz.tournament.rules.Rules.Format;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Human-readable explanations, other-match dependencies, and P-20 NRR margin hints for {@link QualificationOutlookEngine}. */
final class OutlookExplanations {

    private OutlookExplanations() {
    }

    static Integer computeWinsNeeded(
            int x, int n, int cutoff, int[] curPts, int[] curWins, int[] rank, String[] tiedGroup,
            int[] remCount, List<int[]> edges, PointsConfig cfg, List<String> tieBreakers) {
        int rem = remCount[x];
        for (int w = 1; w <= rem; w++) {
            if (QualificationOutlookEngine.isTeamGuaranteedWithFixedResults(x, w, rem - w, n, cutoff, curPts, curWins,
                    rank, tiedGroup, remCount, edges, cfg, tieBreakers)) {
                return w;
            }
        }
        return null;
    }

    static boolean isNrrRelevant(int x, int n, int[] curPts, int[] remCount, PointsConfig cfg, List<String> tieBreakers) {
        if (!tieBreakers.contains("NRR")) {
            return false;
        }
        int xMax = curPts[x] + remCount[x] * cfg.win();
        int xMin = curPts[x] + remCount[x] * cfg.loss();
        for (int y = 0; y < n; y++) {
            if (y == x) {
                continue;
            }
            int yMin = curPts[y] + remCount[y] * cfg.loss();
            int yMax = curPts[y] + remCount[y] * cfg.win();
            if (Math.max(xMin, yMin) <= Math.min(xMax, yMax)) {
                return true;
            }
        }
        return false;
    }

    static List<String> computeDependencies(
            int x, int n, int cutoff, int[] curPts, int[] curWins, int[] rank, String[] tiedGroup,
            int[] remCount, List<int[]> edges, PointsConfig cfg, List<String> tieBreakers,
            List<DetailedTeamRow> rows, Map<UUID, String> teamNames) {
        List<String> deps = new ArrayList<>();
        if (edges.size() <= 10) {
            for (int mIdx = 0; mIdx < edges.size(); mIdx++) {
                int[] e = edges.get(mIdx);
                if (e[0] == x || e[1] == x) {
                    continue;
                }
                String nameA = nameOf(rows.get(e[0]).summary().teamId(), teamNames);
                String nameB = nameOf(rows.get(e[1]).summary().teamId(), teamNames);

                int[] ptsA = Arrays.copyOf(curPts, n);
                int[] winsA = Arrays.copyOf(curWins, n);
                ptsA[e[0]] += cfg.win();
                ptsA[e[1]] += cfg.loss();
                winsA[e[0]]++;

                int[] ptsB = Arrays.copyOf(curPts, n);
                int[] winsB = Arrays.copyOf(curWins, n);
                ptsB[e[1]] += cfg.win();
                ptsB[e[0]] += cfg.loss();
                winsB[e[1]]++;

                List<int[]> rest = new ArrayList<>(edges.size() - 1);
                int[] remRest = Arrays.copyOf(remCount, n);
                remRest[e[0]]--;
                remRest[e[1]]--;
                for (int k = 0; k < edges.size(); k++) {
                    if (k != mIdx) {
                        rest.add(edges.get(k));
                    }
                }
                boolean aCan = QualificationOutlookEngine.canTeamQualify(x, n, cutoff, ptsA, winsA, rank, tiedGroup,
                        remRest, rest, cfg, tieBreakers);
                boolean bCan = QualificationOutlookEngine.canTeamQualify(x, n, cutoff, ptsB, winsB, rank, tiedGroup,
                        remRest, rest, cfg, tieBreakers);
                boolean aGuar = QualificationOutlookEngine.isTeamGuaranteed(x, n, cutoff, ptsA, winsA, rank, tiedGroup,
                        remRest, rest, cfg, tieBreakers);
                boolean bGuar = QualificationOutlookEngine.isTeamGuaranteed(x, n, cutoff, ptsB, winsB, rank, tiedGroup,
                        remRest, rest, cfg, tieBreakers);

                if (aCan && !bCan) {
                    deps.add("Needs " + nameA + " to beat " + nameB);
                } else if (bCan && !aCan) {
                    deps.add("Needs " + nameB + " to beat " + nameA);
                } else if (aGuar && !bGuar) {
                    deps.add("Benefits if " + nameA + " beats " + nameB);
                } else if (bGuar && !aGuar) {
                    deps.add("Benefits if " + nameB + " beats " + nameA);
                }
            }
        }
        return deps;
    }

    /**
     * P-20 / AC-QUA-07: computes the margin needed in team {@code x}'s next match against a standard reference
     * score ({@code 10 * oversPerSide}, e.g. 50 runs in 5 overs) to pass the current cut-off rival's NRR.
     */
    static NrrMarginHint computeNrrHint(int x, List<DetailedTeamRow> rows, int oversPerSide, int cutoff) {
        if (oversPerSide <= 0) {
            return null;
        }
        TeamStandingsRow team = rows.get(x).summary();
        int maxBalls = oversPerSide * 6;
        int refScore = 10 * oversPerSide;

        double targetNrr = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < rows.size(); i++) {
            if (i == x) {
                continue;
            }
            TeamStandingsRow other = rows.get(i).summary();
            if (rows.get(i).rank() <= cutoff + 1 && other.nrr() > team.nrr()) {
                targetNrr = Math.max(targetNrr, other.nrr());
            }
        }
        if (targetNrr == Double.NEGATIVE_INFINITY) {
            return null;
        }

        int minMargin = -1;
        for (int margin = 1; margin <= refScore; margin++) {
            int conceded = refScore - margin;
            double newNrr = nrrWithAdded(team, refScore, maxBalls, conceded, maxBalls);
            if (newNrr > targetNrr) {
                minMargin = margin;
                break;
            }
        }
        if (minMargin == -1) {
            minMargin = refScore;
        }

        int maxChaseBalls = -1;
        for (int balls = maxBalls; balls >= 1; balls--) {
            double newNrr = nrrWithAdded(team, refScore + 1, balls, refScore, maxBalls);
            if (newNrr > targetNrr) {
                maxChaseBalls = balls;
                break;
            }
        }
        String chaseOvers = maxChaseBalls <= 0 ? "0.1" : (maxChaseBalls / 6) + "." + (maxChaseBalls % 6);
        return new NrrMarginHint(refScore, minMargin, chaseOvers);
    }

    private static double nrrWithAdded(
            TeamStandingsRow t, int addForRuns, int addForBalls, int addAgainstRuns, int addAgainstBalls) {
        double forRate = (t.runsFor() + addForRuns) / ((t.ballsFor() + addForBalls) / 6.0);
        double againstRate = (t.runsAgainst() + addAgainstRuns) / ((t.ballsAgainst() + addAgainstBalls) / 6.0);
        return forRate - againstRate;
    }

    static String buildSummary(
            Format format, int cutoff, int rem, Integer winsNeeded, boolean mayComeDownToNrr,
            List<String> dependencies) {
        List<String> parts = new ArrayList<>();
        if (winsNeeded != null) {
            parts.add("Win " + winsNeeded + " of " + rem + " remaining to "
                    + (format == Format.LEAGUE ? "win the league." : "qualify for sure."));
        } else {
            parts.add("Cannot guarantee top " + cutoff + " on points alone.");
        }
        if (!dependencies.isEmpty()) {
            parts.add(String.join("; ", dependencies) + ".");
        }
        if (mayComeDownToNrr) {
            parts.add("May come down to NRR.");
        }
        return String.join(" ", parts);
    }

    private static String nameOf(UUID id, Map<UUID, String> names) {
        return names == null ? id.toString() : names.getOrDefault(id, id.toString());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/standings/rules/QualificationOutlookEngine.java -->
### `app/src/main/java/com/bolibazz/standings/rules/QualificationOutlookEngine.java`
```java
package com.bolibazz.standings.rules;

import com.bolibazz.standings.rules.StandingsEngine;
import com.bolibazz.standings.rules.StandingsEngine.DetailedStandings;
import com.bolibazz.standings.rules.StandingsEngine.DetailedTeamRow;
import com.bolibazz.standings.rules.StandingsEngine.PointsConfig;
import com.bolibazz.standings.rules.TeamStandingsRow;
import com.bolibazz.tournament.rules.Rules.Format;
import com.bolibazz.tournament.rules.Rules.PlayoffFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pure-Java qualification outlook engine (BR-QUA-01 to 08, C-49, P-20, P-21, E-50 to E-52).
 * Uses a max-flow / subgraph-feasibility solver so 32-team double round-robins (992 matches, C-63) evaluate in
 * milliseconds instead of exponential brute force. No Spring or SQL.
 */
public final class QualificationOutlookEngine {

    private QualificationOutlookEngine() {
    }

    public enum OutlookStatus {
        QUALIFIED,
        IN_CONTENTION,
        ELIMINATED,
        MAY_NEED_DRAW
    }

    public record RemainingMatch(UUID matchId, UUID teamAId, UUID teamBId) {
    }

    public record NrrMarginHint(int referenceScore, int minWinMarginRuns, String chaseWithinOvers) {
    }

    public record TeamOutlook(
            UUID teamId,
            OutlookStatus status,
            String statusLabel,
            int currentPoints,
            int remainingMatches,
            int maxPossiblePoints,
            Integer winsNeededToGuarantee,
            boolean mayComeDownToNrr,
            String summary,
            List<String> dependencies,
            NrrMarginHint nrrMarginHint
    ) {
    }

    public record OutlookReport(
            boolean active,
            String inactiveReason,
            int officialMatches,
            int totalMatches,
            int requiredMatches,
            int cutoff,
            List<TeamOutlook> teams
    ) {
    }

    public static OutlookReport evaluate(
            Format format,
            PlayoffFormat playoffFormat,
            int outlookThresholdPct,
            int oversPerSide,
            PointsConfig pointsConfig,
            List<String> tieBreakers,
            DetailedStandings currentStandings,
            List<RemainingMatch> remainingMatches,
            int totalLeagueMatches,
            int officialLeagueMatches,
            Map<UUID, String> teamNames) {
        if (format == Format.KNOCKOUT) {
            return new OutlookReport(false, "Knockout bracket shows each team's route.",
                    officialLeagueMatches, totalLeagueMatches, 0, 0, List.of());
        }
        int required = (int) Math.ceil(totalLeagueMatches * (outlookThresholdPct / 100.0));
        if (totalLeagueMatches == 0 || officialLeagueMatches < required) {
            return new OutlookReport(false,
                    "Qualification outlook opens once " + required + " of " + totalLeagueMatches
                            + " league matches are Official (" + officialLeagueMatches + " Official so far).",
                    officialLeagueMatches, totalLeagueMatches, required, 0, List.of());
        }

        int cutoff = format == Format.LEAGUE ? 1 : (playoffFormat == PlayoffFormat.TOP2 ? 2 : 4);
        List<DetailedTeamRow> rows = currentStandings.rows();
        int n = rows.size();
        if (n < cutoff) {
            return new OutlookReport(false, "Not enough teams for outlook.", officialLeagueMatches, totalLeagueMatches,
                    required, cutoff, List.of());
        }

        Map<UUID, Integer> idxById = new HashMap<>();
        for (int i = 0; i < n; i++) {
            idxById.put(rows.get(i).summary().teamId(), i);
        }

        int[] curPts = new int[n];
        int[] curWins = new int[n];
        int[] rank = new int[n];
        String[] tiedGroup = new String[n];
        for (int i = 0; i < n; i++) {
            TeamStandingsRow s = rows.get(i).summary();
            curPts[i] = s.points();
            curWins[i] = s.won();
            rank[i] = rows.get(i).rank();
            tiedGroup[i] = rows.get(i).drawApplied() ? null : rows.get(i).tiedGroupKey();
        }

        List<int[]> edges = new ArrayList<>(remainingMatches.size());
        int[] remCount = new int[n];
        for (RemainingMatch rm : remainingMatches) {
            Integer a = idxById.get(rm.teamAId());
            Integer b = idxById.get(rm.teamBId());
            if (a != null && b != null && !a.equals(b)) {
                edges.add(new int[]{a, b});
                remCount[a]++;
                remCount[b]++;
            }
        }

        boolean hasUnresolvedCutoffTie = StandingsEngine.hasUnresolvedCutoffTie(currentStandings, cutoff);
        String cutoffTiedKey = null;
        if (hasUnresolvedCutoffTie && cutoff - 1 < rows.size()) {
            // Identify the tied group spanning or inside the cut-off boundary when all matches are done.
            for (int i = 0; i < Math.min(cutoff, rows.size()); i++) {
                if (tiedGroup[i] != null) {
                    cutoffTiedKey = tiedGroup[i];
                }
            }
        }

        List<TeamOutlook> outlooks = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            UUID tid = rows.get(i).summary().teamId();
            int rem = remCount[i];
            int maxPts = curPts[i] + rem * pointsConfig.win();

            if (edges.isEmpty()) {
                if (cutoffTiedKey != null && cutoffTiedKey.equals(tiedGroup[i])) {
                    outlooks.add(new TeamOutlook(tid, OutlookStatus.MAY_NEED_DRAW, "May need a draw",
                            curPts[i], 0, curPts[i], null, false,
                            "Level on every criterion at the cut-off; organizer must record a random draw.",
                            List.of(), null));
                } else if (rank[i] <= cutoff && (i < cutoff || tiedGroup[i] == null)) {
                    String label = format == Format.LEAGUE ? "Champions" : "Qualified";
                    outlooks.add(new TeamOutlook(tid, OutlookStatus.QUALIFIED, label,
                            curPts[i], 0, curPts[i], 0, false,
                            format == Format.LEAGUE ? "Finished 1st in the league." : "Qualified for the playoffs.",
                            List.of(), null));
                } else {
                    String label = format == Format.LEAGUE ? "Can't finish 1st" : "Eliminated";
                    outlooks.add(new TeamOutlook(tid, OutlookStatus.ELIMINATED, label,
                            curPts[i], 0, curPts[i], null, false,
                            "Finished outside the top " + cutoff + ".", List.of(), null));
                }
                continue;
            }

            boolean canQualify = canTeamQualify(i, n, cutoff, curPts, curWins, rank, tiedGroup, remCount,
                    edges, pointsConfig, tieBreakers);
            if (!canQualify) {
                String label = format == Format.LEAGUE ? "Can't finish 1st" : "Eliminated";
                outlooks.add(new TeamOutlook(tid, OutlookStatus.ELIMINATED, label,
                        curPts[i], rem, maxPts, null, false,
                        "Cannot finish in the top " + cutoff + " even by winning all remaining matches.",
                        List.of(), null));
                continue;
            }

            boolean guaranteed = isTeamGuaranteed(i, n, cutoff, curPts, curWins, rank, tiedGroup, remCount,
                    edges, pointsConfig, tieBreakers);
            if (guaranteed) {
                String label = format == Format.LEAGUE ? "Champions" : "Qualified";
                outlooks.add(new TeamOutlook(tid, OutlookStatus.QUALIFIED, label,
                        curPts[i], rem, maxPts, 0, false,
                        "Guaranteed a top-" + cutoff + " finish regardless of remaining results.",
                        List.of(), null));
                continue;
            }

            // Team is IN_CONTENTION.
            Integer winsNeeded = OutlookExplanations.computeWinsNeeded(i, n, cutoff, curPts, curWins, rank, tiedGroup,
                    remCount, edges, pointsConfig, tieBreakers);
            boolean mayComeDownToNrr = OutlookExplanations.isNrrRelevant(i, n, curPts, remCount, pointsConfig, tieBreakers);
            List<String> dependencies = OutlookExplanations.computeDependencies(i, n, cutoff, curPts, curWins, rank,
                    tiedGroup, remCount, edges, pointsConfig, tieBreakers, rows, teamNames);
            NrrMarginHint nrrHint = mayComeDownToNrr
                    ? OutlookExplanations.computeNrrHint(i, rows, oversPerSide, cutoff)
                    : null;
            String summary = OutlookExplanations.buildSummary(format, cutoff, rem, winsNeeded, mayComeDownToNrr,
                    dependencies);
            String label = format == Format.LEAGUE ? "Can still finish 1st" : "In contention";
            outlooks.add(new TeamOutlook(tid, OutlookStatus.IN_CONTENTION, label,
                    curPts[i], rem, maxPts, winsNeeded, mayComeDownToNrr, summary, dependencies, nrrHint));
        }

        return new OutlookReport(true, null, officialLeagueMatches, totalLeagueMatches, required, cutoff, outlooks);
    }

    // ------------------------------------------------------------------------- Exact Solver Core

    static boolean canTeamQualify(
            int x, int n, int cutoff, int[] curPts, int[] curWins, int[] rank, String[] tiedGroup,
            int[] remCount, List<int[]> edges, PointsConfig cfg, List<String> tieBreakers) {
        int[] basePts = Arrays.copyOf(curPts, n);
        int xRem = remCount[x];
        int xMaxPts = curPts[x] + xRem * cfg.win();
        int xMaxWins = curWins[x] + xRem;
        basePts[x] = xMaxPts;

        List<int[]> otherEdges = new ArrayList<>();
        int[] otherRem = new int[n];
        for (int[] e : edges) {
            if (e[0] == x) {
                basePts[e[1]] += cfg.loss();
            } else if (e[1] == x) {
                basePts[e[0]] += cfg.loss();
            } else {
                otherEdges.add(e);
                otherRem[e[0]]++;
                otherRem[e[1]]++;
            }
        }

        boolean nrrEnabled = tieBreakers.contains("NRR");
        boolean winsBeforeNrr = indexOf(tieBreakers, "WINS") < indexOf(tieBreakers, "NRR");
        int[] ceiling = new int[n];
        boolean[] alreadyUncapped = new boolean[n];
        alreadyUncapped[x] = true;
        int lockedAhead = 0;
        List<Integer> canExceed = new ArrayList<>();

        for (int y = 0; y < n; y++) {
            if (y == x) {
                continue;
            }
            boolean xCanBeatYOnTie;
            if (xRem == 0 && otherRem[y] == 0) {
                xCanBeatYOnTie = rank[x] < rank[y]
                        || (tiedGroup[x] != null && tiedGroup[x].equals(tiedGroup[y]));
            } else if (!nrrEnabled && winsBeforeNrr && curWins[y] > xMaxWins) {
                xCanBeatYOnTie = false;
            } else if (winsBeforeNrr && curWins[y] > xMaxWins) {
                xCanBeatYOnTie = false;
            } else {
                xCanBeatYOnTie = true;
            }
            ceiling[y] = xCanBeatYOnTie ? xMaxPts : xMaxPts - 1;
            if (basePts[y] + otherRem[y] * cfg.loss() > ceiling[y]) {
                lockedAhead++;
                alreadyUncapped[y] = true;
            } else if (basePts[y] + otherRem[y] * cfg.win() > ceiling[y]) {
                canExceed.add(y);
            }
        }

        int allowedPass = (cutoff - 1) - lockedAhead;
        if (allowedPass < 0) {
            return false;
        }
        if (canExceed.size() <= allowedPass) {
            return true;
        }

        int minTieOrNr = Math.min(cfg.tie(), cfg.noResult());
        boolean tieUsesLessTotal = (2 * minTieOrNr) < (cfg.win() + cfg.loss());
        return searchPassSubset(n, allowedPass, basePts, ceiling, otherRem, otherEdges, canExceed,
                alreadyUncapped, cfg.win(), minTieOrNr, cfg.loss(), tieUsesLessTotal);
    }

    private static boolean searchPassSubset(
            int n, int allowedPass, int[] basePts, int[] ceiling, int[] otherRem,
            List<int[]> otherEdges, List<Integer> canExceed, boolean[] alreadyUncapped,
            int winPts, int tiePts, int lossPts, boolean tieUsesLess) {
        int[] slack = new int[n];
        for (int i = 0; i < n; i++) {
            slack[i] = Math.max(0, ceiling[i] - basePts[i]);
        }

        // First check with only locked-ahead teams uncapped.
        int spread = winPts - lossPts;
        int deficitWithEmpty = flowDeficit(n, otherEdges, basePts, ceiling, otherRem, alreadyUncapped, winPts, lossPts);
        if (deficitWithEmpty == 0) {
            return true;
        }
        if (allowedPass == 0) {
            return false;
        }

        // Sort candidates by how much excess potential they could absorb when uncapped.
        List<Integer> ordered = new ArrayList<>(canExceed);
        ordered.sort((a, b) -> Integer.compare(
                otherRem[b] * spread - slack[b],
                otherRem[a] * spread - slack[a]));

        boolean[] uncapped = Arrays.copyOf(alreadyUncapped, n);
        return searchAllowedSubsets(0, 0, allowedPass, ordered, uncapped, n, otherEdges, basePts, ceiling,
                otherRem, winPts, tiePts, lossPts, tieUsesLess);
    }

    private static boolean searchAllowedSubsets(
            int startIdx, int chosen, int maxPass, List<Integer> ordered, boolean[] uncapped,
            int n, List<int[]> otherEdges, int[] basePts, int[] ceiling, int[] otherRem,
            int winPts, int tiePts, int lossPts, boolean tieUsesLess) {
        if (chosen == maxPass) {
            int def = flowDeficit(n, otherEdges, basePts, ceiling, otherRem, uncapped, winPts, lossPts);
            if (def == 0) {
                return true;
            }
            if (tieUsesLess) {
                return canSatisfyWithTieFallback(n, otherEdges, basePts, ceiling, uncapped, winPts, tiePts, lossPts);
            }
            return false;
        }
        // Limit branching on very wide 32-team candidates to top-excess candidates plus greedy completion.
        int limit = Math.min(ordered.size(), startIdx + (maxPass == 1 ? ordered.size() : 14));
        for (int idx = startIdx; idx < limit; idx++) {
            int team = ordered.get(idx);
            uncapped[team] = true;
            if (searchAllowedSubsets(idx + 1, chosen + 1, maxPass, ordered, uncapped, n, otherEdges, basePts,
                    ceiling, otherRem, winPts, tiePts, lossPts, tieUsesLess)) {
                return true;
            }
            uncapped[team] = false;
        }
        return false;
    }

    private static int flowDeficit(
            int n, List<int[]> otherEdges, int[] basePts, int[] ceiling, int[] otherRem,
            boolean[] uncapped, int winPts, int lossPts) {
        // Each edge (u,v) in otherEdges gives lossPts baseline to both u and v, plus spread = winPts - lossPts.
        int spread = winPts - lossPts;
        int[] remSlack = new int[n];
        for (int i = 0; i < n; i++) {
            if (!uncapped[i]) {
                int minTotal = basePts[i] + otherRem[i] * lossPts;
                if (minTotal > ceiling[i]) {
                    return Integer.MAX_VALUE / 2;
                }
                remSlack[i] = ceiling[i] - minTotal;
            }
        }
        int m = otherEdges.size();
        int source = 0;
        int sink = 1 + m + n;
        DinicFlow dinic = new DinicFlow(sink + 1);
        int totalNeeded = 0;
        for (int i = 0; i < m; i++) {
            int[] e = otherEdges.get(i);
            if (uncapped[e[0]] || uncapped[e[1]]) {
                // Any match touching an uncapped team can safely dump all spread onto that uncapped team!
                continue;
            }
            int mNode = 1 + i;
            dinic.addEdge(source, mNode, spread);
            dinic.addEdge(mNode, 1 + m + e[0], spread);
            dinic.addEdge(mNode, 1 + m + e[1], spread);
            totalNeeded += spread;
        }
        for (int i = 0; i < n; i++) {
            if (!uncapped[i] && remSlack[i] > 0) {
                dinic.addEdge(1 + m + i, sink, remSlack[i]);
            }
        }
        if (totalNeeded == 0) {
            return 0;
        }
        return totalNeeded - dinic.maxFlow(source, sink);
    }

    private static boolean canSatisfyWithTieFallback(
            int n, List<int[]> otherEdges, int[] basePts, int[] ceiling, boolean[] uncapped,
            int winPts, int tiePts, int lossPts) {
        // Greedy/relaxed check when 2*tiePts < winPts + lossPts: every capped-vs-capped match uses (tiePts, tiePts).
        int[] pts = Arrays.copyOf(basePts, n);
        for (int[] e : otherEdges) {
            if (uncapped[e[0]]) {
                pts[e[1]] += lossPts;
            } else if (uncapped[e[1]]) {
                pts[e[0]] += lossPts;
            } else {
                pts[e[0]] += tiePts;
                pts[e[1]] += tiePts;
            }
        }
        for (int i = 0; i < n; i++) {
            if (!uncapped[i] && pts[i] > ceiling[i]) {
                return false;
            }
        }
        return true;
    }

    static boolean isTeamGuaranteed(
            int x, int n, int cutoff, int[] curPts, int[] curWins, int[] rank, String[] tiedGroup,
            int[] remCount, List<int[]> edges, PointsConfig cfg, List<String> tieBreakers) {
        int xRem = remCount[x];
        return isTeamGuaranteedWithFixedResults(x, 0, xRem, n, cutoff, curPts, curWins, rank, tiedGroup,
                remCount, edges, cfg, tieBreakers);
    }

    static boolean isTeamGuaranteedWithFixedResults(
            int x, int xPlannedWins, int xPlannedLosses,
            int n, int cutoff, int[] curPts, int[] curWins, int[] rank, String[] tiedGroup,
            int[] remCount, List<int[]> edges, PointsConfig cfg, List<String> tieBreakers) {
        int[] basePts = Arrays.copyOf(curPts, n);
        int xRem = remCount[x];
        int xFinalPts = curPts[x] + xPlannedWins * cfg.win() + xPlannedLosses * cfg.loss();
        int xFinalWins = curWins[x] + xPlannedWins;
        basePts[x] = xFinalPts;

        // Worst-case assignment of x's own matches: x wins xPlannedWins against the weakest/least-relevant
        // opponents? Actually, for a true guarantee, ANY subset of xPlannedWins opponents could lose to x while
        // the remaining xPlannedLosses beat x. When xPlannedWins == 0 (the guaranteed check), ALL opponents beat x.
        List<int[]> otherEdges = new ArrayList<>();
        int[] otherRem = new int[n];
        List<Integer> xOpponents = new ArrayList<>();
        for (int[] e : edges) {
            if (e[0] == x) {
                xOpponents.add(e[1]);
            } else if (e[1] == x) {
                xOpponents.add(e[0]);
            } else {
                otherEdges.add(e);
                otherRem[e[0]]++;
                otherRem[e[1]]++;
            }
        }

        // If xPlannedWins == 0, every xOpponent gets +winPts deterministically.
        // If xPlannedWins > 0 (used only for winsNeededToGuarantee), adversary chooses which xPlannedLosses
        // opponents beat x (maximizing threats). Give worst-case opponents (highest cur+rem) the wins against x.
        if (xPlannedWins == 0) {
            for (int opp : xOpponents) {
                basePts[opp] += cfg.win();
            }
        } else {
            xOpponents.sort((a, b) -> Integer.compare(
                    curPts[b] + otherRem[b] * cfg.win(),
                    curPts[a] + otherRem[a] * cfg.win()));
            for (int idx = 0; idx < xOpponents.size(); idx++) {
                int opp = xOpponents.get(idx);
                basePts[opp] += idx < xPlannedLosses ? cfg.win() : cfg.loss();
            }
        }

        boolean winsBeforeNrr = indexOf(tieBreakers, "WINS") < indexOf(tieBreakers, "NRR");
        int alreadyAhead = 0;
        List<Integer> candidates = new ArrayList<>();
        Map<Integer, Integer> needMap = new HashMap<>();

        for (int y = 0; y < n; y++) {
            if (y == x) {
                continue;
            }
            boolean yCanBeatXOnTie;
            if (xRem == 0 && otherRem[y] == 0) {
                yCanBeatXOnTie = rank[y] < rank[x]
                        || (tiedGroup[x] != null && tiedGroup[x].equals(tiedGroup[y]));
            } else if (winsBeforeNrr && curWins[y] + otherRem[y] + (xPlannedLosses > 0 ? 1 : 0) < xFinalWins) {
                yCanBeatXOnTie = false;
            } else {
                yCanBeatXOnTie = true;
            }
            int threshold = yCanBeatXOnTie ? xFinalPts : xFinalPts + 1;
            int minPossibleY = basePts[y] + otherRem[y] * cfg.loss();
            if (minPossibleY >= threshold) {
                alreadyAhead++;
                continue;
            }
            int maxPossibleY = basePts[y] + otherRem[y] * cfg.win();
            if (maxPossibleY >= threshold) {
                int needSurplus = threshold - minPossibleY;
                needMap.put(y, needSurplus);
                candidates.add(y);
            }
        }

        int kNeeded = cutoff - alreadyAhead;
        if (kNeeded <= 0) {
            return false;
        }
        if (candidates.size() < kNeeded) {
            return true;
        }

        candidates.sort(Comparator.comparingInt(needMap::get));

        // Can an adversary simultaneously push kNeeded candidates >= threshold?
        // If YES, x is NOT guaranteed. If NO, x IS guaranteed.
        return !canPushKTeams(kNeeded, candidates, needMap, otherEdges, cfg);
    }

    private static boolean canPushKTeams(
            int kNeeded, List<Integer> candidates, Map<Integer, Integer> needMap,
            List<int[]> otherEdges, PointsConfig cfg) {
        int spread = cfg.win() - cfg.loss();
        int tieSurplus = Math.max(cfg.tie(), cfg.noResult()) - cfg.loss();
        int[] chosen = new int[kNeeded];
        return searchPushSubset(0, 0, kNeeded, chosen, candidates, needMap, otherEdges, spread, tieSurplus);
    }

    private static boolean searchPushSubset(
            int startIdx, int depth, int kNeeded, int[] chosen, List<Integer> candidates,
            Map<Integer, Integer> needMap, List<int[]> otherEdges, int spread, int tieSurplus) {
        if (depth == kNeeded) {
            return subsetFeasible(chosen, needMap, otherEdges, spread, tieSurplus);
        }
        int limit = Math.min(candidates.size(), startIdx + (kNeeded <= 2 ? candidates.size() : 12));
        for (int i = startIdx; i < limit; i++) {
            chosen[depth] = candidates.get(i);
            if (searchPushSubset(i + 1, depth + 1, kNeeded, chosen, candidates, needMap, otherEdges,
                    spread, tieSurplus)) {
                return true;
            }
        }
        return false;
    }

    private static boolean subsetFeasible(
            int[] chosen, Map<Integer, Integer> needMap, List<int[]> otherEdges, int spread, int tieSurplus) {
        Set<Integer> targetSet = new HashSet<>();
        for (int c : chosen) {
            targetSet.add(c);
        }
        Map<Integer, Integer> freePts = new HashMap<>();
        List<int[]> internalEdges = new ArrayList<>();
        for (int[] e : otherEdges) {
            boolean aIn = targetSet.contains(e[0]);
            boolean bIn = targetSet.contains(e[1]);
            if (aIn && bIn) {
                internalEdges.add(e);
            } else if (aIn) {
                freePts.merge(e[0], spread, Integer::sum);
            } else if (bIn) {
                freePts.merge(e[1], spread, Integer::sum);
            }
        }

        int[] remNeed = new int[chosen.length];
        Map<Integer, Integer> pos = new HashMap<>();
        int totalRemNeed = 0;
        for (int i = 0; i < chosen.length; i++) {
            pos.put(chosen[i], i);
            remNeed[i] = Math.max(0, needMap.get(chosen[i]) - freePts.getOrDefault(chosen[i], 0));
            totalRemNeed += remNeed[i];
        }
        if (totalRemNeed == 0) {
            return true;
        }
        if (internalEdges.size() * Math.max(spread, 2 * tieSurplus) < totalRemNeed) {
            return false;
        }
        // Small backtracking over at most internalEdges.size() edges (typically <= 6-12) between the <=4 targets.
        return assignInternalEdges(0, internalEdges, pos, remNeed, spread, tieSurplus);
    }

    private static boolean assignInternalEdges(
            int idx, List<int[]> edges, Map<Integer, Integer> pos, int[] remNeed, int spread, int tieSurplus) {
        boolean allDone = true;
        for (int r : remNeed) {
            if (r > 0) {
                allDone = false;
                break;
            }
        }
        if (allDone) {
            return true;
        }
        if (idx >= edges.size()) {
            return false;
        }
        int[] e = edges.get(idx);
        int u = pos.get(e[0]);
        int v = pos.get(e[1]);

        // Option 1: u wins (+spread to u)
        if (remNeed[u] > 0) {
            int prev = remNeed[u];
            remNeed[u] = Math.max(0, prev - spread);
            if (assignInternalEdges(idx + 1, edges, pos, remNeed, spread, tieSurplus)) {
                return true;
            }
            remNeed[u] = prev;
        }
        // Option 2: v wins (+spread to v)
        if (remNeed[v] > 0) {
            int prev = remNeed[v];
            remNeed[v] = Math.max(0, prev - spread);
            if (assignInternalEdges(idx + 1, edges, pos, remNeed, spread, tieSurplus)) {
                return true;
            }
            remNeed[v] = prev;
        }
        // Option 3: tie/NR (+tieSurplus to both)
        if (tieSurplus > 0 && (remNeed[u] > 0 || remNeed[v] > 0)) {
            int pu = remNeed[u];
            int pv = remNeed[v];
            remNeed[u] = Math.max(0, pu - tieSurplus);
            remNeed[v] = Math.max(0, pv - tieSurplus);
            if (assignInternalEdges(idx + 1, edges, pos, remNeed, spread, tieSurplus)) {
                return true;
            }
            remNeed[u] = pu;
            remNeed[v] = pv;
        }
        return false;
    }

    private static int indexOf(List<String> list, String item) {
        int i = list.indexOf(item);
        return i < 0 ? Integer.MAX_VALUE : i;
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/standings/rules/StandingsEngine.java -->
### `app/src/main/java/com/bolibazz/standings/rules/StandingsEngine.java`
```java
package com.bolibazz.standings.rules;

import com.bolibazz.scoring.rules.OfficialMatchResult;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * League standings and NRR (BR-STD-01 to 06, C-10, C-12, C-13, C-74) and playoff-placeholder filling
 * (BR-FIX-03/04, C-74). Points always rank first; {@code tieBreakerOrder} is then applied in order, among
 * only the teams still level at each step (BR-STD-03); an unresolved level after every criterion (including a
 * trailing {@code "RANDOM_DRAW"}) is returned in a stable order - BR-STD-06 leaves that to the organizer's
 * recorded draw, which this pure engine doesn't perform.
 */
public final class StandingsEngine {

    private StandingsEngine() {
    }

    public record PointsConfig(int win, int tie, int noResult, int loss) {
    }

    /** Per-match NRR contribution for a team (BR-STD-05, AC-STD-06). */
    public record MatchNrrDetail(
            UUID matchId,
            UUID opponentId,
            String resultType,
            String outcomeCode,
            int runsScored,
            double ballsFaced,
            boolean allOutQuotaApplied,
            int runsConceded,
            double ballsBowled,
            boolean excludedFromNrr
    ) {
    }

    /** Rich standings row adding shared rank, (SO)/(WO) counts, tie-group metadata, and per-match NRR detail. */
    public record DetailedTeamRow(
            TeamStandingsRow summary,
            int rank,
            int soWins,
            int soLosses,
            int woWins,
            int woLosses,
            String tiedGroupKey,
            boolean drawApplied,
            List<MatchNrrDetail> nrrDetails
    ) {
    }

    public record DetailedStandings(
            List<DetailedTeamRow> rows,
            boolean hasUnresolvedTie,
            Map<String, List<UUID>> unresolvedTiedGroups
    ) {
    }

    private static final double NRR_EPS = 1e-9;

    public static List<TeamStandingsRow> table(
            List<OfficialMatchResult> results, PointsConfig config, List<String> tieBreakerOrder) {
        return detailedTable(List.of(), results, config, tieBreakerOrder, Map.of())
                .rows().stream().map(DetailedTeamRow::summary).toList();
    }

    /**
     * Full standings calculation (BR-STD-01 to 06, C-10, C-12, C-13, C-74): seeds all participating teams,
     * tracks (SO)/(WO) flags and per-match NRR breakdowns, detects unresolved ties after all criteria, and
     * applies organizer-recorded draws when supplied.
     */
    public static DetailedStandings detailedTable(
            List<UUID> allTeamIds,
            List<OfficialMatchResult> results,
            PointsConfig config,
            List<String> tieBreakerOrder,
            Map<String, List<UUID>> recordedDraws) {
        Set<UUID> teamIds = new LinkedHashSet<>(allTeamIds);
        for (OfficialMatchResult r : results) {
            teamIds.add(r.teamAId());
            teamIds.add(r.teamBId());
        }

        Map<UUID, int[]> stats = new HashMap<>(); // played, won, lost, tied, noResult, points, soW, soL, woW, woL
        Map<UUID, int[]> runs = new HashMap<>(); // runsFor, runsAgainst
        Map<UUID, double[]> balls = new HashMap<>(); // ballsFor, ballsAgainst
        Map<UUID, List<MatchNrrDetail>> details = new HashMap<>();
        for (UUID id : teamIds) {
            stats.put(id, new int[10]);
            runs.put(id, new int[2]);
            balls.put(id, new double[2]);
            details.put(id, new ArrayList<>());
        }

        for (OfficialMatchResult r : results) {
            int[] a = stats.get(r.teamAId());
            int[] b = stats.get(r.teamBId());
            a[0]++;
            b[0]++;

            String codeA;
            String codeB;
            if (r.bothTeamsAbsent()) {
                a[4]++;
                b[4]++;
                codeA = "NR (both absent)";
                codeB = "NR (both absent)";
            } else if ("ABANDONED".equals(r.resultType())) {
                a[4]++;
                b[4]++;
                a[5] += config.noResult();
                b[5] += config.noResult();
                codeA = "NR";
                codeB = "NR";
            } else if ("SHARED_POINT".equals(r.resultType())) {
                a[3]++;
                b[3]++;
                a[5] += config.tie();
                b[5] += config.tie();
                codeA = "T";
                codeB = "T";
            } else {
                boolean aWon = r.winnerTeamId().equals(r.teamAId());
                int[] winner = aWon ? a : b;
                int[] loser = aWon ? b : a;
                winner[1]++;
                winner[5] += config.win();
                loser[2]++;
                loser[5] += config.loss();
                if ("SUPER_OVER".equals(r.resultType())) {
                    winner[6]++;
                    loser[7]++;
                    codeA = aWon ? "W (SO)" : "L (SO)";
                    codeB = aWon ? "L (SO)" : "W (SO)";
                } else if ("WALKOVER".equals(r.resultType())) {
                    winner[8]++;
                    loser[9]++;
                    codeA = aWon ? "W (WO)" : "L (WO)";
                    codeB = aWon ? "L (WO)" : "W (WO)";
                } else {
                    codeA = aWon ? "W" : "L";
                    codeB = aWon ? "L" : "W";
                }
            }

            boolean excl = r.excludedFromNrr();
            double nrrBallsA = excl ? 0.0 : r.nrrBalls(true);
            double nrrBallsB = excl ? 0.0 : r.nrrBalls(false);
            if (!excl) {
                int[] runsA = runs.get(r.teamAId());
                int[] runsB = runs.get(r.teamBId());
                double[] ballsA = balls.get(r.teamAId());
                double[] ballsB = balls.get(r.teamBId());
                runsA[0] += r.teamARuns();
                runsA[1] += r.teamBRuns();
                runsB[0] += r.teamBRuns();
                runsB[1] += r.teamARuns();
                ballsA[0] += nrrBallsA;
                ballsA[1] += nrrBallsB;
                ballsB[0] += nrrBallsB;
                ballsB[1] += nrrBallsA;
            }
            details.get(r.teamAId()).add(new MatchNrrDetail(r.matchId(), r.teamBId(), r.resultType(), codeA,
                    r.teamARuns(), nrrBallsA, r.teamAAllOut(), r.teamBRuns(), nrrBallsB, excl));
            details.get(r.teamBId()).add(new MatchNrrDetail(r.matchId(), r.teamAId(), r.resultType(), codeB,
                    r.teamBRuns(), nrrBallsB, r.teamBAllOut(), r.teamARuns(), nrrBallsA, excl));
        }

        List<TeamStandingsRow> rows = new ArrayList<>();
        for (UUID id : teamIds) {
            int[] s = stats.get(id);
            int[] rn = runs.get(id);
            double[] bl = balls.get(id);
            double nrr = runRate(rn[0], bl[0]) - runRate(rn[1], bl[1]);
            rows.add(new TeamStandingsRow(id, s[0], s[1], s[2], s[3], s[4], s[5], nrr, rn[0], bl[0], rn[1], bl[1]));
        }

        rows.sort((x, y) -> Integer.compare(y.points(), x.points()));
        List<DetailedTeamRow> ranked = new ArrayList<>();
        Map<String, List<UUID>> unresolvedGroups = new LinkedHashMap<>();
        int currentRank = 1;
        int i = 0;
        while (i < rows.size()) {
            int j = i + 1;
            while (j < rows.size() && rows.get(j).points() == rows.get(i).points()) {
                j++;
            }
            List<List<TeamStandingsRow>> levelBuckets = partitionByTieBreakers(
                    rows.subList(i, j), tieBreakerOrder, results);
            for (List<TeamStandingsRow> bucket : levelBuckets) {
                if (bucket.size() == 1) {
                    TeamStandingsRow r = bucket.get(0);
                    int[] s = stats.get(r.teamId());
                    ranked.add(new DetailedTeamRow(r, currentRank, s[6], s[7], s[8], s[9], null, false,
                            List.copyOf(details.get(r.teamId()))));
                    currentRank++;
                } else {
                    String key = tiedGroupKey(bucket);
                    List<UUID> drawOrder = recordedDraws == null ? null : recordedDraws.get(key);
                    Set<UUID> bucketIds = bucket.stream().map(TeamStandingsRow::teamId).collect(Collectors.toSet());
                    boolean drawValid = drawOrder != null && drawOrder.size() == bucket.size()
                            && Set.copyOf(drawOrder).equals(bucketIds);
                    if (drawValid) {
                        Map<UUID, TeamStandingsRow> byId = bucket.stream()
                                .collect(Collectors.toMap(TeamStandingsRow::teamId, x -> x));
                        for (UUID id : drawOrder) {
                            TeamStandingsRow r = byId.get(id);
                            int[] s = stats.get(id);
                            ranked.add(new DetailedTeamRow(r, currentRank, s[6], s[7], s[8], s[9], key, true,
                                    List.copyOf(details.get(id))));
                            currentRank++;
                        }
                    } else {
                        List<UUID> sortedIds = bucket.stream().map(TeamStandingsRow::teamId)
                                .sorted(Comparator.comparing(UUID::toString)).toList();
                        unresolvedGroups.put(key, sortedIds);
                        Map<UUID, TeamStandingsRow> byId = bucket.stream()
                                .collect(Collectors.toMap(TeamStandingsRow::teamId, x -> x));
                        for (UUID id : sortedIds) {
                            TeamStandingsRow r = byId.get(id);
                            int[] s = stats.get(id);
                            ranked.add(new DetailedTeamRow(r, currentRank, s[6], s[7], s[8], s[9], key, false,
                                    List.copyOf(details.get(id))));
                        }
                        currentRank += bucket.size();
                    }
                }
            }
            i = j;
        }
        return new DetailedStandings(ranked, !unresolvedGroups.isEmpty(), unresolvedGroups);
    }

    /** True if any unresolved tie prevents unambiguous assignment of the top {@code cutoff} seeded slots. */
    public static boolean hasUnresolvedCutoffTie(DetailedStandings standings, int cutoff) {
        if (!standings.hasUnresolvedTie() || standings.rows().isEmpty()) {
            return false;
        }
        int limit = Math.min(cutoff, standings.rows().size());
        for (int i = 0; i < limit; i++) {
            if (standings.rows().get(i).tiedGroupKey() != null && !standings.rows().get(i).drawApplied()) {
                return true;
            }
        }
        return false;
    }

    public static String tiedGroupKey(List<TeamStandingsRow> bucket) {
        int pts = bucket.get(0).points();
        String ids = bucket.stream().map(r -> r.teamId().toString()).sorted().collect(Collectors.joining(","));
        return pts + ":" + ids;
    }

    /**
     * Maps the higher seed to its opponent for each not-yet-played playoff slot (BR-FIX-03/04, BR-FIX-06).
     * {@code playoffFormat} is {@code Rules.PlayoffFormat}'s name: {@code "TOP4"}, {@code "IPL"} or
     * {@code "TOP2"}.
     */
    public static Map<UUID, UUID> fillPlayoffPlaceholders(List<TeamStandingsRow> table, String playoffFormat) {
        List<UUID> seed = table.stream().map(TeamStandingsRow::teamId).toList();
        Map<UUID, UUID> pairings = new LinkedHashMap<>();
        switch (playoffFormat) {
            case "TOP4" -> {
                pairings.put(seed.get(0), seed.get(3)); // SF1
                pairings.put(seed.get(1), seed.get(2)); // SF2
            }
            case "IPL" -> {
                pairings.put(seed.get(0), seed.get(1)); // Q1
                pairings.put(seed.get(2), seed.get(3)); // Eliminator
            }
            case "TOP2" -> pairings.put(seed.get(0), seed.get(1)); // Final
            default -> throw new IllegalArgumentException("Unknown playoff format: " + playoffFormat);
        }
        return pairings;
    }

    private static double runRate(int runsTotal, double ballsTotal) {
        return ballsTotal == 0 ? 0.0 : runsTotal / (ballsTotal / 6.0);
    }

    private static List<List<TeamStandingsRow>> partitionByTieBreakers(
            List<TeamStandingsRow> group, List<String> criteria, List<OfficialMatchResult> results) {
        if (group.size() <= 1 || criteria.isEmpty()) {
            return List.of(new ArrayList<>(group));
        }
        String criterion = criteria.get(0);
        List<String> rest = criteria.subList(1, criteria.size());
        if ("POINTS".equals(criterion)) {
            return partitionByTieBreakers(group, rest, results);
        }
        if ("RANDOM_DRAW".equals(criterion) || "DRAW".equals(criterion)) {
            return List.of(new ArrayList<>(group));
        }

        Map<UUID, Double> metric = new HashMap<>();
        for (TeamStandingsRow r : group) {
            metric.put(r.teamId(), switch (criterion) {
                case "WINS" -> (double) r.won();
                case "NRR" -> r.nrr();
                case "HEAD_TO_HEAD" -> (double) headToHeadWins(r.teamId(), group, results);
                default -> throw new IllegalArgumentException("Unknown tie-breaker: " + criterion);
            });
        }

        List<TeamStandingsRow> sorted = new ArrayList<>(group);
        sorted.sort((x, y) -> Double.compare(metric.get(y.teamId()), metric.get(x.teamId())));

        List<List<TeamStandingsRow>> out = new ArrayList<>();
        int i = 0;
        while (i < sorted.size()) {
            int j = i + 1;
            double v = metric.get(sorted.get(i).teamId());
            while (j < sorted.size() && Math.abs(metric.get(sorted.get(j).teamId()) - v) < NRR_EPS) {
                j++;
            }
            out.addAll(partitionByTieBreakers(sorted.subList(i, j), rest, results));
            i = j;
        }
        return out;
    }

    private static int headToHeadWins(UUID teamId, List<TeamStandingsRow> group, List<OfficialMatchResult> results) {
        Set<UUID> groupIds = new LinkedHashSet<>();
        for (TeamStandingsRow r : group) {
            groupIds.add(r.teamId());
        }
        int wins = 0;
        for (OfficialMatchResult r : results) {
            boolean involvesTeam = r.teamAId().equals(teamId) || r.teamBId().equals(teamId);
            boolean bothInGroup = groupIds.contains(r.teamAId()) && groupIds.contains(r.teamBId());
            if (involvesTeam && bothInGroup && teamId.equals(r.winnerTeamId())) {
                wins++;
            }
        }
        return wins;
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/standings/rules/TeamStandingsRow.java -->
### `app/src/main/java/com/bolibazz/standings/rules/TeamStandingsRow.java`
```java
package com.bolibazz.standings.rules;

import java.util.UUID;

/** One team's standings row (BR-STD-01/05). Ranking order is the order {@link StandingsEngine#table} returns. */
public record TeamStandingsRow(
        UUID teamId,
        int played,
        int won,
        int lost,
        int tied,
        int noResult,
        int points,
        double nrr,
        int runsFor,
        double ballsFor,
        int runsAgainst,
        double ballsAgainst
) {
}
```

<!-- FILE: app/src/main/java/com/bolibazz/standings/rules/TieResolution.java -->
### `app/src/main/java/com/bolibazz/standings/rules/TieResolution.java`
```java
package com.bolibazz.standings.rules;

/** How a tied match is resolved (BR-MAT-10, BR-SO-04/05). */
public enum TieResolution {
    SUPER_OVER,
    SHARED_POINT,
    HIGHER_SEED,
    RANDOM_DRAW
}
```

<!-- FILE: app/src/main/java/com/bolibazz/standings/rules/TieResolver.java -->
### `app/src/main/java/com/bolibazz/standings/rules/TieResolver.java`
```java
package com.bolibazz.standings.rules;

/**
 * Tie-policy resolution (BR-MAT-10, BR-SO-04/05). {@code tiePolicy} is {@code "DEFAULT"} or
 * {@code "SUPER_OVER_FOR_EVERY_TIE"} (BR-MAT-10) and only changes LEAGUE behaviour: a knockout or playoff tie
 * always tries a Super Over first, regardless of the league tie policy. {@code stage} is
 * {@code "LEAGUE"}, {@code "PLAYOFF"} or {@code "KNOCKOUT"}.
 */
public final class TieResolver {

    private TieResolver() {
    }

    public static TieResolution resolve(String tiePolicy, String stage, boolean canPlayFurther) {
        return switch (stage) {
            case "LEAGUE" -> "SUPER_OVER_FOR_EVERY_TIE".equals(tiePolicy) && canPlayFurther
                    ? TieResolution.SUPER_OVER
                    : TieResolution.SHARED_POINT;
            case "PLAYOFF" -> canPlayFurther ? TieResolution.SUPER_OVER : TieResolution.HIGHER_SEED;
            case "KNOCKOUT" -> canPlayFurther ? TieResolution.SUPER_OVER : TieResolution.RANDOM_DRAW;
            default -> throw new IllegalArgumentException("Unknown stage: " + stage);
        };
    }
}
```
