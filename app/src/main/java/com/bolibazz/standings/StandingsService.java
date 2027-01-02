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
        List<ScoringMatchRow> playoffMatches = matches.listByStage(tid, "PLAYOFF");
        boolean anyPlayoffStarted = playoffMatches.stream()
                .anyMatch(m -> !"SCHEDULED".equals(m.status()) && !"LINEUPS_SET".equals(m.status()));
        if (anyPlayoffStarted) {
            // AC-COR-05 / BR-COR-07: qualification is fixed once any playoff match has started.
            return;
        }
        Map<String, ScoringMatchRow> bySlot = playoffMatches.stream()
                .filter(m -> m.slotLabel() != null)
                .collect(Collectors.toMap(ScoringMatchRow::slotLabel, m -> m, (a, b) -> a));
        int idx = 0;
        for (Map.Entry<UUID, UUID> pairing : fills.entrySet()) {
            if (idx >= slotOrder.size()) {
                break;
            }
            ScoringMatchRow playoff = bySlot.get(slotOrder.get(idx++));
            if (playoff != null) {
                fixtures.replacePlayoffPair(tid, playoff.id(), pairing.getKey(), pairing.getValue());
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
                    // Confirmation freezes these figures. Older matches may predate snapshots.
                    if (m.officialSnapshotJson() != null) {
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
        boolean lastBatterPlaysAlone = Boolean.TRUE.equals(rules.lastBatterPlaysAlone());
        // BR-STD-04 / C-13: when lastBatterPlaysAlone is false, an innings is all out at (lineupSize - 1) wickets.
        int homeWicketsToEnd = lastBatterPlaysAlone ? homeLineupSize : Math.max(1, homeLineupSize - 1);
        int awayWicketsToEnd = lastBatterPlaysAlone ? awayLineupSize : Math.max(1, awayLineupSize - 1);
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
                homeLineupSize > 0 && homeFigures.wickets() >= homeWicketsToEnd, oversAllotted,
                awayFigures.runs(), awayFigures.legalBalls(),
                awayLineupSize > 0 && awayFigures.wickets() >= awayWicketsToEnd, oversAllotted);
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
