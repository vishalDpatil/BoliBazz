package com.bolibazz.auction;

import com.bolibazz.auction.AuctionBidRepository.BidRow;
import com.bolibazz.auction.AuctionDtos.AuctionRoleLimit;
import com.bolibazz.auction.AuctionLotRepository.LotRow;
import com.bolibazz.auction.AuctionRepository.AuctionRow;
import com.bolibazz.auction.PublicAuctionDtos.*;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.registration.ApplicantService;
import com.bolibazz.tournament.ImageRepository;
import com.bolibazz.registration.rules.PoolFeasibilityChecker;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.shared.ApiException;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.viewer.ViewerService;
import com.bolibazz.tournament.rules.Rules;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The public (viewer-code) auction and squads views (LLD Â§B.5, P-46): an explicit allow-list, built the
 * same way as {@link ViewerService} - no fee_inr, no applicant IDs, no contact details, no blocked bids.
 */
@Service
public class AuctionViewService {

    private final ViewerService viewer;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final ApplicantRepository applicants;
    private final AuctionRepository auctions;
    private final AuctionLotRepository lots;
    private final AuctionBidRepository bids;
    private final AuctionEventRepository events;
    private final PurseEntryRepository purseEntries;
    private final SquadMemberRepository squadMembers;
    private final AuctionStateBuilder stateBuilder;
    private final ApplicantService applicantService;

    public AuctionViewService(ViewerService viewer, RulesRepository rulesRepo, TeamRepository teams,
                              ApplicantRepository applicants, AuctionRepository auctions, AuctionLotRepository lots,
                              AuctionBidRepository bids, AuctionEventRepository events, PurseEntryRepository purseEntries,
                              SquadMemberRepository squadMembers, AuctionStateBuilder stateBuilder,
                              ApplicantService applicantService) {
        this.viewer = viewer;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.applicants = applicants;
        this.auctions = auctions;
        this.lots = lots;
        this.bids = bids;
        this.events = events;
        this.purseEntries = purseEntries;
        this.squadMembers = squadMembers;
        this.stateBuilder = stateBuilder;
        this.applicantService = applicantService;
    }

    @Transactional(readOnly = true)
    public PublicAuctionView auction(String code, long afterSeq) {
        UUID tid = viewer.resolve(code).tournamentId();
        AuctionRow a = auctions.find(tid)
                .orElseThrow(() -> ApiException.notFound("AUCTION_NOT_FOUND", "The auction hasn't started yet."));
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        Limits limits = PoolFeasibilityChecker.limitsOf(rules);
        List<TeamRow> orderedTeams = teams.list(tid);
        Map<UUID, TeamRow> teamById = orderedTeams.stream().collect(Collectors.toMap(TeamRow::id, t -> t));
        Map<UUID, Integer> pointsLeft = purseEntries.pointsLeftByTeam(tid);
        Map<UUID, RoleCounts> countsByTeam = new LinkedHashMap<>();
        for (MemberRow member : squadMembers.listByTournament(tid)) {
            if ("ACTIVE".equals(member.status())) {
                countsByTeam.compute(member.teamId(), (id, counts) ->
                        (counts == null ? RoleCounts.ZERO : counts).plus(Role.valueOf(member.role())));
            }
        }

        List<PublicAuctionTeamView> teamViews = orderedTeams.stream().map(t -> {
            RoleCounts counts = countsByTeam.getOrDefault(t.id(), RoleCounts.ZERO);
            Map<String, Integer> roleCounts = new LinkedHashMap<>();
            Map<String, AuctionRoleLimit> roleLimits = new LinkedHashMap<>();
            for (Role r : Role.values()) {
                roleCounts.put(r.name(), counts.of(r));
                roleLimits.put(r.name(), new AuctionRoleLimit(limits.of(r).min(), limits.of(r).max()));
            }
            return new PublicAuctionTeamView(t.name(), t.logoSha() == null ? null : "/api/v1/viewer/" + code + "/teams/"
                    + t.position() + "/logo?v=" + t.logoSha().substring(0, 12),
                    pointsLeft.getOrDefault(t.id(), rules.purse()), counts.total(), limits.squadSize(), roleCounts, roleLimits);
        }).toList();

        PublicAuctionLotView lotView = null;
        List<PublicAuctionBid> lastBids = List.of();
        if (a.currentLotId() != null) {
            LotRow lot = lots.find(tid, a.currentLotId()).orElseThrow();
            ApplicantRow applicant = applicants.find(tid, lot.applicantId()).orElseThrow();
            List<BidRow> lotBids = bids.listByLot(tid, lot.id());
            BidRow highest = lotBids.stream().filter(b -> "ACTIVE".equals(b.status()))
                    .max(Comparator.comparingInt(BidRow::seq)).orElse(null);
            PublicAuctionHighestBid highestView = highest == null ? null
                    : new PublicAuctionHighestBid(teamById.get(highest.teamId()).name(), highest.amount());
            // C-47: photo only for an approved player, via a lot-relative URL so no applicant ID is exposed (P-46).
            String photoUrl = "APPROVED".equals(applicant.status()) && applicant.photoImageId() != null
                    ? "/api/v1/viewer/" + code + "/auction/lot-photo?v=" + applicant.photoImageId().toString().substring(0, 12)
                    : null;
            lotView = new PublicAuctionLotView(applicant.name(), photoUrl, lot.role(), lot.priceGroupName(), lot.openingPrice(), highestView);
            lastBids = lotBids.stream().filter(b -> "ACTIVE".equals(b.status()))
                    .sorted(Comparator.comparingInt(BidRow::seq).reversed()).limit(5)
                    .map(b -> new PublicAuctionBid(teamById.get(b.teamId()).name(), b.amount())).toList();
        }

        List<Remaining> pool = stateBuilder.poolForRound(tid, a.round(), rules);
        PublicAuctionSetProgress setProgress = null;
        if (a.currentRole() != null) {
            Role role = Role.valueOf(a.currentRole());
            int left = (int) pool.stream().filter(p -> p.role() == role).count();
            int total = left + (int) lots.listByRound(tid, a.round()).stream().filter(l -> l.role().equals(role.name())).count();
            setProgress = new PublicAuctionSetProgress(a.currentRole(), left, total);
        }

        long latestSeq = events.maxSeq(tid);
        Map<UUID, String> applicantNames = applicants.list(tid, null).stream()
                .collect(Collectors.toMap(ApplicantRow::id, ApplicantRow::name, (x, y) -> x));
        List<PublicAuctionEventView> eventViews = events.listPublicAfter(tid, afterSeq, 100).stream()
                .map(e -> new PublicAuctionEventView(e.seq(), e.type(), e.message(),
                        e.teamId() == null ? null : teamById.get(e.teamId()).name(),
                        e.applicantId() == null ? null : applicantNames.get(e.applicantId()), e.amount(), e.at()))
                .toList();

        return new PublicAuctionView(a.status(), a.round(), setProgress, lotView, lastBids, teamViews, eventViews, latestSeq);
    }

    @Transactional(readOnly = true)
    public List<PublicSquadView> squads(String code) {
        UUID tid = viewer.resolve(code).tournamentId();
        Map<UUID, ApplicantRow> applicantById = applicants.list(tid, null).stream()
                .collect(Collectors.toMap(ApplicantRow::id, a -> a, (x, y) -> x));
        List<MemberRow> allMembers = squadMembers.listByTournament(tid);
        return teams.list(tid).stream().map(t -> {
            List<PublicSquadMemberView> members = allMembers.stream().filter(m -> m.teamId().equals(t.id()))
                    .map(m -> {
                        ApplicantRow a = applicantById.get(m.applicantId());
                        String name = a == null ? "" : a.name();
                        // P-46: use member-relative URL so no applicant ID is exposed; approved players only (E-45).
                        String photoUrl = a != null && "APPROVED".equals(a.status()) && a.photoImageId() != null
                                ? "/api/v1/viewer/" + code + "/squads/members/" + m.id() + "/photo?v="
                                        + a.photoImageId().toString().substring(0, 12)
                                : null;
                        return new PublicSquadMemberView(name, m.role(), m.price(), m.acquiredVia(), m.status(),
                                "/api/v1/viewer/" + code + "/exports/cards/players/" + m.id() + ".png", photoUrl);
                    })
                    .toList();
            return new PublicSquadView(t.name(), t.logoSha() == null ? null : "/api/v1/viewer/" + code + "/teams/"
                    + t.position() + "/logo?v=" + t.logoSha().substring(0, 12),
                    "/api/v1/viewer/" + code + "/exports/cards/teams/" + t.position() + ".png", members);
        }).toList();
    }

    /** The photo of a player in a squad; 404 unless the member is in this tournament and approved (E-45, P-46). */
    @Transactional(readOnly = true)
    public ImageRepository.Image memberPhoto(String code, UUID memberId) {
        UUID tid = viewer.resolve(code).tournamentId();
        MemberRow m = squadMembers.find(tid, memberId)
                .orElseThrow(() -> ApiException.notFound("PHOTO_NOT_FOUND", "There's no photo to show."));
        return applicantService.approvedPhoto(tid, m.applicantId());
    }

    /** The photo of the player on the block; 404 unless that applicant is approved (C-47, E-45). */
    @Transactional(readOnly = true)
    public ImageRepository.Image lotPhoto(String code) {
        UUID tid = viewer.resolve(code).tournamentId();
        AuctionRow a = auctions.find(tid).orElse(null);
        if (a == null || a.currentLotId() == null) {
            throw ApiException.notFound("PHOTO_NOT_FOUND", "There's no photo to show.");
        }
        return applicantService.approvedPhoto(tid, lots.find(tid, a.currentLotId()).orElseThrow().applicantId());
    }
}
