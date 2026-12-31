package com.bolibazz.auction;

import com.bolibazz.auction.PurseEntryRepository.EntryRow;
import com.bolibazz.auction.SquadDtos.*;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.registration.rules.PoolFeasibilityChecker;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.IdempotencyRepository;
import com.bolibazz.tournament.PriceGroupRepository;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.TournamentEventService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Squads read model, post-auction withdrawal and replacement (LLD Â§B.4, BR-WDR-02 to 04). */
@Service
public class SquadService {

    private final TournamentService tournamentService;
    private final IdempotencyRepository keys;
    private final PriceGroupRepository priceGroups;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final ApplicantRepository applicants;
    private final com.bolibazz.registration.RefundRepository refunds;
    private final AuctionRepository auctions;
    private final AuctionEventRepository events;
    private final SquadMemberRepository squadMembers;
    private final PurseEntryRepository purseEntries;
    private final Audit audit;
    private final TournamentEventService streamEvents;

    public SquadService(TournamentService tournamentService, RulesRepository rulesRepo, TeamRepository teams,
                        ApplicantRepository applicants, com.bolibazz.registration.RefundRepository refunds,
                        AuctionRepository auctions, AuctionEventRepository events, SquadMemberRepository squadMembers,
                        PurseEntryRepository purseEntries, Audit audit, TournamentEventService streamEvents,
                        IdempotencyRepository keys, PriceGroupRepository priceGroups) {
        this.keys = keys;
        this.priceGroups = priceGroups;
        this.tournamentService = tournamentService;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.applicants = applicants;
        this.refunds = refunds;
        this.auctions = auctions;
        this.events = events;
        this.squadMembers = squadMembers;
        this.purseEntries = purseEntries;
        this.audit = audit;
        this.streamEvents = streamEvents;
    }

    // ================================================================== read

    @Transactional(readOnly = true)
    public List<SquadView> squads(SessionUser user, UUID tid) {
        tournamentService.owned(user, tid);
        List<EntryRow> allEntries = purseEntries.listByTournament(tid);
        List<MemberRow> allMembers = squadMembers.listByTournament(tid);
        Map<UUID, ApplicantRow> applicantById = applicants.list(tid, null).stream()
                .collect(java.util.stream.Collectors.toMap(ApplicantRow::id, a -> a, (a, b) -> a));
        return teams.list(tid).stream().map(t -> squadView(t, allEntries, allMembers, applicantById)).toList();
    }

    private SquadView squadView(TeamRow t, List<EntryRow> allEntries, List<MemberRow> allMembers,
                                Map<UUID, ApplicantRow> applicantById) {
        List<EntryRow> mine = allEntries.stream().filter(e -> e.teamId().equals(t.id())).toList();
        int start = sumByKind(mine, "START");
        int topups = sumByKind(mine, "TOPUP");
        int spent = -(sumByKind(mine, "SALE") + sumByKind(mine, "AUTOMATIC_SALE") + sumByKind(mine, "REPLACEMENT_CHARGE"));
        int refunded = sumByKind(mine, "REPLACEMENT_REFUND");
        int pointsLeft = mine.stream().mapToInt(EntryRow::points).sum();
        List<SquadMemberView> members = allMembers.stream().filter(m -> m.teamId().equals(t.id()))
                .map(m -> {
                    ApplicantRow a = applicantById.get(m.applicantId());
                    return new SquadMemberView(m.id(), m.applicantId(), a == null ? "" : a.name(),
                            m.role(), m.price(), m.acquiredVia(), m.status(), m.round(), m.replacesMemberId(),
                            a == null ? null : a.jerseySize(), photoUrl(t.tournamentId(), a));
                })
                .toList();
        return new SquadView(t.id(), t.name(), start, topups, spent, refunded, pointsLeft, members);
    }

    private SquadView squadViewFor(UUID tid, UUID teamId) {
        TeamRow t = teams.find(tid, teamId).orElseThrow();
        Map<UUID, ApplicantRow> applicantById = applicants.list(tid, null).stream()
                .collect(java.util.stream.Collectors.toMap(ApplicantRow::id, a -> a, (a, b) -> a));
        return squadView(t, purseEntries.listByTournament(tid), squadMembers.listByTournament(tid), applicantById);
    }

    private static int sumByKind(List<EntryRow> entries, String kind) {
        return entries.stream().filter(e -> e.kind().equals(kind)).mapToInt(EntryRow::points).sum();
    }

    @Transactional(readOnly = true)
    public List<SquadPurseEntryView> purseHistory(SessionUser user, UUID tid, UUID teamId) {
        tournamentService.owned(user, tid);
        teams.find(tid, teamId).orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
        return purseEntries.listByTeam(tid, teamId).stream()
                .map(e -> new SquadPurseEntryView(e.kind(), e.points(), e.at())).toList();
    }

    // ================================================================== pre-auction captain

    @Transactional
    public SquadView assignCaptain(SessionUser user, UUID tid, UUID teamId, UUID applicantId, UUID key) {
        tournamentService.ownedForUpdate(user, tid);
        String hash = "captain:" + tid + ":" + teamId + ":" + applicantId;
        if (!keys.claim(user.id(), key, hash)) {
            var entry = keys.find(user.id(), key).orElseThrow();
            if (!hash.equals(entry.requestHash()) || !tid.equals(entry.tournamentId())) {
                throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                        "Use a new request key for a different assignment.");
            }
            teams.find(tid, teamId).orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
            return squadViewFor(tid, teamId);
        }
        auctions.requireDrawClosed(tid);
        var result = commitCaptain(user, tid, teamId, applicantId);
        keys.complete(user.id(), key, tid, 200);
        return result;
    }

    SquadView commitCaptain(SessionUser user, UUID tid, UUID teamId, UUID applicantId) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        if (t.auctionStartedAt() != null) {
            throw ApiException.unprocessable("AUCTION_ALREADY_STARTED",
                    "Captains can only be assigned before the auction starts.");
        }
        TeamRow team = teams.find(tid, teamId).orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
        ApplicantRow applicant = applicants.find(tid, applicantId)
                .orElseThrow(() -> ApiException.notFound("APPLICANT_NOT_FOUND", "Player not found."));
        if (!"APPROVED".equals(applicant.status()) || applicant.approvedRole() == null) {
            throw ApiException.unprocessable("APPLICANT_NOT_APPROVED", "Only an approved player can be assigned as captain.");
        }
        List<MemberRow> members = squadMembers.listByTournament(tid);
        if (members.stream().anyMatch(m -> "ACTIVE".equals(m.status()) && "CAPTAIN".equals(m.acquiredVia())
                && teamId.equals(m.teamId()))) {
            throw new ApiException(HttpStatus.CONFLICT, "TEAM_ALREADY_HAS_CAPTAIN",
                    "This team already has a captain.");
        }
        boolean alreadyInSquad = members.stream()
                .anyMatch(m -> "ACTIVE".equals(m.status()) && m.applicantId().equals(applicantId));
        if (alreadyInSquad) {
            throw new ApiException(HttpStatus.CONFLICT, "PLAYER_ALREADY_ASSIGNED",
                    applicant.name() + " is already assigned to a team.");
        }
        Rules rules = rulesRepo.find(tid).orElseThrow(TournamentService::notFound).rules();
        int price = applicant.priceGroupId() == null ? rules.basePrice()
                : priceGroups.list(tid).stream()
                        .filter(g -> g.id().equals(applicant.priceGroupId()))
                        .map(PriceGroupRepository.PriceGroup::price)
                        .findFirst()
                        .orElse(rules.basePrice());
        UUID memberId = Ids.newId();
        squadMembers.insert(memberId, tid, team.id(), applicant.id(), applicant.approvedRole(), price, "CAPTAIN",
                null, null, null);
        purseEntries.insert(Ids.newId(), tid, team.id(), "SALE", -price, memberId, null);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "CAPTAIN_ASSIGNED", "squad_member", memberId, null,
                Map.of("teamId", team.id().toString(), "applicantId", applicant.id().toString(), "price", price));
        return squadViewFor(tid, team.id());
    }

    // ================================================================== withdrawal

    @Transactional
    public SquadAlreadyRecorded withdrawSold(SessionUser user, UUID tid, UUID memberId, String reason, Integer refundAmount) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        AuctionRepository.AuctionRow auction = auctions.findForUpdate(tid).orElseThrow(AuctionService::notStarted);
        if (!"FINISHED".equals(auction.status())) {
            throw ApiException.unprocessable("WITHDRAW_BEFORE_AUCTION_END", "Withdrawals happen after the auction finishes.");
        }
        MemberRow m = squadMembers.findForUpdate(tid, memberId)
                .orElseThrow(() -> ApiException.notFound("SQUAD_MEMBER_NOT_FOUND", "Squad member not found."));
        if ("WITHDRAWN".equals(m.status())) {
            return new SquadAlreadyRecorded(true, memberView(m)); // P-36
        }
        Rules rules = currentRules(tid);
        int proposed = rules.refundAfterAuctionStart() == Rules.Refund.FULL ? rules.registrationFeeInr() : 0;
        int recorded = refundAmount != null ? refundAmount : proposed;
        if (recorded < 0) {
            throw ApiException.unprocessable("REFUND_INVALID", "The refund amount can't be negative.");
        }
        if (recorded != proposed && (reason == null || reason.isBlank())) {
            throw ApiException.unprocessable("REASON_REQUIRED", "Give a reason for a different refund amount.");
        }
        String cleanReason = reason == null || reason.isBlank() ? null : reason.trim();
        squadMembers.withdraw(tid, memberId, cleanReason);
        applicants.withdraw(tid, m.applicantId(), user.id(), cleanReason); // APPROVED -> WITHDRAWN (P-47: sold lives in squad_member)
        String reasonCode = recorded == proposed ? "WITHDRAWAL_AFTER_AUCTION" : "ORGANIZER_OVERRIDE";
        refunds.insert(Ids.newId(), tid, m.applicantId(), reasonCode, proposed, recorded, cleanReason, user.id());
        long seq = events.nextSeq(tid);
        events.insert(Ids.newId(), tid, seq, "PLAYER_WITHDRAWN", null, null, m.applicantId(), m.teamId(), null, null,
                null, true, "ORGANIZER", user.id(), null);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "PLAYER_WITHDRAWN", "squad_member", memberId,
                Map.of("status", "ACTIVE"), Map.of("status", "WITHDRAWN", "refund", recorded));
        streamEvents.publish(tid, "SQUADS", null, "PLAYER_WITHDRAWN", Map.of());
        return new SquadAlreadyRecorded(false, memberView(squadMembers.find(tid, memberId).orElseThrow()));
    }

    private SquadMemberView memberView(MemberRow m) {
        ApplicantRow a = applicants.find(m.tournamentId(), m.applicantId()).orElse(null);
        String name = a == null ? "" : a.name();
        String jerseySize = a == null ? null : a.jerseySize();
        return new SquadMemberView(m.id(), m.applicantId(), name, m.role(), m.price(), m.acquiredVia(), m.status(),
                m.round(), m.replacesMemberId(), jerseySize, photoUrl(m.tournamentId(), a));
    }

    private static String photoUrl(UUID tid, ApplicantRow a) {
        return a == null || a.photoImageId() == null ? null
                : "/api/v1/tournaments/" + tid + "/applicants/" + a.id() + "/photo?v="
                        + a.photoImageId().toString().substring(0, 12);
    }

    // ================================================================== replacement

    @Transactional(readOnly = true)
    public List<SquadReplacementCandidate> replacementCandidates(SessionUser user, UUID tid, UUID memberId) {
        tournamentService.owned(user, tid);
        MemberRow m = squadMembers.find(tid, memberId)
                .orElseThrow(() -> ApiException.notFound("SQUAD_MEMBER_NOT_FOUND", "Squad member not found."));
        if (!"WITHDRAWN".equals(m.status())) {
            throw ApiException.unprocessable("MEMBER_NOT_WITHDRAWN", "Only a withdrawn member can be replaced.");
        }
        Rules rules = currentRules(tid);
        Limits limits = PoolFeasibilityChecker.limitsOf(rules);
        RoleCounts teamCounts = activeCountsForTeam(tid, m.teamId());
        return applicants.list(tid, List.of("PAYMENT_VERIFIED")).stream().map(a -> {
            List<Role> eligible = PoolFeasibilityChecker.eligibleRoles(a.declaredBatting(), a.declaredBowling());
            List<String> allowed = new ArrayList<>();
            List<SquadBlockedRole> blocked = new ArrayList<>();
            for (Role r : eligible) {
                RoleLimit rl = limits.of(r);
                if (teamCounts.of(r) + 1 > rl.max()) {
                    blocked.add(new SquadBlockedRole(r.name(), "Would exceed the role maximum (" + rl.max() + ")."));
                } else {
                    allowed.add(r.name());
                }
            }
            return new SquadReplacementCandidate(a.id(), a.name(), a.declaredBatting(), a.declaredBowling(), allowed, blocked);
        }).toList();
    }

    @Transactional
    public SquadReplaceResult replace(SessionUser user, UUID tid, UUID memberId, UUID applicantId, String roleRaw,
                                      UUID idempotencyKey) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        auctions.findForUpdate(tid).orElseThrow(AuctionService::notStarted); // locks the tournament's event-seq allocation
        MemberRow old = squadMembers.find(tid, memberId)
                .orElseThrow(() -> ApiException.notFound("SQUAD_MEMBER_NOT_FOUND", "Squad member not found."));
        if (idempotencyKey != null && events.existsByIdempotencyKey(tid, idempotencyKey)) {
            return new SquadReplaceResult(true, squadViewFor(tid, old.teamId())); // P-44
        }
        if (!"WITHDRAWN".equals(old.status())) {
            throw ApiException.unprocessable("MEMBER_NOT_WITHDRAWN", "Only a withdrawn member can be replaced.");
        }
        if (squadMembers.alreadyReplaced(tid, memberId)) {
            throw ApiException.unprocessable("ALREADY_REPLACED", "This member has already been replaced.");
        }
        ApplicantRow a = applicants.findForUpdate(tid, applicantId)
                .orElseThrow(() -> ApiException.notFound("APPLICANT_NOT_FOUND", "Application not found."));
        if (!"PAYMENT_VERIFIED".equals(a.status())) {
            throw ApiException.unprocessable("APPLICANT_NOT_PENDING", "This application isn't on the replacement list.");
        }
        Role role = parseRole(roleRaw);
        List<Role> eligible = PoolFeasibilityChecker.eligibleRoles(a.declaredBatting(), a.declaredBowling());
        if (!eligible.contains(role)) {
            throw ApiException.unprocessable("ROLE_NOT_ALLOWED", a.name() + " didn't declare that skill.");
        }
        Rules rules = currentRules(tid);
        Limits limits = PoolFeasibilityChecker.limitsOf(rules);
        RoleCounts poolCounts = applicants.approvedCounts(tid); // AC-WDR-08: Arjun (withdrawn, not APPROVED) no longer counts
        PoolFeasibilityChecker.Check check = PoolFeasibilityChecker.canApprove(role, poolCounts, limits);
        if (!check.allowed()) {
            Violation v = check.violation();
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, v.code(), v.message(), List.of(v), Map.of());
        }
        RoleCounts teamCounts = activeCountsForTeam(tid, old.teamId());
        if (teamCounts.of(role) >= limits.of(role).max()) {
            throw ApiException.unprocessable("ROLE_NOT_ALLOWED",
                    "Would exceed " + limits.of(role).max() + " " + role.name().toLowerCase() + "s for this team.");
        }
        applicants.approve(tid, applicantId, role.name(), null, user.id());
        UUID newMemberId = Ids.newId();
        int basePrice = rules.basePrice();
        squadMembers.insert(newMemberId, tid, old.teamId(), applicantId, role.name(), basePrice, "REPLACEMENT", null, null, memberId);
        purseEntries.insert(Ids.newId(), tid, old.teamId(), "REPLACEMENT_REFUND", old.price(), memberId, null);
        purseEntries.insert(Ids.newId(), tid, old.teamId(), "REPLACEMENT_CHARGE", -basePrice, newMemberId, null);
        long seq = events.nextSeq(tid);
        events.insert(Ids.newId(), tid, seq, "REPLACEMENT", null, null, applicantId, old.teamId(), basePrice, null,
                null, true, "ORGANIZER", user.id(), idempotencyKey);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "REPLACEMENT", "squad_member", newMemberId,
                Map.of("replaces", memberId), Map.of("applicantId", applicantId, "role", role.name()));
        streamEvents.publish(tid, "SQUADS", null, "REPLACEMENT", Map.of());
        return new SquadReplaceResult(false, squadViewFor(tid, old.teamId()));
    }

    private RoleCounts activeCountsForTeam(UUID tid, UUID teamId) {
        RoleCounts counts = RoleCounts.ZERO;
        for (MemberRow m : squadMembers.listByTeam(tid, teamId)) {
            if ("ACTIVE".equals(m.status())) {
                counts = counts.plus(Role.valueOf(m.role()));
            }
        }
        return counts;
    }

    private static Role parseRole(String raw) {
        try {
            return Role.valueOf(raw == null ? "" : raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.unprocessable("ROLE_INVALID", "Choose Batsman, Bowler or All-rounder.");
        }
    }

    private Rules currentRules(UUID tid) {
        return rulesRepo.find(tid).orElseThrow(TournamentService::notFound).rules();
    }
}
