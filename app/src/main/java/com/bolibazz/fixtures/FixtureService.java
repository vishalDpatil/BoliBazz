package com.bolibazz.fixtures;

import com.bolibazz.fixtures.FixtureDtos.MatchScheduleRequest;
import com.bolibazz.fixtures.FixtureDtos.MatchTeamRef;
import com.bolibazz.fixtures.FixtureDtos.MatchView;
import com.bolibazz.fixtures.FixtureDtos.RegenerateResult;
import com.bolibazz.fixtures.FixtureDtos.RescheduleRequest;
import com.bolibazz.fixtures.FixtureDtos.WalkoverRequest;
import com.bolibazz.fixtures.MatchRepository.MatchRow;
import com.bolibazz.fixtures.rules.KnockoutBracketGenerator;
import com.bolibazz.fixtures.rules.KnockoutBracketGenerator.Slot;
import com.bolibazz.fixtures.rules.PlayoffShapeGenerator;
import com.bolibazz.fixtures.rules.PlayoffShapeGenerator.PlaceholderSlot;
import com.bolibazz.fixtures.rules.RoundRobinGenerator;
import com.bolibazz.fixtures.rules.RoundRobinGenerator.Pairing;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.random.RandomGenerator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Fixture generation, editing and walkover (LLD §B.4). */
@Service
public class FixtureService {

    private final TournamentService tournamentService;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final MatchRepository matches;
    private final MatchLineupRepository lineups;
    private final Audit audit;
    private final RandomGenerator rng = new Random();

    public FixtureService(TournamentService tournamentService, RulesRepository rulesRepo, TeamRepository teams,
                          MatchRepository matches, MatchLineupRepository lineups, Audit audit) {
        this.tournamentService = tournamentService;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.matches = matches;
        this.lineups = lineups;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<MatchView> list(SessionUser user, UUID tid) {
        tournamentService.owned(user, tid);
        return views(tid, matches.list(tid));
    }

    /** Read-only fixture list for a tournament already authorized by the caller (e.g. a scorer session). */
    @Transactional(readOnly = true)
    public List<MatchView> listForTournament(UUID tid) {
        return views(tid, matches.list(tid));
    }

    @Transactional
    public RegenerateResult regenerate(SessionUser user, UUID tid) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        if (matches.anyNonScheduled(tid) || lineups.existsForTournament(tid)) {
            throw new ApiException(HttpStatus.CONFLICT, "FIXTURES_IN_PROGRESS",
                    "Fixtures can't be regenerated once a match has moved past the schedule, has a walkover, or a lineup is set.");
        }
        int removed = matches.list(tid).size();
        matches.deleteScheduled(tid);

        Rules rules = currentRules(tid);
        List<TeamRow> teamRows = teams.list(tid);
        List<UUID> teamIds = teamRows.stream().map(TeamRow::id).toList();

        List<MatchRow> created = new ArrayList<>();
        if (rules.format() == Rules.Format.KNOCKOUT) {
            created.addAll(insertKnockout(tid, teamIds));
        } else {
            created.addAll(insertLeague(tid, teamIds, rules));
            if (rules.format() == Rules.Format.LEAGUE_PLAYOFFS) {
                created.addAll(insertPlayoffShape(tid, rules, teamRows.size()));
            }
        }
        int order = 1;
        for (MatchRow row : matches.list(tid)) {
            matches.setMatchOrder(tid, row.id(), order++);
        }
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "FIXTURES_REGENERATED", "match", tid,
                Map.of("removed", removed), Map.of("added", created.size()));
        return new RegenerateResult(views(tid, matches.list(tid)), created.size(), removed);
    }

    /** Single-match reschedule: updates date/time/court + optional reason + optional move in the play sequence. */
    @Transactional
    public List<MatchView> reschedule(SessionUser user, UUID tid, UUID matchId, RescheduleRequest body, int expectedVersion) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        MatchRow target = matches.findForUpdate(tid, matchId).orElseThrow(FixtureService::matchNotFound);
        if (target.version() != expectedVersion) {
            throw staleMatch(target);
        }
        if (!"SCHEDULED".equals(target.status()) && !"LINEUPS_SET".equals(target.status())) {
            throw ApiException.unprocessable("RESCHEDULE_NOT_ALLOWED",
                    "Only unplayed matches (Scheduled or Lineups set) can be rescheduled.");
        }
        String reason = body == null || body.reason() == null || body.reason().isBlank() ? null : body.reason().trim();
        java.time.LocalDate date = body == null ? target.scheduledDate() : body.date();
        java.time.LocalTime time = body == null ? target.scheduledTime() : body.time();
        String court = body == null ? target.court() : (body.court() == null || body.court().isBlank() ? null : body.court().trim());
        if (!matches.reschedule(tid, matchId, date, time, court, reason, expectedVersion)) {
            throw staleMatch(target);
        }
        String move = body == null || body.move() == null ? "NONE" : body.move().trim().toUpperCase();
        if (!"NONE".equals(move)) {
            List<MatchRow> all = new ArrayList<>(matches.list(tid));
            int idx = -1;
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).id().equals(matchId)) {
                    idx = i;
                    break;
                }
            }
            if (idx >= 0) {
                MatchRow item = all.get(idx);
                if ("MOVE_LATER".equals(move) && idx + 1 < all.size()) {
                    all.set(idx, all.get(idx + 1));
                    all.set(idx + 1, item);
                } else if ("MOVE_EARLIER".equals(move) && idx - 1 >= 0) {
                    all.set(idx, all.get(idx - 1));
                    all.set(idx - 1, item);
                } else if ("MOVE_END".equals(move)) {
                    all.remove(idx);
                    int insertAt = all.size();
                    for (int i = idx; i < all.size(); i++) {
                        if (!all.get(i).stage().equals(item.stage())) {
                            insertAt = i;
                            break;
                        }
                    }
                    all.add(insertAt, item);
                }
                for (int i = 0; i < all.size(); i++) {
                    matches.setMatchOrder(tid, all.get(i).id(), i + 1);
                }
            }
        }
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "MATCH_RESCHEDULED", "match", matchId,
                null, Map.of("move", move, "reason", reason == null ? "" : reason));
        return views(tid, matches.list(tid));
    }

    private List<MatchRow> insertLeague(UUID tid, List<UUID> teamIds, Rules rules) {
        List<Pairing> pairings = rules.roundRobin() == Rules.RoundRobin.DOUBLE
                ? RoundRobinGenerator.doubleRoundRobin(teamIds) : RoundRobinGenerator.singleRoundRobin(teamIds);
        List<MatchRow> created = new ArrayList<>();
        for (Pairing p : pairings) {
            UUID id = Ids.newId();
            matches.insert(id, tid, "LEAGUE", p.round(), null, null, p.homeTeamId(), p.awayTeamId(), null, null, false);
            created.add(matches.find(tid, id).orElseThrow());
        }
        return created;
    }

    private List<MatchRow> insertKnockout(UUID tid, List<UUID> teamIds) {
        KnockoutBracketGenerator.Bracket bracket = KnockoutBracketGenerator.draw(teamIds, rng);
        List<MatchRow> created = new ArrayList<>();
        for (Slot s : bracket.slots()) {
            UUID id = Ids.newId();
            matches.insert(id, tid, "KNOCKOUT", null, s.round(), s.slotLabel(), s.homeTeamId(), s.awayTeamId(),
                    s.homePlaceholder(), s.awayPlaceholder(), s.bye());
            created.add(matches.find(tid, id).orElseThrow());
        }
        return created;
    }

    private List<MatchRow> insertPlayoffShape(UUID tid, Rules rules, int teamCount) {
        PlayoffShapeGenerator.Result result = PlayoffShapeGenerator.shape(rules.playoffFormat(), teamCount);
        if (!result.valid()) {
            throw ApiException.unprocessable(result.violation().code(), result.violation().message());
        }
        List<MatchRow> created = new ArrayList<>();
        for (PlaceholderSlot s : result.slots()) {
            UUID id = Ids.newId();
            matches.insert(id, tid, "PLAYOFF", null, null, s.slotLabel(), null, null, s.homePlaceholder(),
                    s.awayPlaceholder(), false);
            created.add(matches.find(tid, id).orElseThrow());
        }
        return created;
    }

    @Transactional
    public MatchView updateSchedule(SessionUser user, UUID tid, UUID matchId, MatchScheduleRequest body, int expectedVersion) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        MatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(FixtureService::matchNotFound);
        if (m.version() != expectedVersion) {
            throw staleMatch(m);
        }
        if (!matches.updateSchedule(tid, matchId, body == null ? null : body.date(), body == null ? null : body.time(),
                body == null ? null : body.court(), expectedVersion)) {
            throw staleMatch(matches.find(tid, matchId).orElseThrow());
        }
        var after = new java.util.LinkedHashMap<String, Object>();
        after.put("date", body == null ? null : body.date());
        after.put("time", body == null ? null : body.time());
        after.put("court", body == null ? null : body.court());
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "MATCH_SCHEDULE_UPDATED", "match", matchId, null, after);
        return view(tid, matches.find(tid, matchId).orElseThrow());
    }

    @Transactional
    public MatchView recordWalkover(SessionUser user, UUID tid, UUID matchId, WalkoverRequest body, int expectedVersion) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        MatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(FixtureService::matchNotFound);
        if (m.version() != expectedVersion) {
            throw staleMatch(m);
        }
        if (!("SCHEDULED".equals(m.status()) || "LINEUPS_SET".equals(m.status()))) {
            throw ApiException.unprocessable("WALKOVER_NOT_ALLOWED", "A walkover can't be recorded for this match anymore.");
        }
        UUID presentTeamId = body == null ? null : body.presentTeamId();
        String reason = body == null ? null : (body.reason() == null || body.reason().isBlank() ? null : body.reason().trim());
        walkoverFromScoring(tid, matchId, presentTeamId, reason);
        var after = new java.util.LinkedHashMap<String, Object>();
        after.put("presentTeamId", presentTeamId);
        after.put("reason", reason == null ? "" : reason);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "MATCH_WALKOVER_RECORDED", "match", matchId, null, after);
        return view(tid, matches.find(tid, matchId).orElseThrow());
    }

    /**
     * Core walkover logic (R4, module 5 contract): reusable from a scoring-triggered walkover (C-69's declined
     * repeat-bowler confirmation, BR-WDR-07), which has no {@link SessionUser}/If-Match of its own. The organizer
     * {@link #recordWalkover} path above delegates here after its own status/version checks.
     */
    @Transactional
    public MatchView walkoverFromScoring(UUID tid, UUID matchId, UUID presentTeamId, String reason) {
        MatchRow m = matches.find(tid, matchId).orElseThrow(FixtureService::matchNotFound);
        String status;
        UUID winnerTeamId;
        if (presentTeamId == null) {
            status = "ABANDONED_BOTH_ABSENT";
            winnerTeamId = null;
        } else {
            if (m.homeTeamId() == null || m.awayTeamId() == null) {
                throw ApiException.unprocessable("WALKOVER_NOT_ALLOWED", "Both teams must be known before recording a walkover.");
            }
            if (!presentTeamId.equals(m.homeTeamId()) && !presentTeamId.equals(m.awayTeamId())) {
                throw ApiException.unprocessable("WALKOVER_NOT_ALLOWED", "That team isn't in this match.");
            }
            status = "WALKOVER";
            winnerTeamId = presentTeamId;
        }
        if (!matches.recordWalkover(tid, matchId, status, winnerTeamId, reason, m.version())) {
            throw staleMatch(matches.find(tid, matchId).orElseThrow());
        }
        if (winnerTeamId != null && ("KNOCKOUT".equals(m.stage()) || "PLAYOFF".equals(m.stage()))) {
            advanceWinner(tid, matchId, winnerTeamId);
        }
        return view(tid, matches.find(tid, matchId).orElseThrow());
    }

    /** Writes the known winner (and loser for IPL-style Q1->Q2 brackets) into the next round's slot (BR-FIX-06). */
    public void advanceWinner(UUID tid, UUID matchId, UUID winnerTeamId) {
        MatchRow m = matches.find(tid, matchId).orElseThrow();
        if (m.slotLabel() == null) {
            return;
        }
        advanceSlot(tid, "Winner " + m.slotLabel(), winnerTeamId);
        if (m.homeTeamId() != null && m.awayTeamId() != null) {
            UUID loserTeamId = winnerTeamId.equals(m.homeTeamId()) ? m.awayTeamId() : m.homeTeamId();
            advanceSlot(tid, "Loser " + m.slotLabel(), loserTeamId);
        }
    }

    private void advanceSlot(UUID tid, String placeholder, UUID teamId) {
        for (MatchRow next : matches.findByPlaceholder(tid, placeholder)) {
            if (placeholder.equals(next.homePlaceholder())) {
                matches.writeHomeWinner(tid, next.id(), teamId);
            } else if (placeholder.equals(next.awayPlaceholder())) {
                matches.writeAwayWinner(tid, next.id(), teamId);
            } else if (teamId.equals(next.homeTeamId()) || teamId.equals(next.awayTeamId())) {
                // Already advanced with this same team - re-running advanceWinner is a no-op (LLD §B.4).
            } else {
                // The slot was already filled with a DIFFERENT team. Overwriting it silently would clobber
                // a previously advanced bracket slot; that must go through a correction flow instead (module 5).
                throw new IllegalStateException(
                        "Match " + next.id() + "'s slot for \"" + placeholder + "\" already has a different team.");
            }
        }
    }

    /**
     * R5/BR-COR-07: a reopened-and-re-approved result that changes the winner. Allowed only if the next-round
     * fixture that the old winner advanced into hasn't itself started (still SCHEDULED/LINEUPS_SET); otherwise the
     * bracket is locked and the caller must reject the reopen outright.
     */
    @Transactional
    public void replaceWinner(UUID tid, UUID matchId, UUID newWinnerTeamId) {
        MatchRow m = matches.find(tid, matchId).orElseThrow(FixtureService::matchNotFound);
        if (m.slotLabel() == null) {
            return;
        }
        String placeholder = "Winner " + m.slotLabel();
        for (MatchRow next : matches.findByPlaceholder(tid, placeholder)) {
            if (!("SCHEDULED".equals(next.status()) || "LINEUPS_SET".equals(next.status()))) {
                throw new ApiException(HttpStatus.CONFLICT, "BRACKET_LOCKED",
                        "The next round's match has already started, so the winner here can't be changed.");
            }
        }
        for (MatchRow next : matches.findByPlaceholder(tid, placeholder)) {
            if (placeholder.equals(next.homePlaceholder()) || newWinnerTeamId.equals(next.homeTeamId())) {
                matches.writeHomeWinner(tid, next.id(), newWinnerTeamId);
            } else if (placeholder.equals(next.awayPlaceholder()) || newWinnerTeamId.equals(next.awayTeamId())) {
                matches.writeAwayWinner(tid, next.id(), newWinnerTeamId);
            }
        }
    }

    /**
     * C-74: writes a standings-resolved playoff slot's real team onto its placeholder match row, called from
     * {@code StandingsService.onResultOfficial} once {@code StandingsEngine.fillPlayoffPlaceholders} resolves it.
     * Fills whichever side (home/away) is still a placeholder; a no-op if both sides are already filled.
     */
    @Transactional
    public void fillPlaceholder(UUID tid, UUID matchId, UUID teamId) {
        MatchRow next = matches.find(tid, matchId).orElse(null);
        if (next == null) {
            return;
        }
        if (next.homePlaceholder() != null && next.homeTeamId() == null) {
            matches.writeHomeWinner(tid, matchId, teamId);
        } else if (next.awayPlaceholder() != null && next.awayTeamId() == null) {
            matches.writeAwayWinner(tid, matchId, teamId);
        }
    }

    /**
     * AC-COR-05 / BR-COR-07: updates a pre-start playoff slot's teams when a league correction changes standings.
     */
    @Transactional
    public void replacePlayoffPair(UUID tid, UUID matchId, UUID homeTeamId, UUID awayTeamId) {
        MatchRow next = matches.find(tid, matchId).orElse(null);
        if (next == null) {
            return;
        }
        if (!"SCHEDULED".equals(next.status()) && !"LINEUPS_SET".equals(next.status())) {
            return;
        }
        if (next.homePlaceholder() != null && homeTeamId != null && !homeTeamId.equals(next.homeTeamId())) {
            matches.writeHomeWinner(tid, matchId, homeTeamId);
        }
        if (next.awayPlaceholder() != null && awayTeamId != null && !awayTeamId.equals(next.awayTeamId())) {
            matches.writeAwayWinner(tid, matchId, awayTeamId);
        }
    }

    // ---------------------------------------------------------------- helpers

    List<MatchView> views(UUID tid, List<MatchRow> rows) {
        Map<UUID, String> teamNames = teams.list(tid).stream().collect(java.util.stream.Collectors.toMap(TeamRow::id, TeamRow::name));
        boolean leaguePending = rows.stream()
                .filter(m -> "LEAGUE".equals(m.stage()))
                .anyMatch(m -> !"OFFICIAL".equals(m.status()) && !"WALKOVER".equals(m.status())
                        && !"ABANDONED_BOTH_ABSENT".equals(m.status()));
        return rows.stream().map(m -> view(m, teamNames, leaguePending)).toList();
    }

    MatchView view(UUID tid, MatchRow m) {
        Map<UUID, String> teamNames = teams.list(tid).stream().collect(java.util.stream.Collectors.toMap(TeamRow::id, TeamRow::name));
        boolean leaguePending = "PLAYOFF".equals(m.stage()) && matches.list(tid).stream()
                .filter(other -> "LEAGUE".equals(other.stage()))
                .anyMatch(other -> !"OFFICIAL".equals(other.status()) && !"WALKOVER".equals(other.status())
                        && !"ABANDONED_BOTH_ABSENT".equals(other.status()));
        return view(m, teamNames, leaguePending);
    }

    private static MatchView view(MatchRow m, Map<UUID, String> teamNames, boolean leaguePending) {
        Integer round = m.roundRobinRound() != null ? m.roundRobinRound() : m.knockoutRound();
        String pendingReason = ("PLAYOFF".equals(m.stage()) && (m.homeTeamId() == null || m.awayTeamId() == null) && leaguePending)
                ? "Waiting for a league result"
                : null;
        return new MatchView(m.id(), m.stage(), round, m.slotLabel(), ref(m.homeTeamId(), teamNames),
                m.homePlaceholder(), ref(m.awayTeamId(), teamNames), m.awayPlaceholder(), m.bye(), m.scheduledDate(),
                m.scheduledTime(), m.court(), m.status(), ref(m.winnerTeamId(), teamNames), m.walkoverReason(),
                ref(m.repeatBowlerTeamId(), teamNames), m.version(), m.matchOrder(), m.rescheduled(), m.rescheduleReason(),
                pendingReason);
    }

    private static MatchTeamRef ref(UUID teamId, Map<UUID, String> teamNames) {
        return teamId == null ? null : new MatchTeamRef(teamId, teamNames.get(teamId));
    }

    Rules currentRules(UUID tid) {
        return rulesRepo.find(tid).orElseThrow(TournamentService::notFound).rules();
    }

    static ApiException matchNotFound() {
        return ApiException.notFound("MATCH_NOT_FOUND", "Match not found.");
    }

    private static ApiException staleMatch(MatchRow m) {
        return new ApiException(HttpStatus.CONFLICT, "STALE_MATCH",
                "Someone changed this match in another tab. Reload to see it.", List.of(), Map.of("currentVersion", m.version()));
    }
}
