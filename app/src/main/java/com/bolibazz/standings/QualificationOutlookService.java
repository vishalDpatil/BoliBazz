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
