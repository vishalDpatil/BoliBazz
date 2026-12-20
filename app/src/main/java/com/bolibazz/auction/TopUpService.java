package com.bolibazz.auction;

import com.bolibazz.auction.AuctionDtos.AuctionStateView;
import com.bolibazz.auction.AuctionRepository.AuctionRow;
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
import com.bolibazz.viewer.TournamentEventService;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Per-team top-up activation (LLD §B.4, BR-TOP-01 to 06, C-68). */
@Service
public class TopUpService {

    private final TournamentService tournamentService;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final AuctionRepository auctions;
    private final AuctionEventRepository events;
    private final TopupActivationRepository topupActivations;
    private final PurseEntryRepository purseEntries;
    private final AuctionService auctionService;
    private final Audit audit;
    private final TournamentEventService streamEvents;

    public TopUpService(TournamentService tournamentService, RulesRepository rulesRepo, TeamRepository teams,
                       AuctionRepository auctions, AuctionEventRepository events, TopupActivationRepository topupActivations,
                       PurseEntryRepository purseEntries, AuctionService auctionService, Audit audit,
                       TournamentEventService streamEvents) {
        this.tournamentService = tournamentService;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.auctions = auctions;
        this.events = events;
        this.topupActivations = topupActivations;
        this.purseEntries = purseEntries;
        this.auctionService = auctionService;
        this.audit = audit;
        this.streamEvents = streamEvents;
    }

    @Transactional
    public AuctionStateView activate(SessionUser user, UUID tid, UUID teamId, int ifMatchVersion, UUID idempotencyKey) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        AuctionRow a = auctions.findForUpdate(tid).orElseThrow(AuctionService::notStarted);
        if (events.existsByIdempotencyKey(tid, idempotencyKey)) {
            return auctionService.view(a); // P-44: a retry does nothing
        }
        if (ifMatchVersion != a.version()) {
            throw new ApiException(org.springframework.http.HttpStatus.CONFLICT, "STALE_AUCTION",
                    "Someone changed the auction in another session. Reload to see the latest state.",
                    java.util.List.of(), Map.of("state", auctionService.view(a)));
        }
        Rules rules = rulesRepo.find(tid).orElseThrow(TournamentService::notFound).rules();
        if (rules.topupMax() == 0) {
            throw ApiException.notFound("TOPUP_NOT_AVAILABLE", "Top-ups aren't offered for this tournament.");
        }
        if (a.currentLotId() != null) {
            throw ApiException.unprocessable("TOPUP_DURING_BIDDING", "Close or pass the current player first.");
        }
        if (a.topupsUsed() >= rules.topupMax()) {
            throw ApiException.unprocessable("TOPUP_LIMIT_REACHED", "The top-up limit has been reached.");
        }
        TeamRow team = teams.find(tid, teamId).orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
        int seq = a.topupsUsed() + 1;
        UUID topupId = Ids.newId();
        topupActivations.insert(topupId, tid, teamId, seq, a.round(), rules.topupPoints(), rules.topupFeeInr(), user.id());
        purseEntries.insert(Ids.newId(), tid, teamId, "TOPUP", rules.topupPoints(), null, topupId);
        long eventSeq = events.nextSeq(tid);
        events.insert(Ids.newId(), tid, eventSeq, "TOPUP", a.round(), null, null, teamId, rules.topupPoints(), null,
                team.name() + " topped up " + rules.topupPoints() + " points.", true, "ORGANIZER", user.id(), idempotencyKey);
        auctions.incrementTopupsUsed(tid);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "TOPUP_ACTIVATED", "team", teamId, null,
                Map.of("points", rules.topupPoints(), "feeInr", rules.topupFeeInr()));
        streamEvents.publish(tid, "AUCTION", null, "TOPUP", Map.of());
        return auctionService.view(auctions.find(tid).orElseThrow());
    }
}
