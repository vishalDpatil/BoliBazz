package com.bolibazz.export;

import com.bolibazz.auction.AuctionLotRepository;
import com.bolibazz.auction.AuctionRepository;
import com.bolibazz.auction.AuctionRepository.AuctionRow;
import com.bolibazz.auction.PurseEntryRepository;
import com.bolibazz.auction.SquadMemberRepository;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.rules.Rules;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Team-wise squads PDF, organizer-only Excel workbook, sold-player share cards, and team squad cards
 * (BR-EXP-01 to 06, C-46, P-16, E-47, E-48). Never includes contact details, fees, refunds, pending applicants,
 * or top-up INR cash amounts (BR-EXP-04, AC-EXP-04).
 */
@Service
public class ExportService {

    private final TournamentRepository tournaments;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final ApplicantRepository applicants;
    private final AuctionRepository auctions;
    private final AuctionLotRepository lots;
    private final SquadMemberRepository squadMembers;
    private final PurseEntryRepository purseEntries;
    private final SquadPdfExporter pdfExporter;
    private final AuctionWorkbookExporter workbookExporter;
    private final ShareCardRenderer cardRenderer;

    public ExportService(TournamentRepository tournaments, RulesRepository rulesRepo, TeamRepository teams,
                         ApplicantRepository applicants, AuctionRepository auctions, AuctionLotRepository lots,
                         SquadMemberRepository squadMembers, PurseEntryRepository purseEntries,
                         SquadPdfExporter pdfExporter, AuctionWorkbookExporter workbookExporter,
                         ShareCardRenderer cardRenderer) {
        this.tournaments = tournaments;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.applicants = applicants;
        this.auctions = auctions;
        this.lots = lots;
        this.squadMembers = squadMembers;
        this.purseEntries = purseEntries;
        this.pdfExporter = pdfExporter;
        this.workbookExporter = workbookExporter;
        this.cardRenderer = cardRenderer;
    }

    /** BR-EXP-01 / 05 / 06, E-48: team-wise squads PDF (accessible to organizer and viewers). */
    @Transactional(readOnly = true)
    public byte[] squadsPdf(UUID tid) {
        String tournamentName = tournaments.findName(tid).orElse("Tournament");
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        List<MemberRow> activeMembers = squadMembers.listByTournament(tid).stream()
                .filter(m -> "ACTIVE".equals(m.status()))
                .toList();
        return pdfExporter.render(tid, tournamentName, rules.purse(), asOfStamp(tid),
                teams.list(tid), activeMembers, approvedApplicantMap(tid), purseEntries.listByTournament(tid));
    }

    /**
     * BR-EXP-02 / 04 / 05, AC-EXP-02: organizer-only Excel workbook (Squads, Sale Log, Round 1 Unsold, Purse History).
     * Never writes phone numbers, INR fees, refunds, pending applicants, or top-up INR fees.
     */
    @Transactional(readOnly = true)
    public byte[] auctionWorkbook(UUID tid) {
        String tournamentName = tournaments.findName(tid).orElse("Tournament");
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        return workbookExporter.render(tournamentName, rules.purse(), asOfStamp(tid), teams.list(tid),
                approvedApplicantMap(tid), squadMembers.listByTournament(tid), lots.listByTournament(tid),
                purseEntries.listByTournament(tid));
    }

    /**
     * Organizer-only Jersey Orders Excel workbook: approved players with Team (or Unassigned),
     * Role, Jersey Size, and a Size Summary table. Never exposed on PublicExportController.
     */
    @Transactional(readOnly = true)
    public byte[] jerseyOrdersWorkbook(UUID tid) {
        String tournamentName = tournaments.findName(tid).orElse("Tournament");
        List<ApplicantRow> approved = applicants.list(tid, List.of("APPROVED"));
        return workbookExporter.renderJerseyOrders(tournamentName, asOfStamp(tid),
                teams.list(tid), approved, squadMembers.listByTournament(tid));
    }

    /**
     * BR-EXP-03 / 06, E-47: sold-player share card PNG. Only exists for {@code squad_member} rows (undone/open
     * bids never exist in {@code squad_member} and return 404).
     */
    @Transactional(readOnly = true)
    public byte[] playerShareCard(UUID tid, UUID squadMemberId) {
        MemberRow member = squadMembers.find(tid, squadMemberId)
                .orElseThrow(() -> ApiException.notFound("SQUAD_MEMBER_NOT_FOUND", "Sold player not found."));
        String tournamentName = tournaments.findName(tid).orElse("Tournament");
        TeamRow team = teams.find(tid, member.teamId()).orElseThrow();
        ApplicantRow app = applicants.find(tid, member.applicantId()).orElseThrow();
        return cardRenderer.playerCard(tid, tournamentName, member, team, app);
    }

    /** BR-EXP-03 / 05 / 06: team squad share card PNG. */
    @Transactional(readOnly = true)
    public byte[] teamCard(UUID tid, UUID teamId) {
        TeamRow team = teams.find(tid, teamId)
                .orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
        return renderTeamCard(tid, team);
    }

    @Transactional(readOnly = true)
    public byte[] teamCardByPosition(UUID tid, int position) {
        TeamRow team = teams.list(tid).stream()
                .filter(t -> t.position() == position)
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
        return renderTeamCard(tid, team);
    }

    private byte[] renderTeamCard(UUID tid, TeamRow team) {
        String tournamentName = tournaments.findName(tid).orElse("Tournament");
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        List<MemberRow> active = squadMembers.listByTeam(tid, team.id()).stream()
                .filter(m -> "ACTIVE".equals(m.status()))
                .toList();
        return cardRenderer.teamCard(tid, tournamentName, rules.purse(), team, active,
                approvedApplicantMap(tid), purseEntries.listByTeam(tid, team.id()));
    }

    private String asOfStamp(UUID tid) {
        AuctionRow auction = auctions.find(tid).orElse(null);
        String timestamp = ExportLabels.IST_FMT.format(Instant.now());
        return auction != null && "RUNNING".equals(auction.status())
                ? "Auction in progress – as of " + timestamp
                : "As of " + timestamp;
    }

    private Map<UUID, ApplicantRow> approvedApplicantMap(UUID tid) {
        // Privacy (BR-EXP-04): only applicants referenced by squad_member or auction_lot are ever rendered.
        Map<UUID, ApplicantRow> out = new HashMap<>();
        for (ApplicantRow a : applicants.list(tid, List.of("APPROVED", "WITHDRAWN"))) {
            out.put(a.id(), a);
        }
        return out;
    }
}
