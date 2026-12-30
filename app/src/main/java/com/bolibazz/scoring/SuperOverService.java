package com.bolibazz.scoring;

import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.scoring.DeliveryRepository.DeliveryRow;
import com.bolibazz.scoring.ScoringDtos.SuperOverStartRequest;
import com.bolibazz.scoring.ScoringMatchRepository.ScoringMatchRow;
import com.bolibazz.scoring.SuperOverRepository.SuperOverRow;
import com.bolibazz.scoring.rules.SuperOverEligibility;
import com.bolibazz.scoring.rules.SuperOverEligibility.SuperOverRound;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.viewer.TournamentEventService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Super Overs (LLD §B.4, BR-SO-01 to 05): nominated batters/bowler per team, chained rounds until a winner.
 * Scoring itself reuses {@link ScoringService#recordBall} with {@code innings = "SO" + round} for team A's turn
 * and {@code "SO" + round + "B"} for team B's (P-58's single-`delivery`-table reuse, extended per-round to the two
 * team-innings a Super Over needs - not spelled out letter-for-letter in the LLD, see shortcut note below).
 */
@Service
public class SuperOverService {

    private final ScoringMatchRepository matches;
    private final SuperOverRepository superOvers;
    private final DeliveryRepository deliveries;
    private final SquadMemberRepository squadMembers;
    private final Audit audit;
    private final TournamentEventService events;

    public SuperOverService(ScoringMatchRepository matches, SuperOverRepository superOvers,
                            DeliveryRepository deliveries, SquadMemberRepository squadMembers, Audit audit,
                            TournamentEventService events) {
        this.matches = matches;
        this.superOvers = superOvers;
        this.deliveries = deliveries;
        this.squadMembers = squadMembers;
        this.audit = audit;
        this.events = events;
    }

    @Transactional
    public ScoringMatchRow start(UUID tid, UUID matchId, int expectedVersion, SuperOverStartRequest body,
                                 Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        ScoringService.requireVersion(m, expectedVersion);
        if (!"SUPER_OVER".equals(m.status()) || m.currentInnings() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "SUPER_OVER_NOT_EXPECTED",
                    "A Super Over can only start when the match is tied and awaiting nominations.");
        }
        if (body == null || body.teamABatters() == null || body.teamABatters().size() != 3
                || body.teamBBatters() == null || body.teamBBatters().size() != 3
                || body.teamABowler() == null || body.teamBBowler() == null) {
            throw ApiException.unprocessable("SUPER_OVER_NOMINATION_INVALID", "Nominate exactly 3 batters and 1 bowler per team.");
        }
        List<SuperOverRound> prior = priorRounds(tid, matchId);
        for (UUID batter : body.teamABatters()) {
            if (!SuperOverEligibility.canBat(batter, prior)) {
                throw ApiException.unprocessable("SUPER_OVER_PLAYER_INELIGIBLE", "A dismissed Super Over batter can't return.");
            }
        }
        for (UUID batter : body.teamBBatters()) {
            if (!SuperOverEligibility.canBat(batter, prior)) {
                throw ApiException.unprocessable("SUPER_OVER_PLAYER_INELIGIBLE", "A dismissed Super Over batter can't return.");
            }
        }
        if (!SuperOverEligibility.canBowl(body.teamABowler(), prior) || !SuperOverEligibility.canBowl(body.teamBBowler(), prior)) {
            throw ApiException.unprocessable("SUPER_OVER_PLAYER_INELIGIBLE", "That bowler can't repeat in the next Super Over.");
        }
        int round = superOvers.byMatch(tid, matchId).size() + 1;
        superOvers.insert(Ids.newId(), tid, matchId, round, body.teamABatters(), body.teamBBatters(), body.teamABowler(),
                body.teamBBowler());
        matches.setStatus(tid, matchId, "SUPER_OVER", expectedVersion);
        matches.setCurrentInnings(tid, matchId, "SO" + round);
        audit.record(tid, actor, actorId, "SUPER_OVER_STARTED", "match", matchId, null, Map.of("round", round));
        events.publish(tid, "MATCH", matchId, "SUPER_OVER_STARTED", Map.of("round", round));
        return matches.find(tid, matchId).orElseThrow();
    }

    /** Called once both team-innings of a round are complete (BR-SO-02/03): tied again opens the next round. */
    @Transactional
    public ScoringMatchRow recordOutcome(UUID tid, UUID matchId, int expectedVersion, int roundNumber, UUID winnerTeamId,
                                         boolean tiedAgain, Audit.Actor actor, UUID actorId) {
        ScoringMatchRow m = matches.findForUpdate(tid, matchId).orElseThrow(ScoringService::matchNotFound);
        ScoringService.requireVersion(m, expectedVersion);
        if (!"SUPER_OVER".equals(m.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_SUPER_OVER", "This match isn't in a Super Over.");
        }
        if (!tiedAgain && (winnerTeamId == null
                || (!winnerTeamId.equals(m.homeTeamId()) && !winnerTeamId.equals(m.awayTeamId())))) {
            throw ApiException.unprocessable("INVALID_WINNER_TEAM", "Winner must be one of the two teams in this match.");
        }
        SuperOverRow round = superOvers.byMatch(tid, matchId).stream().filter(r -> r.roundNumber() == roundNumber)
                .findFirst().orElseThrow(() -> ApiException.notFound("SUPER_OVER_ROUND_NOT_FOUND", "Super Over round not found."));
        if (tiedAgain) {
            matches.enterSuperOverWaitingForNomination(tid, matchId);
            audit.record(tid, actor, actorId, "SUPER_OVER_TIED_AGAIN", "match", matchId, null, Map.of("round", roundNumber));
            return matches.find(tid, matchId).orElseThrow();
        }
        superOvers.setWinner(tid, round.id(), winnerTeamId);
        matches.setStatusAndResult(tid, matchId, "AWAITING_CONFIRMATION", "SUPER_OVER", winnerTeamId, expectedVersion);
        audit.record(tid, actor, actorId, "SUPER_OVER_WINNER_RECORDED", "match", matchId, null,
                Map.of("round", roundNumber, "winnerTeamId", winnerTeamId));
        events.publish(tid, "MATCH", matchId, "SUPER_OVER_WINNER_RECORDED", Map.of("round", roundNumber));
        return matches.find(tid, matchId).orElseThrow();
    }

    /**
     * One {@code SuperOverRound} per team per prior round (A's shape is per-team, not per-round-with-both-teams).
     * Team id is resolved from the nominated bowler's squad membership; dismissed batters come from that
     * round's recorded deliveries (innings {@code "SO<round>"} for team A's turn, {@code "SO<round>B"} for team B's
     * - the same shortcut-documented innings convention {@link #start} uses).
     */
    private List<SuperOverRound> priorRounds(UUID tid, UUID matchId) {
        List<SuperOverRound> out = new ArrayList<>();
        for (SuperOverRow r : superOvers.byMatch(tid, matchId)) {
            UUID teamAId = teamOf(tid, r.teamABowler());
            UUID teamBId = teamOf(tid, r.teamBBowler());
            out.add(new SuperOverRound(r.roundNumber(), teamAId, r.teamABowler(), dismissedIn(tid, matchId, "SO" + r.roundNumber())));
            out.add(new SuperOverRound(r.roundNumber(), teamBId, r.teamBBowler(), dismissedIn(tid, matchId, "SO" + r.roundNumber() + "B")));
        }
        return out;
    }

    private UUID teamOf(UUID tid, UUID squadMemberId) {
        return squadMembers.find(tid, squadMemberId).map(MemberRow::teamId).orElse(null);
    }

    private List<UUID> dismissedIn(UUID tid, UUID matchId, String innings) {
        return deliveries.byMatchAndInnings(tid, matchId, innings).stream()
                .filter(d -> !d.voided() && !"RETIRED_HURT".equals(d.outcome()))
                .map(DeliveryRow::dismissedSquadMemberId).filter(java.util.Objects::nonNull).toList();
    }
}
