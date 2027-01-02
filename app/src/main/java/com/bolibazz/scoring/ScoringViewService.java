package com.bolibazz.scoring;

import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.scoring.CorrectionRequestRepository.CorrectionRow;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.PublicScoringDtos.PublicDeliveryView;
import com.bolibazz.scoring.PublicScoringDtos.PublicMatchScoringView;
import com.bolibazz.scoring.ScoringDtos.CorrectionRequestView;
import com.bolibazz.scoring.ScoringDtos.DeliveryView;
import com.bolibazz.scoring.ScoringDtos.MatchScoringView;
import com.bolibazz.scoring.ScoringDtos.ScoreView;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.scoring.rules.BowlerEligibility;
import com.bolibazz.scoring.rules.CorrectionImpact;
import com.bolibazz.scoring.rules.MatchFigures;
import com.bolibazz.scoring.rules.MatchResultCalculator;
import com.bolibazz.standings.LeaderboardService;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchPlayerCards;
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
import tools.jackson.databind.json.JsonMapper;

/**
 * Read models for the scorer/organizer screen and the public viewer (LLD §B.4). Both share the same shape minus
 * {@code version}/{@code pendingCorrection} (contract §5); the viewer gets a status string instead.
 */
@Service
public class ScoringViewService {

    public record RosterEntry(UUID squadMemberId, String name, UUID teamId) {
    }

    private final ScoringMatchRepository matches;
    private final DeliveryRepository deliveries;
    private final CorrectionRequestRepository corrections;
    private final MatchLineupRepository lineups;
    private final SquadMemberRepository squadMembers;
    private final ApplicantRepository applicants;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final LeaderboardService leaderboards;

    public ScoringViewService(ScoringMatchRepository matches, DeliveryRepository deliveries,
                              CorrectionRequestRepository corrections, MatchLineupRepository lineups,
                              SquadMemberRepository squadMembers,
                              ApplicantRepository applicants, RulesRepository rulesRepo, TeamRepository teams,
                              LeaderboardService leaderboards) {
        this.matches = matches;
        this.deliveries = deliveries;
        this.corrections = corrections;
        this.lineups = lineups;
        this.squadMembers = squadMembers;
        this.applicants = applicants;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.leaderboards = leaderboards;
    }

    @Transactional(readOnly = true)
    public MatchScoringView view(UUID tid, UUID matchId) {
        ScoringMatchRow m = matches.find(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        String innings = m.currentInnings();
        List<DeliveryRow> rows = innings == null ? List.of() : deliveries.byMatchAndInnings(tid, matchId, innings);
        MatchFigures figures = CorrectionImpact.recalculate(rows.stream().map(ScoringService::toBall).toList());
        DeliveryRow last = lastActive(rows);
        CorrectionRow pending = corrections.pendingForMatch(tid, matchId).orElse(null);
        boolean repeatBowlerNeeded = isRepeatBowlerConfirmationNeeded(tid, m, innings, rows);
        UUID[] ends = nextEnds(last, isSoloBatterAtCrease(rulesRepo.find(tid).orElseThrow().rules(), innings,
                rows, m, tid));
        int oversLimit = (innings != null && innings.startsWith("SO")) ? 1 : m.oversLimit(rulesRepo.find(tid).orElseThrow().rules());
        MatchPlayerCards cards = leaderboards.matchCards(tid, m);
        String tossTeamName = m.tossWonByTeamId() == null ? null
                : teams.list(tid).stream().filter(t -> t.id().equals(m.tossWonByTeamId()))
                        .map(TeamRow::name).findFirst().orElse(null);
        return new MatchScoringView(matchId, m.status(), innings, battingTeamId(m, innings),
                new ScoreView(figures.runs(), figures.wickets(), figures.legalBalls()), target(tid, matchId, innings),
                ends[0], ends[1], last == null ? null : last.bowlerSquadMemberId(), figures.freeHitPending(),
                repeatBowlerNeeded, pending == null ? null : correctionView(pending), m.version(), oversLimit,
                m.manOfTheMatchSquadMemberId(), cards == null ? null : cards.topPerformer(),
                cards == null ? List.of() : cards.batters(), cards == null ? List.of() : cards.bowlers(),
                tossTeamName, m.tossDecision());
    }

    @Transactional(readOnly = true)
    public List<DeliveryView> deliveries(UUID tid, UUID matchId) {
        matches.find(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        return deliveries.byMatch(tid, matchId).stream()
                .map(r -> new DeliveryView(r.id(), r.innings(), r.overNumber(), r.ballInOver(), r.sequence(), r.outcome(),
                        r.runsBatter(), r.runsExtra(), r.isLegal(), r.freeHit(), r.bowlerSquadMemberId(),
                        r.dismissedSquadMemberId(), r.dismissalType(), r.voided(), r.enteredBy(), r.fielderSquadMemberId(),
                        r.strikerSquadMemberId()))
                .toList();
    }

    /**
     * Who is on strike and at the other end for the next ball (BR-SCO-12): the last ball's batters, swapped after odd
     * completed runs and again at the end of an over. A dismissed batter's place is left empty for the incoming batter.
     */
    static UUID[] nextEnds(DeliveryRow last) {
        return nextEnds(last, false);
    }

    static UUID[] nextEnds(DeliveryRow last, boolean soloBatter) {
        if (last == null) {
            return new UUID[] {null, null};
        }
        UUID striker = last.strikerSquadMemberId();
        UUID non = last.nonStrikerSquadMemberId();
        int running = switch (last.outcome()) {
            case "RUNS", "NO_BALL", "WICKET" -> last.runsBatter();
            case "WIDE" -> last.runsExtra() - 1;
            default -> 0;
        };
        boolean swap = !last.keepStrike() && running % 2 == 1;
        if (last.isLegal() && last.ballInOver() >= 6) {
            swap = !swap;
        }
        if (swap) {
            UUID t = striker;
            striker = non;
            non = t;
        }
        UUID out = last.dismissedSquadMemberId();
        striker = striker != null && striker.equals(out) ? null : striker;
        non = non != null && non.equals(out) ? null : non;
        if (soloBatter && (striker == null || non == null)) {
            return new UUID[] {striker == null ? non : striker, null};
        }
        return new UUID[] {striker, non};
    }

    private boolean isSoloBatterAtCrease(Rules rules, String innings, List<DeliveryRow> rows,
                                          ScoringMatchRow match, UUID tid) {
        if (!Boolean.TRUE.equals(rules.lastBatterPlaysAlone()) || !"1".equals(innings) && !"2".equals(innings)) {
            return false;
        }
        UUID battingTeam = battingTeamId(match, innings);
        int lineupSize = battingTeam == null ? 0 : lineups.byMatchAndTeam(tid, match.id(), battingTeam).size();
        long wickets = rows.stream().filter(row -> !row.voided() && row.dismissedSquadMemberId() != null
                && !"RETIRED_HURT".equals(row.outcome())).count();
        return lineupSize >= 2 && wickets == lineupSize - 1L;
    }

    /** Scorer-reachable roster read (gap flagged by slice C): squad-member id/name/team for this match's two teams. */
    @Transactional(readOnly = true)
    public List<RosterEntry> roster(UUID tid, UUID matchId) {
        ScoringMatchRow m = matches.find(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        List<RosterEntry> out = new java.util.ArrayList<>();
        for (UUID teamId : List.of(m.homeTeamId(), m.awayTeamId())) {
            if (teamId == null) {
                continue;
            }
            for (MemberRow member : squadMembers.listByTeam(tid, teamId)) {
                String name = applicants.find(tid, member.applicantId()).map(ApplicantRepository.ApplicantRow::name).orElse("");
                out.add(new RosterEntry(member.id(), name, teamId));
            }
        }
        return out;
    }

    @Transactional(readOnly = true)
    public PublicMatchScoringView publicView(UUID tid, UUID matchId) {
        ScoringMatchRow m = matches.find(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        String innings = m.currentInnings();
        List<DeliveryRow> rows = innings == null ? List.of() : deliveries.byMatchAndInnings(tid, matchId, innings);
        MatchFigures figures = CorrectionImpact.recalculate(rows.stream().map(ScoringService::toBall).toList());
        DeliveryRow last = lastActive(rows);
        boolean pending = corrections.pendingForMatch(tid, matchId).isPresent();
        String statusMessage = statusMessage(m.status(), pending);

        Map<UUID, String> teamNames = teams.list(tid).stream()
                .collect(Collectors.toMap(TeamRow::id, TeamRow::name));
        UUID batTeamId = battingTeamId(m, innings);
        UUID bowlTeamId = bowlingTeamId(m, innings);
        Map<UUID, String> playerNames = new HashMap<>();
        for (RosterEntry r : roster(tid, matchId)) {
            playerNames.put(r.squadMemberId(), r.name());
        }
        List<String> lastSix = rows.stream()
                .filter(d -> !d.voided())
                .skip(Math.max(0, rows.stream().filter(d -> !d.voided()).count() - 6))
                .map(ScoringViewService::shortBallBadge)
                .toList();
        MatchPlayerCards cards = leaderboards.matchCards(tid, m);
        int oversLimit = (innings != null && innings.startsWith("SO")) ? 1 : m.oversLimit(rules);
        UUID[] ends = nextEnds(last, isSoloBatterAtCrease(rules, innings, rows, m, tid));

        return new PublicMatchScoringView(matchId, m.status(), statusMessage, innings,
                batTeamId, batTeamId == null ? null : teamNames.get(batTeamId),
                bowlTeamId == null ? null : teamNames.get(bowlTeamId),
                m.homeTeamId() == null ? null : teamNames.get(m.homeTeamId()),
                m.awayTeamId() == null ? null : teamNames.get(m.awayTeamId()),
                oversLimit,
                new ScoreView(figures.runs(), figures.wickets(), figures.legalBalls()), target(tid, matchId, innings),
                ends[0], ends[0] == null ? null : playerNames.get(ends[0]),
                ends[1], ends[1] == null ? null : playerNames.get(ends[1]),
                last == null ? null : last.bowlerSquadMemberId(),
                last == null || last.bowlerSquadMemberId() == null ? null : playerNames.get(last.bowlerSquadMemberId()),
                figures.freeHitPending(), lastSix, cards.batters(), cards.bowlers(), cards.topPerformer(),
                m.tossWonByTeamId() == null ? null : teamNames.get(m.tossWonByTeamId()), m.tossDecision());
    }

    private static String shortBallBadge(DeliveryRow d) {
        if ("RETIRED_HURT".equals(d.outcome())) {
            return "RH";
        }
        if (d.dismissedSquadMemberId() != null && "NO_BALL".equals(d.outcome())) {
            return "NB+W";
        }
        if (d.dismissedSquadMemberId() != null && "WIDE".equals(d.outcome())) {
            return "WD+W";
        }
        if (d.dismissedSquadMemberId() != null || "BOX_OUT".equals(d.outcome()) || "WICKET".equals(d.outcome())) {
            return "W";
        }
        return switch (d.outcome()) {
            case "DOT" -> "•";
            case "ONE" -> "1";
            case "TWO" -> "2";
            case "WIDE" -> d.runsExtra() > 1 ? "WD+" + (d.runsExtra() - 1) : "WD";
            case "NO_BALL" -> d.runsBatter() > 0 ? "NB+" + d.runsBatter() : "NB";
            default -> String.valueOf(d.runsBatter() + d.runsExtra());
        };
    }

    @Transactional(readOnly = true)
    public List<PublicDeliveryView> publicDeliveries(UUID tid, UUID matchId) {
        matches.find(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        return deliveries.byMatch(tid, matchId).stream()
                .map(r -> new PublicDeliveryView(r.id(), r.innings(), r.overNumber(), r.ballInOver(), r.sequence(),
                        r.outcome(), r.runsBatter(), r.runsExtra(), r.isLegal(), r.freeHit(), r.dismissedSquadMemberId(),
                        r.dismissalType(), r.voided()))
                .toList();
    }

    private static String statusMessage(String status, boolean correctionPending) {
        if (correctionPending) {
            return "OFFICIAL".equals(status) || "UNDER_CORRECTION".equals(status) ? "Under correction" : "Correction under review";
        }
        return switch (status) {
            case "AWAITING_CONFIRMATION" -> "Awaiting organizer confirmation";
            case "RETURNED" -> "Returned for correction";
            case "UNDER_CORRECTION" -> "Under correction";
            case "SUSPENDED", "INNINGS2_SUSPENDED" -> "Suspended";
            default -> null;
        };
    }

    /** Innings 2's target is innings 1's runs + 1 (BR-MAT-10); Super Over B's target is SO A's runs + 1. */
    private Integer target(UUID tid, UUID matchId, String innings) {
        if ("2".equals(innings)) {
            List<DeliveryRow> innings1 = deliveries.byMatchAndInnings(tid, matchId, "1");
            return CorrectionImpact.recalculate(innings1.stream().map(ScoringService::toBall).toList()).runs() + 1;
        }
        if (innings != null && innings.startsWith("SO") && innings.endsWith("B")) {
            String firstSo = innings.substring(0, innings.length() - 1);
            List<DeliveryRow> so1 = deliveries.byMatchAndInnings(tid, matchId, firstSo);
            return CorrectionImpact.recalculate(so1.stream().map(ScoringService::toBall).toList()).runs() + 1;
        }
        return null;
    }

    static UUID battingTeamId(ScoringMatchRow m, String innings) {
        if (innings == null || m.tossWonByTeamId() == null) {
            return null;
        }
        boolean wonByBatsFirst = "BAT".equals(m.tossDecision());
        UUID firstBattingTeam = wonByBatsFirst ? m.tossWonByTeamId()
                : (m.tossWonByTeamId().equals(m.homeTeamId()) ? m.awayTeamId() : m.homeTeamId());
        UUID secondBattingTeam = firstBattingTeam.equals(m.homeTeamId()) ? m.awayTeamId() : m.homeTeamId();
        if ("1".equals(innings)) {
            return firstBattingTeam;
        }
        if ("2".equals(innings)) {
            return secondBattingTeam;
        }
        if (innings.startsWith("SO")) {
            // BR-SO-01: the team that batted second in the match bats first in the Super Over ("SO1"),
            // and the first-batting team bats second ("SO1B").
            return innings.endsWith("B") ? firstBattingTeam : secondBattingTeam;
        }
        return secondBattingTeam;
    }

    static UUID bowlingTeamId(ScoringMatchRow m, String innings) {
        UUID batting = battingTeamId(m, innings);
        if (batting == null) {
            return null;
        }
        return batting.equals(m.homeTeamId()) ? m.awayTeamId() : m.homeTeamId();
    }

    private boolean isRepeatBowlerConfirmationNeeded(UUID tid, ScoringMatchRow m, String innings, List<DeliveryRow> rows) {
        if (m.repeatBowlerTeamId() == null || !("1".equals(innings) || "2".equals(innings))) {
            return false;
        }
        UUID bowling = bowlingTeamId(m, innings);
        int nextOver = nextOverNumber(rows);
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        if (!BowlerEligibility.repeatBowlerOverNeedsConfirmation(
                m.repeatBowlerTeamId(), bowling, nextOver, MatchResultCalculator.bowlingPattern(rules))) {
            return false;
        }
        return m.repeatBowlerConfirmedOver() == null || !m.repeatBowlerConfirmedOver().equals(nextOver);
    }

    private static DeliveryRow lastActive(List<DeliveryRow> rows) {
        for (int i = rows.size() - 1; i >= 0; i--) {
            if (!rows.get(i).voided()) {
                return rows.get(i);
            }
        }
        return null;
    }

    private static Integer nextOverNumber(List<DeliveryRow> rows) {
        DeliveryRow last = lastActive(rows);
        if (last == null) {
            return 1;
        }
        return last.isLegal() && last.ballInOver() >= 6 ? last.overNumber() + 1 : last.overNumber();
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private CorrectionRequestView correctionView(CorrectionRow c) {
        return new CorrectionRequestView(c.id(), c.deliveryId(), parseJsonMap(c.originalSnapshot()),
                parseJsonMap(c.proposedChange()), c.reason(), c.proposedBy(),
                c.status(), c.requiresVoidApproval(), null);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> parseJsonMap(String raw) {
        if (raw == null || raw.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> parsed = JSON.readValue(raw, Map.class);
            return parsed == null ? Map.of() : parsed;
        } catch (Exception e) {
            return Map.of();
        }
    }
}
