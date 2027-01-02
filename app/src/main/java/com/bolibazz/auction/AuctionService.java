package com.bolibazz.auction;

import com.bolibazz.auction.AuctionBidRepository.BidRow;
import com.bolibazz.auction.AuctionDtos.*;
import com.bolibazz.auction.AuctionLotRepository.LotRow;
import com.bolibazz.auction.AuctionRepository.AuctionRow;
import com.bolibazz.auction.rules.AllocationSolver;
import com.bolibazz.auction.rules.AllocationSolver.Feasibility;
import com.bolibazz.auction.rules.AuctionDraw;
import com.bolibazz.auction.rules.AuctionState;
import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.auction.rules.AuctionState.TeamState;
import com.bolibazz.auction.rules.BidRules;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.fixtures.MatchRepository;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.registration.rules.PoolFeasibilityChecker;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.TournamentEventService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The auction itself: start, draw, bid, undo, close (LLD Â§B.4). Every write follows the fixed sequence
 * in the LLD: lock the tournament and the auction row, check the idempotency key, check If-Match, act,
 * write events, bump the version.
 */
@Service
public class AuctionService {

    private static final Logger log = LoggerFactory.getLogger(AuctionService.class);

    private final TournamentService tournamentService;
    private final TournamentRepository tournaments;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final ApplicantRepository applicants;
    private final AuctionRepository auctions;
    private final AuctionLotRepository lots;
    private final AuctionBidRepository bids;
    private final SquadMemberRepository squadMembers;
    private final PurseEntryRepository purseEntries;
    private final AuctionEventRepository events;
    private final TopupActivationRepository topupActivations;
    private final AuctionStateBuilder stateBuilder;
    private final MatchRepository matches;
    private final MatchLineupRepository lineups;
    private final Audit audit;
    private final TournamentEventService streamEvents;
    private final RandomGenerator rng = new Random();

    public AuctionService(TournamentService tournamentService, TournamentRepository tournaments, RulesRepository rulesRepo,
                          TeamRepository teams, ApplicantRepository applicants, AuctionRepository auctions,
                          AuctionLotRepository lots, AuctionBidRepository bids, SquadMemberRepository squadMembers,
                          PurseEntryRepository purseEntries, AuctionEventRepository events,
                          TopupActivationRepository topupActivations, AuctionStateBuilder stateBuilder,
                          MatchRepository matches, MatchLineupRepository lineups, Audit audit,
                          TournamentEventService streamEvents) {
        this.tournamentService = tournamentService;
        this.tournaments = tournaments;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.applicants = applicants;
        this.auctions = auctions;
        this.lots = lots;
        this.bids = bids;
        this.squadMembers = squadMembers;
        this.purseEntries = purseEntries;
        this.events = events;
        this.topupActivations = topupActivations;
        this.stateBuilder = stateBuilder;
        this.matches = matches;
        this.lineups = lineups;
        this.audit = audit;
        this.streamEvents = streamEvents;
    }

    // ================================================================== read

    @Transactional(readOnly = true)
    public AuctionStateView get(SessionUser user, UUID tid) {
        tournamentService.owned(user, tid);
        return view(auctions.find(tid).orElseThrow(AuctionService::notStarted));
    }

    @Transactional(readOnly = true)
    public List<AuctionEventView> history(SessionUser user, UUID tid, long afterSeq, int limit) {
        tournamentService.owned(user, tid);
        int safeLimit = Math.max(1, Math.min(limit, 500));
        Map<UUID, String> applicantNames = applicants.list(tid, null).stream()
                .collect(Collectors.toMap(ApplicantRow::id, ApplicantRow::name, (a, b) -> a));
        Map<UUID, String> teamNames = teams.list(tid).stream().collect(Collectors.toMap(TeamRow::id, TeamRow::name));
        return events.listAfter(tid, afterSeq, safeLimit).stream()
                .map(e -> new AuctionEventView(e.seq(), e.type(), e.round(), e.lotId(), e.applicantId(),
                        e.applicantId() == null ? null : applicantNames.get(e.applicantId()), e.teamId(),
                        e.teamId() == null ? null : teamNames.get(e.teamId()), e.amount(), e.reasonCode(), e.message(),
                        e.actorType(), e.actorId(), e.at()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AuctionTopupActivationView> topups(SessionUser user, UUID tid) {
        tournamentService.owned(user, tid);
        Map<UUID, String> teamNames = teams.list(tid).stream().collect(Collectors.toMap(TeamRow::id, TeamRow::name));
        return topupActivations.list(tid).stream()
                .map(a -> new AuctionTopupActivationView(a.teamId(), teamNames.get(a.teamId()), a.seq(), a.round(),
                        a.points(), a.feeInr(), a.activatedAt()))
                .toList();
    }

    // ================================================================== start

    @Transactional
    public AuctionStateView start(SessionUser user, UUID tid) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        if (t.auctionStartedAt() != null) {
            throw ApiException.unprocessable("AUCTION_ALREADY_STARTED", "The auction has already started.");
        }
        Rules rules = currentRules(tid);
        Limits limits = PoolFeasibilityChecker.limitsOf(rules);
        PoolFeasibilityChecker.RoleCounts counts = applicants.approvedCounts(tid);
        if (counts.total() != limits.requiredPool()) {
            throw ApiException.unprocessable("POOL_NOT_FULL",
                    "The pool must be exactly " + limits.requiredPool() + " approved players to start (currently " + counts.total() + ").");
        }
        auctions.requireDrawClosed(tid);
        // Include pre-auction captain debits in feasibility. A failed check rolls back the credits.
        for (TeamRow team : teams.list(tid)) {
            purseEntries.insert(Ids.newId(), tid, team.id(), "START", rules.purse(), null, null);
        }
        AuctionState initial = stateBuilder.build(tid, rules);
        Feasibility feasibility = AllocationSolver.check(initial);
        if (!feasibility.ok()) {
            Violation v = feasibility.violation();
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "AUCTION_INFEASIBLE", v.message(), List.of(v), Map.of());
        }
        tournaments.markAuctionStarted(tid); // C-38: locks the auction-settings fields (LockPolicy.AUCTION_FIELDS)
        auctions.insert(tid);
        writeEvent(tid, "AUCTION_STARTED", 1, null, null, null, null, null, null, true, Audit.Actor.ORGANIZER, user.id(), null);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "AUCTION_STARTED", "auction", tid, null, null);
        return view(auctions.find(tid).orElseThrow());
    }

    // ================================================================== pause / resume

    @Transactional
    public AuctionStateView pause(SessionUser user, UUID tid, int ifMatchVersion) {
        Gate g = gate(user, tid, null, ifMatchVersion);
        if ("FINISHED".equals(g.auction().status())) {
            throw ApiException.unprocessable("AUCTION_FINISHED", "The auction has finished.");
        }
        if ("PAUSED".equals(g.auction().status())) {
            return view(g.auction());
        }
        auctions.pause(tid);
        writeEvent(tid, "AUCTION_PAUSED", g.auction().round(), g.auction().currentLotId(), null, null, null, null,
                "Auction paused.", true, Audit.Actor.ORGANIZER, user.id(), null);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "AUCTION_PAUSED", "auction", tid, null, null);
        return view(auctions.find(tid).orElseThrow());
    }

    @Transactional
    public AuctionStateView resume(SessionUser user, UUID tid, int ifMatchVersion) {
        Gate g = gate(user, tid, null, ifMatchVersion);
        if ("FINISHED".equals(g.auction().status())) {
            throw ApiException.unprocessable("AUCTION_FINISHED", "The auction has finished.");
        }
        if ("RUNNING".equals(g.auction().status())) {
            return view(g.auction());
        }
        auctions.resume(tid);
        writeEvent(tid, "AUCTION_RESUMED", g.auction().round(), g.auction().currentLotId(), null, null, null, null,
                "Auction resumed.", true, Audit.Actor.ORGANIZER, user.id(), null);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "AUCTION_RESUMED", "auction", tid, null, null);
        return view(auctions.find(tid).orElseThrow());
    }

    // ================================================================== reset

    @Transactional
    public void resetAuction(SessionUser user, UUID tid, int ifMatchVersion, ResetAuctionRequest body) {
        Gate g = gate(user, tid, null, ifMatchVersion);
        String reason = body == null || body.reason() == null ? "" : body.reason().trim();
        if (reason.length() < 5) {
            throw ApiException.unprocessable("REASON_REQUIRED",
                    "Give a reason of at least 5 characters for stopping and resetting the auction.");
        }
        String confirm = body.confirmText() == null ? "" : body.confirmText().trim();
        if (!"RESET AUCTION".equals(confirm)) {
            throw ApiException.unprocessable("CONFIRM_MISMATCH", "Type RESET AUCTION exactly to confirm.");
        }
        if (matches.anyNonScheduled(tid) || lineups.existsForTournament(tid)) {
            throw new ApiException(HttpStatus.CONFLICT, "AUCTION_RESET_BLOCKED",
                    "Cannot stop & reset the auction once lineups are set or matches have started.");
        }
        matches.deleteScheduled(tid);
        auctions.resetAuctionData(tid);
        tournaments.clearAuctionStarted(tid);
        writeEvent(tid, "AUCTION_RESET", g.auction().round(), null, null, null, null, null, reason, true,
                Audit.Actor.ORGANIZER, user.id(), null);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "AUCTION_RESET", "auction", tid, null,
                Map.of("reason", reason));
    }

    // ================================================================== next

    @Transactional
    public AuctionStateView next(SessionUser user, UUID tid, int ifMatchVersion, UUID idempotencyKey) {
        return next(user, tid, ifMatchVersion, idempotencyKey, null, null);
    }

    @Transactional
    public AuctionStateView next(SessionUser user, UUID tid, int ifMatchVersion, UUID idempotencyKey,
                                 String requestedRole, Integer requestedBasePrice) {
        Gate g = gate(user, tid, idempotencyKey, ifMatchVersion);
        if (g.alreadyDone()) {
            return view(g.auction());
        }
        if (g.auction().currentLotId() != null) {
            throw ApiException.unprocessable("LOT_OPEN", "Close or pass the current player before drawing the next one.");
        }
        if ("FINISHED".equals(g.auction().status())) {
            throw ApiException.unprocessable("AUCTION_FINISHED", "The auction has finished.");
        }
        if ("PAUSED".equals(g.auction().status())) {
            throw ApiException.unprocessable("AUCTION_PAUSED", "The auction is paused. Resume it to continue.");
        }
        Rules rules = currentRules(tid);
        int round = g.auction().round();
        List<Remaining> pool = stateBuilder.poolForRound(tid, round, rules);

        // Optional organizer-selected category & base price filter: draw strictly from that group only.
        if ((requestedRole != null && !requestedRole.isBlank()) || requestedBasePrice != null) {
            String roleFilter = requestedRole == null || requestedRole.isBlank() ? null : requestedRole.trim().toUpperCase();
            List<Remaining> filtered = pool.stream()
                    .filter(p -> (roleFilter == null || p.role().name().equals(roleFilter))
                            && (requestedBasePrice == null || p.price() == requestedBasePrice))
                    .toList();
            if (!filtered.isEmpty()) {
                String nextRoleName = roleFilter != null ? roleFilter : filtered.get(0).role().name();
                selectRoleIfChanged(tid, round, g.auction(), nextRoleName, user.id());
                drawPlayer(tid, round, filtered, idempotencyKey);
                return view(auctions.find(tid).orElseThrow());
            }
            // No fresh players left in this group: restart UNSOLD players from the same group only.
            List<LotRow> unsoldInGroup = lots.listByStatus(tid, "UNSOLD").stream()
                    .filter(l -> l.round() == round
                            && (roleFilter == null || l.role().equals(roleFilter))
                            && (requestedBasePrice == null || l.openingPrice() == requestedBasePrice))
                    .toList();
            if (!unsoldInGroup.isEmpty()) {
                String nextRoleName = roleFilter != null ? roleFilter : unsoldInGroup.get(0).role();
                selectRoleIfChanged(tid, round, g.auction(), nextRoleName, user.id());
                reopenUnsoldPlayer(tid, round, unsoldInGroup, idempotencyKey);
                return view(auctions.find(tid).orElseThrow());
            }
            throw ApiException.unprocessable("POOL_GROUP_EMPTY",
                    "All players in the selected category and base price are already sold.");
        }

        if (g.auction().currentRole() != null) {
            String activeRole = g.auction().currentRole();
            List<Remaining> inSet = pool.stream().filter(p -> p.role().name().equals(activeRole)).toList();
            List<LotRow> roundLots = lots.listByRound(tid, round);
            Integer activePrice = null;
            for (int i = roundLots.size() - 1; i >= 0; i--) {
                LotRow l = roundLots.get(i);
                if (activeRole.equals(l.role())) {
                    activePrice = l.openingPrice();
                    break;
                }
            }
            // 1) Stay in the active (role + basePrice) group until all fresh players are drawn.
            if (activePrice != null) {
                int priceToMatch = activePrice;
                List<Remaining> freshInGroup = inSet.stream().filter(p -> p.price() == priceToMatch).toList();
                if (!freshInGroup.isEmpty()) {
                    drawPlayer(tid, round, freshInGroup, idempotencyKey);
                    return view(auctions.find(tid).orElseThrow());
                }
                // 2) Restart UNSOLD players from this same (role + basePrice) group before moving to the next group.
                List<LotRow> unsoldInGroup = roundLots.stream()
                        .filter(l -> activeRole.equals(l.role())
                                && l.openingPrice() == priceToMatch
                                && "UNSOLD".equals(l.status()))
                        .toList();
                if (!unsoldInGroup.isEmpty()) {
                    reopenUnsoldPlayer(tid, round, unsoldInGroup, idempotencyKey);
                    return view(auctions.find(tid).orElseThrow());
                }
            }
            // 3) Current (role + basePrice) group is fully sold: move to the next lowest basePrice in the same role.
            if (!inSet.isEmpty()) {
                int nextPrice = inSet.stream().mapToInt(Remaining::price).min().orElseThrow();
                List<Remaining> nextGroup = inSet.stream().filter(p -> p.price() == nextPrice).toList();
                drawPlayer(tid, round, nextGroup, idempotencyKey);
                return view(auctions.find(tid).orElseThrow());
            }
            // 4) No fresh players left in this role, but check if any UNSOLD lots remain in this role before switching roles.
            List<LotRow> unsoldInRole = roundLots.stream()
                    .filter(l -> activeRole.equals(l.role()) && "UNSOLD".equals(l.status()))
                    .toList();
            if (!unsoldInRole.isEmpty()) {
                int nextPrice = unsoldInRole.stream().mapToInt(LotRow::openingPrice).min().orElseThrow();
                List<LotRow> nextUnsoldGroup = unsoldInRole.stream()
                        .filter(l -> l.openingPrice() == nextPrice)
                        .toList();
                reopenUnsoldPlayer(tid, round, nextUnsoldGroup, idempotencyKey);
                return view(auctions.find(tid).orElseThrow());
            }
        }

        Set<Role> rolesWithPlayers = pool.stream().map(Remaining::role).collect(Collectors.toSet());
        if (!rolesWithPlayers.isEmpty()) {
            Role nextRole = AuctionDraw.nextSet(rolesWithPlayers.stream().sorted().toList(), rng);
            List<String> newOrder = new ArrayList<>(g.auction().setOrder());
            newOrder.add(nextRole.name());
            auctions.setOrder(tid, newOrder, nextRole.name());
            writeEvent(tid, "SET_DRAWN", round, null, null, null, null, null, nextRole.name() + " drawn.", true,
                    Audit.Actor.SYSTEM, null, idempotencyKey);
            return view(auctions.find(tid).orElseThrow());
        }

        // The round is exhausted (BR-RND-02 to 08).
        if (round == 1) {
            if (lots.listByStatus(tid, "UNSOLD").isEmpty()) {
                finishIfComplete(tid, rules, idempotencyKey);
            } else {
                auctions.startRound2(tid);
                writeEvent(tid, "ROUND_2_STARTED", 2, null, null, null, null, null, null, true, Audit.Actor.SYSTEM, null, idempotencyKey);
            }
            return view(auctions.find(tid).orElseThrow());
        }
        // Round 2 exhausted: the final random valid-allocation draw (BR-RND-05), then finish.
        List<LotRow> pending = lots.listByStatus(tid, "PENDING");
        if (pending.isEmpty()) {
            finishIfComplete(tid, rules, idempotencyKey);
            return view(auctions.find(tid).orElseThrow());
        }
        AuctionState state = stateBuilder.build(tid, rules);
        Map<UUID, UUID> allocation;
        try {
            allocation = AllocationSolver.randomAllocation(state, rng).orElseThrow(
                    () -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "ALLOCATION_BUG",
                            "No valid final allocation was found; this should never happen (BR-RND-08)."));
        } catch (AllocationSolver.SolverBudgetExceeded e) {
            throw ApiException.unprocessable("SOLVER_BUDGET",
                    "Can't confirm the final draw within budget; try again.");
        }
        Map<UUID, LotRow> lotByApplicant = pending.stream().collect(Collectors.toMap(LotRow::applicantId, l -> l));
        boolean first = true;
        for (Map.Entry<UUID, UUID> e : allocation.entrySet()) {
            LotRow lot = lotByApplicant.get(e.getKey());
            if (lot == null) {
                continue; // not a PENDING applicant in this round (shouldn't happen - defensive)
            }
            automaticSale(tid, lot, e.getValue(), first ? idempotencyKey : null);
            first = false;
        }
        writeEvent(tid, "RANDOM_DRAW", 2, null, null, null, null, null, null, true, Audit.Actor.SYSTEM, null, null);
        finishIfComplete(tid, rules, null);
        return view(auctions.find(tid).orElseThrow());
    }

    private void selectRoleIfChanged(UUID tid, int round, AuctionRow auction, String nextRoleName, UUID userId) {
        if (!nextRoleName.equals(auction.currentRole())) {
            List<String> newOrder = new ArrayList<>(auction.setOrder());
            if (!newOrder.contains(nextRoleName)) {
                newOrder.add(nextRoleName);
            }
            auctions.setOrder(tid, newOrder, nextRoleName);
            writeEvent(tid, "SET_DRAWN", round, null, null, null, null, null, nextRoleName + " selected.", true,
                    Audit.Actor.ORGANIZER, userId, null);
        }
    }

    private void drawPlayer(UUID tid, int round, List<Remaining> inSet, UUID idempotencyKey) {
        Remaining chosen = AuctionDraw.nextPlayer(inSet, rng);
        int seq = lots.maxDrawSeq(tid, round) + 1;
        UUID lotId = Ids.newId();
        lots.insert(lotId, tid, chosen.applicantId(), round, chosen.role().name(), chosen.price(), chosen.groupName(), seq);
        auctions.openLot(tid, lotId);
        writeEvent(tid, "PLAYER_DRAWN", round, lotId, chosen.applicantId(), null, chosen.price(), null, null, true,
                Audit.Actor.SYSTEM, null, idempotencyKey);
    }

    private void reopenUnsoldPlayer(UUID tid, int round, List<LotRow> unsoldInGroup, UUID idempotencyKey) {
        LotRow chosen = unsoldInGroup.get(rng.nextInt(unsoldInGroup.size()));
        int seq = lots.maxDrawSeq(tid, round) + 1;
        lots.reopen(tid, chosen.id(), seq);
        auctions.openLot(tid, chosen.id());
        writeEvent(tid, "PLAYER_DRAWN", round, chosen.id(), chosen.applicantId(), null, chosen.openingPrice(), null,
                "Unsold player restarted from the same group.", true, Audit.Actor.SYSTEM, null, idempotencyKey);
    }

    // ================================================================== bid

    @Transactional
    public AuctionBidResult bid(SessionUser user, UUID tid, UUID lotId, UUID teamId, int amount, int ifMatchVersion,
                                UUID idempotencyKey) {
        Gate g = gate(user, tid, idempotencyKey, ifMatchVersion);
        if (g.alreadyDone()) {
            return new AuctionBidResult(false, null, view(g.auction()));
        }
        if ("PAUSED".equals(g.auction().status())) {
            throw ApiException.unprocessable("AUCTION_PAUSED", "The auction is paused. Resume it to continue.");
        }
        LotRow lot = lots.findForUpdate(tid, lotId).orElseThrow(AuctionService::lotNotFound);
        if (!"OPEN".equals(lot.status()) || !lot.id().equals(g.auction().currentLotId())) {
            throw ApiException.unprocessable("LOT_CLOSED", "This player's lot is closed.");
        }
        Rules rules = currentRules(tid);
        AuctionState state = stateBuilder.build(tid, rules);
        TeamState teamState = state.teams().stream().filter(t -> t.id().equals(teamId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
        Role role = Role.valueOf(lot.role());
        Integer highest = bids.highestActive(tid, lotId).map(BidRow::amount).orElse(null);

        Optional<Violation> violation = BidRules.minimum(amount, lot.openingPrice(), highest, rules.minIncrement())
                .or(() -> BidRules.teamFit(teamState, role, lot.openingPrice(), amount, state.limits()));
        if (violation.isEmpty()) {
            Feasibility f = AllocationSolver.checkAssignment(state, lot.applicantId(), teamId, amount);
            if (!f.ok()) {
                violation = Optional.of(f.violation());
            }
        }
        if (violation.isPresent()) {
            Violation v = violation.get();
            // P-45: commit the block, then return a result object; the controller throws (so the write isn't rolled back).
            writeEvent(tid, "BID_BLOCKED", lot.round(), lotId, lot.applicantId(), teamId, amount, v.code(), v.message(),
                    false, Audit.Actor.ORGANIZER, user.id(), idempotencyKey);
            return new AuctionBidResult(true, v, view(auctions.find(tid).orElseThrow()));
        }
        int seq = bids.maxSeq(tid, lotId) + 1;
        bids.insert(Ids.newId(), tid, lotId, teamId, amount, seq, user.id());
        writeEvent(tid, "BID", lot.round(), lotId, lot.applicantId(), teamId, amount, null, null, true,
                Audit.Actor.ORGANIZER, user.id(), idempotencyKey);
        auctions.touch(tid);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "BID_PLACED", "auction_lot", lotId, null,
                Map.of("teamId", teamId, "amount", amount));
        return new AuctionBidResult(false, null, view(auctions.find(tid).orElseThrow()));
    }

    // ================================================================== undo

    @Transactional
    public AuctionStateView undoLastBid(SessionUser user, UUID tid, UUID lotId, int ifMatchVersion) {
        Gate g = gate(user, tid, null, ifMatchVersion);
        if ("PAUSED".equals(g.auction().status())) {
            throw ApiException.unprocessable("AUCTION_PAUSED", "The auction is paused. Resume it to continue.");
        }
        LotRow lot = lots.findForUpdate(tid, lotId).orElseThrow(AuctionService::lotNotFound);
        if (!"OPEN".equals(lot.status())) {
            throw ApiException.unprocessable("LOT_CLOSED", "This player's lot is closed.");
        }
        BidRow highest = bids.highestActive(tid, lotId).orElseThrow(
                () -> ApiException.unprocessable("NO_BID_TO_UNDO", "There's no bid to undo."));
        bids.undo(tid, highest.id(), user.id());
        writeEvent(tid, "BID_UNDONE", lot.round(), lotId, lot.applicantId(), highest.teamId(), highest.amount(), null,
                null, true, Audit.Actor.ORGANIZER, user.id(), null);
        auctions.touch(tid);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "BID_UNDONE", "auction_bid", highest.id(), null, null);
        return view(auctions.find(tid).orElseThrow());
    }

    // ================================================================== close

    @Transactional
    public AuctionCloseResult close(SessionUser user, UUID tid, UUID lotId, int ifMatchVersion, UUID idempotencyKey) {
        Gate g = gate(user, tid, idempotencyKey, ifMatchVersion);
        if (g.alreadyDone()) {
            return new AuctionCloseResult(view(g.auction()), List.of());
        }
        if ("PAUSED".equals(g.auction().status())) {
            throw ApiException.unprocessable("AUCTION_PAUSED", "The auction is paused. Resume it to continue.");
        }
        LotRow lot = lots.findForUpdate(tid, lotId).orElseThrow(AuctionService::lotNotFound);
        if (!"OPEN".equals(lot.status()) || !lot.id().equals(g.auction().currentLotId())) {
            throw ApiException.unprocessable("LOT_CLOSED", "This player's lot is already closed.");
        }
        Optional<BidRow> highest = bids.highestActive(tid, lotId);
        if (highest.isPresent()) {
            BidRow b = highest.get();
            UUID memberId = Ids.newId();
            squadMembers.insert(memberId, tid, b.teamId(), lot.applicantId(), lot.role(), b.amount(), "BID", lot.round(), lot.id(), null);
            purseEntries.insert(Ids.newId(), tid, b.teamId(), "SALE", -b.amount(), memberId, null);
            lots.close(tid, lotId, "SOLD");
            writeEvent(tid, "SOLD", lot.round(), lotId, lot.applicantId(), b.teamId(), b.amount(), null, null, true,
                    Audit.Actor.ORGANIZER, user.id(), idempotencyKey);
        } else {
            String newStatus = lot.round() == 1 ? "UNSOLD" : "PENDING";
            lots.close(tid, lotId, newStatus);
            writeEvent(tid, newStatus, lot.round(), lotId, lot.applicantId(), null, null, null, null, true,
                    Audit.Actor.ORGANIZER, user.id(), idempotencyKey);
        }
        auctions.closeLot(tid);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "AUCTION_LOT_CLOSED", "auction_lot", lotId, null,
                Map.of("sold", highest.isPresent()));

        List<AuctionAutomaticSale> autoSales = List.of();
        if (lot.round() == 2) {
            autoSales = autoAssignLoop(tid, currentRules(tid));
        }
        return new AuctionCloseResult(view(auctions.find(tid).orElseThrow()), autoSales);
    }

    /** BR-RND-04, 06, 07: repeatedly assign a PENDING player who only one team can still take. */
    private List<AuctionAutomaticSale> autoAssignLoop(UUID tid, Rules rules) {
        List<AuctionAutomaticSale> out = new ArrayList<>();
        boolean changed = true;
        while (changed) {
            changed = false;
            AuctionState state = stateBuilder.build(tid, rules);
            for (LotRow pending : lots.listByStatus(tid, "PENDING")) {
                boolean stillRemaining = state.remaining().stream().anyMatch(r -> r.applicantId().equals(pending.applicantId()));
                if (!stillRemaining) {
                    continue;
                }
                List<UUID> canTake = AllocationSolver.teamsThatCanTake(state, pending.applicantId());
                if (canTake.size() == 1) {
                    out.add(automaticSale(tid, pending, canTake.get(0), null));
                    changed = true;
                    break; // purses/role counts changed: restart with a fresh state
                }
            }
        }
        return out;
    }

    private AuctionAutomaticSale automaticSale(UUID tid, LotRow lot, UUID teamId, UUID idempotencyKey) {
        UUID memberId = Ids.newId();
        int price = lot.openingPrice();
        squadMembers.insert(memberId, tid, teamId, lot.applicantId(), lot.role(), price, "AUTOMATIC", lot.round(), lot.id(), null);
        purseEntries.insert(Ids.newId(), tid, teamId, "AUTOMATIC_SALE", -price, memberId, null);
        lots.close(tid, lot.id(), "SOLD");
        writeEvent(tid, "AUTOMATIC_SALE", lot.round(), lot.id(), lot.applicantId(), teamId, price, null, null, true,
                Audit.Actor.SYSTEM, null, idempotencyKey);
        auctions.touch(tid);
        String applicantName = applicants.find(tid, lot.applicantId()).map(ApplicantRow::name).orElse("");
        String teamName = teams.find(tid, teamId).map(TeamRow::name).orElse("");
        return new AuctionAutomaticSale(lot.applicantId(), applicantName, teamId, teamName, price);
    }

    /** BR-RND-08: every approved player assigned once, every squad full, every role within limits, no negative purse. */
    private void finishIfComplete(UUID tid, Rules rules, UUID idempotencyKey) {
        AuctionState state = stateBuilder.build(tid, rules);
        Limits limits = state.limits();
        if (!state.remaining().isEmpty()) {
            throw bug(tid, "Finished with " + state.remaining().size() + " players still unassigned.");
        }
        for (TeamState t : state.teams()) {
            if (t.counts().total() != limits.squadSize()) {
                throw bug(tid, t.name() + " has " + t.counts().total() + " players, not " + limits.squadSize() + ".");
            }
            if (t.pointsLeft() < 0) {
                throw bug(tid, t.name() + " has a negative purse (" + t.pointsLeft() + ").");
            }
            for (Role r : Role.values()) {
                if (t.counts().of(r) < limits.of(r).min() || t.counts().of(r) > limits.of(r).max()) {
                    throw bug(tid, t.name() + " has " + t.counts().of(r) + " " + r + " (limits " + limits.of(r) + ").");
                }
            }
        }
        auctions.finish(tid);
        writeEvent(tid, "AUCTION_FINISHED", null, null, null, null, null, null, null, true, Audit.Actor.SYSTEM, null, idempotencyKey);
    }

    private ApiException bug(UUID tid, String detail) {
        log.error("BR-RND-08 assertion failed for tournament {}: {}", tid, detail);
        return new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "AUCTION_INCOMPLETE",
                "Something is wrong with the auction's final state; support has been notified.");
    }

    // ================================================================== write sequence (LLD Â§B.4)

    private record Gate(TournamentRow tournament, AuctionRow auction, boolean alreadyDone) {
    }

    private Gate gate(SessionUser user, UUID tid, UUID idempotencyKey, Integer ifMatchVersion) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        AuctionRow a = auctions.findForUpdate(tid).orElseThrow(AuctionService::notStarted);
        if (idempotencyKey != null && events.existsByIdempotencyKey(tid, idempotencyKey)) {
            return new Gate(t, a, true); // P-44: a retry does nothing, returns the current state
        }
        if (ifMatchVersion != null && ifMatchVersion != a.version()) {
            throw staleAuction(a);
        }
        return new Gate(t, a, false);
    }

    private ApiException staleAuction(AuctionRow a) {
        return new ApiException(HttpStatus.CONFLICT, "STALE_AUCTION",
                "Someone changed the auction in another session. Reload to see the latest state.", List.of(),
                Map.of("state", view(a)));
    }

    private void writeEvent(UUID tid, String type, Integer round, UUID lotId, UUID applicantId, UUID teamId,
                            Integer amount, String reasonCode, String message, boolean isPublic, Audit.Actor actorType,
                            UUID actorId, UUID idempotencyKey) {
        events.insert(Ids.newId(), tid, events.nextSeq(tid), type, round, lotId, applicantId, teamId, amount,
                reasonCode, message, isPublic, actorType.name(), actorId, idempotencyKey);
        if (isPublic) {
            streamEvents.publish(tid, "AUCTION", null, type, Map.of());
        }
    }

    // ================================================================== view

    AuctionStateView view(AuctionRow a) {
        UUID tid = a.tournamentId();
        Rules rules = currentRules(tid);
        AuctionState state = stateBuilder.build(tid, rules);
        Limits limits = state.limits();
        Map<UUID, TeamState> byTeamId = state.teams().stream().collect(Collectors.toMap(TeamState::id, x -> x));

        AuctionLotView lotView = null;
        Role openRole = null;
        Integer openBasePrice = null;
        Integer openNextValid = null;
        UUID openApplicantId = null;
        if (a.currentLotId() != null) {
            LotRow lot = lots.find(tid, a.currentLotId()).orElseThrow();
            ApplicantRow applicant = applicants.find(tid, lot.applicantId()).orElseThrow();
            List<BidRow> lotBids = bids.listByLot(tid, lot.id());
            Map<UUID, String> teamNames = teams.list(tid).stream().collect(Collectors.toMap(TeamRow::id, TeamRow::name));
            List<AuctionBidView> bidViews = lotBids.stream()
                    .map(b -> new AuctionBidView(b.id(), b.teamId(), teamNames.get(b.teamId()), b.amount(), b.status(), b.createdAt()))
                    .toList();
            BidRow highest = lotBids.stream().filter(b -> "ACTIVE".equals(b.status()))
                    .max(Comparator.comparingInt(BidRow::seq)).orElse(null);
            AuctionHighestBid highestView = highest == null ? null
                    : new AuctionHighestBid(highest.teamId(), teamNames.get(highest.teamId()), highest.amount());
            int nextValid = highest == null ? lot.openingPrice() : highest.amount() + rules.minIncrement();
            String photoUrl = applicant.photoImageId() == null ? null
                    : "/api/v1/tournaments/" + tid + "/applicants/" + applicant.id() + "/photo?v="
                            + applicant.photoImageId().toString().substring(0, 12);
            lotView = new AuctionLotView(lot.id(), lot.applicantId(), applicant.name(), photoUrl, lot.role(),
                    lot.priceGroupName(), lot.openingPrice(), highestView, bidViews, nextValid);
            openRole = Role.valueOf(lot.role());
            openBasePrice = lot.openingPrice();
            openNextValid = nextValid;
            openApplicantId = lot.applicantId();
        }

        Role finalOpenRole = openRole;
        Integer finalOpenBasePrice = openBasePrice;
        Integer finalOpenNextValid = openNextValid;
        UUID finalOpenApplicantId = openApplicantId;
        List<AuctionTeamView> teamViews = teams.list(tid).stream().map(t -> {
            TeamState ts = byTeamId.get(t.id());
            Map<String, Integer> counts = new LinkedHashMap<>();
            Map<String, AuctionRoleLimit> roleLimits = new LinkedHashMap<>();
            for (Role r : Role.values()) {
                counts.put(r.name(), ts == null ? 0 : ts.counts().of(r));
                roleLimits.put(r.name(), new AuctionRoleLimit(limits.of(r).min(), limits.of(r).max()));
            }
            int filled = ts == null ? 0 : ts.counts().total();
            // BR-AUC-04/AC-AUC-05: same rule and precedence the bid endpoint enforces, so the "Tap a team"
            // screen's disabled reasons never disagree with what an actual tap would do.
            Violation blocked = null;
            if (ts != null && finalOpenRole != null && finalOpenBasePrice != null && finalOpenNextValid != null) {
                blocked = BidRules.teamFit(ts, finalOpenRole, finalOpenBasePrice, finalOpenNextValid, limits).orElse(null);
                if (blocked == null && finalOpenApplicantId != null) {
                    Feasibility f = AllocationSolver.checkAssignment(state, finalOpenApplicantId, t.id(), finalOpenNextValid);
                    if (!f.ok()) {
                        blocked = f.violation();
                    }
                }
            }
            String blockedCode = blocked == null ? null : blocked.code();
            String blockedMessage = blocked == null ? null : blocked.message();
            String logoUrl = t.logoSha() == null ? null
                    : "/api/v1/tournaments/" + tid + "/teams/" + t.id() + "/logo?v=" + t.logoSha().substring(0, 12);
            return new AuctionTeamView(t.id(), t.name(), logoUrl, ts == null ? rules.purse() : ts.pointsLeft(), filled,
                    limits.squadSize(), counts, roleLimits, blockedCode, blockedMessage);
        }).toList();

        List<Remaining> pool = stateBuilder.poolForRound(tid, a.round(), rules);
        AuctionSetProgress setProgress = null;
        if (a.currentRole() != null) {
            Role role = Role.valueOf(a.currentRole());
            int left = (int) pool.stream().filter(p -> p.role() == role).count();
            int total = left + (int) applicantsAlreadyDrawnThisRoundOfRole(tid, a.round(), role);
            setProgress = new AuctionSetProgress(a.currentRole(), left, total);
        }

        AuctionTopupsView topupsView = new AuctionTopupsView(a.topupsUsed(), rules.topupMax(), rules.topupPoints());
        Set<UUID> remainingIds = state.remaining().stream().map(Remaining::applicantId).collect(Collectors.toSet());
        List<UUID> unsoldApplicantIds = new ArrayList<>();
        Set<UUID> seenUnsold = new java.util.LinkedHashSet<>();
        for (LotRow l : lots.listByStatus(tid, "UNSOLD")) {
            if (remainingIds.contains(l.applicantId()) && seenUnsold.add(l.applicantId())) {
                unsoldApplicantIds.add(l.applicantId());
            }
        }
        for (LotRow l : lots.listByStatus(tid, "PENDING")) {
            if (remainingIds.contains(l.applicantId()) && seenUnsold.add(l.applicantId())) {
                unsoldApplicantIds.add(l.applicantId());
            }
        }
        return new AuctionStateView(a.status(), a.round(), a.currentRole(), setProgress, lotView, teamViews, topupsView,
                a.version(), unsoldApplicantIds);
    }

    private long applicantsAlreadyDrawnThisRoundOfRole(UUID tid, int round, Role role) {
        return lots.listByRound(tid, round).stream().filter(l -> l.role().equals(role.name())).count();
    }

    private Rules currentRules(UUID tid) {
        return rulesRepo.find(tid).orElseThrow(TournamentService::notFound).rules();
    }

    static ApiException notStarted() {
        return ApiException.notFound("AUCTION_NOT_FOUND", "The auction hasn't started yet.");
    }

    static ApiException lotNotFound() {
        return ApiException.notFound("LOT_NOT_FOUND", "Lot not found.");
    }
}
