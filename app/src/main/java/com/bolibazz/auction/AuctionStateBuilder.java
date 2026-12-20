package com.bolibazz.auction;

import com.bolibazz.auction.AuctionLotRepository.LotRow;
import com.bolibazz.auction.AuctionRepository.AuctionRow;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.auction.rules.AuctionState;
import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.auction.rules.AuctionState.TeamState;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.registration.rules.PoolFeasibilityChecker;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.tournament.PriceGroupRepository;
import com.bolibazz.tournament.PriceGroupRepository.PriceGroup;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.rules.Rules;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Builds the {@link AuctionState} snapshot (LLD Â§B.3) from the database. Shared by {@link AuctionService}
 * (every write re-checks feasibility against the live state) and {@link AuctionViewService} (read model),
 * so both always agree (AGENTS rule 4).
 */
@Component
class AuctionStateBuilder {

    private final TeamRepository teams;
    private final ApplicantRepository applicants;
    private final PriceGroupRepository priceGroups;
    private final PurseEntryRepository purseEntries;
    private final SquadMemberRepository squadMembers;
    private final AuctionLotRepository lots;

    AuctionStateBuilder(TeamRepository teams, ApplicantRepository applicants, PriceGroupRepository priceGroups,
                        PurseEntryRepository purseEntries, SquadMemberRepository squadMembers, AuctionLotRepository lots) {
        this.teams = teams;
        this.applicants = applicants;
        this.priceGroups = priceGroups;
        this.purseEntries = purseEntries;
        this.squadMembers = squadMembers;
        this.lots = lots;
    }

    /** Every approved player not yet in squad_member, every team's live purse and role counts. */
    AuctionState build(UUID tid, Rules rules) {
        PoolFeasibilityChecker.Limits limits = PoolFeasibilityChecker.limitsOf(rules);
        Map<UUID, PriceGroup> groupsById = priceGroups.list(tid).stream()
                .collect(Collectors.toMap(PriceGroup::id, g -> g));
        List<TeamRow> teamRows = teams.list(tid);
        Map<UUID, Integer> pointsLeft = purseEntries.pointsLeftByTeam(tid);
        List<MemberRow> active = squadMembers.listByTournament(tid).stream()
                .filter(m -> "ACTIVE".equals(m.status())).toList();
        Map<UUID, RoleCounts> countsByTeam = new LinkedHashMap<>();
        for (TeamRow t : teamRows) {
            countsByTeam.put(t.id(), RoleCounts.ZERO);
        }
        for (MemberRow m : active) {
            Role role = Role.valueOf(m.role());
            countsByTeam.computeIfPresent(m.teamId(), (k, rc) -> rc.plus(role));
        }
        List<TeamState> teamStates = teamRows.stream()
                .map(t -> new TeamState(t.id(), t.name(), pointsLeft.getOrDefault(t.id(), rules.purse()), countsByTeam.get(t.id())))
                .toList();

        Set<UUID> assigned = active.stream().map(MemberRow::applicantId).collect(Collectors.toSet());
        List<Remaining> remaining = applicants.list(tid, List.of("APPROVED")).stream()
                .filter(a -> !assigned.contains(a.id()))
                .map(a -> toRemaining(a, groupsById, rules)).toList();
        return new AuctionState(limits, teamStates, remaining);
    }

    private static Remaining toRemaining(ApplicantRow a, Map<UUID, PriceGroup> groupsById, Rules rules) {
        Role role = Role.valueOf(a.approvedRole());
        PriceGroup g = a.priceGroupId() == null ? null : groupsById.get(a.priceGroupId());
        int price = g != null ? g.price() : rules.basePrice();
        String groupName = g != null ? g.name() : null;
        return new Remaining(a.id(), a.name(), role, price, groupName);
    }

    /**
     * Candidates still eligible to be drawn this round (LLD Â§B.4). Round 1: approved players with no
     * round-1 lot yet. Round 2: round-1 UNSOLD lots with no round-2 lot yet (BR-RND-03: one opportunity
     * per round).
     */
    List<Remaining> poolForRound(UUID tid, int round, Rules rules) {
        Map<UUID, PriceGroup> groupsById = priceGroups.list(tid).stream()
                .collect(Collectors.toMap(PriceGroup::id, g -> g));
        if (round == 1) {
            Set<UUID> drawn = lots.applicantIdsDrawnInRound(tid, 1);
            return applicants.list(tid, List.of("APPROVED")).stream().filter(a -> !drawn.contains(a.id()))
                    .map(a -> toRemaining(a, groupsById, rules)).toList();
        }
        Set<UUID> drawnRound2 = lots.applicantIdsDrawnInRound(tid, 2);
        List<Remaining> out = new ArrayList<>();
        for (LotRow lot : lots.listByStatus(tid, "UNSOLD")) {
            if (drawnRound2.contains(lot.applicantId())) {
                continue;
            }
            ApplicantRow a = applicants.find(tid, lot.applicantId()).orElseThrow();
            out.add(new Remaining(a.id(), a.name(), Role.valueOf(lot.role()), lot.openingPrice(), lot.priceGroupName()));
        }
        return out;
    }
}
