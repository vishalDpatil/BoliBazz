package com.bolibazz.auction;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.viewer.ViewerService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class CaptainDrawService {
    private final TournamentService tournaments;
    private final CaptainDrawRepository draws;
    private final TeamRepository teams;
    private final ApplicantRepository applicants;
    private final SquadMemberRepository members;
    private final SquadService squads;
    private final Audit audit;
    private final CaptainDrawInviteRepository invites;
    private final TournamentRepository tournamentRows;
    private final ViewerService viewer;
    private final TournamentOwnerRepository owners;

    CaptainDrawService(TournamentService tournaments, CaptainDrawRepository draws, TeamRepository teams,
                       ApplicantRepository applicants, SquadMemberRepository members, SquadService squads, Audit audit,
                       CaptainDrawInviteRepository invites, TournamentRepository tournamentRows, ViewerService viewer,
                       TournamentOwnerRepository owners) {
        this.tournaments = tournaments;
        this.draws = draws;
        this.teams = teams;
        this.applicants = applicants;
        this.members = members;
        this.squads = squads;
        this.audit = audit;
        this.invites = invites;
        this.tournamentRows = tournamentRows;
        this.viewer = viewer;
        this.owners = owners;
    }

    record Invitation(UUID token) {}
    record OwnerStep(int version, String owner, CaptainDraw.Stage stage) {}
    record ManualEntry(String owner, UUID teamId, UUID captainId) {}
    record ManualRegistryRequest(List<ManualEntry> entries) {}
    record PublicPick(String owner, String ownerPhotoUrl, String teamName, String shortCode, String logoUrl,
                      String captainName, String captainPhotoUrl) {}
    record PublicCaptainDraw(int version, String stage, boolean manual, int remainingOwners, int remainingTeams,
                             int remainingCaptains, PublicPick current, List<PublicPick> saved) {}

    /** Allow-listed public view of the staged draw reveal. Unrevealed slip lists never leave the server. */
    @Transactional(readOnly = true)
    public PublicCaptainDraw publicView(String code) {
        UUID tid = viewer.resolve(code).tournamentId();
        var draw = draws.latest(tid);
        Map<UUID, TeamRepository.TeamRow> teamById = teams.list(tid).stream()
                .collect(Collectors.toMap(TeamRepository.TeamRow::id, t -> t));
        Map<UUID, ApplicantRepository.ApplicantRow> applicantById = applicants.list(tid, null).stream()
                .collect(Collectors.toMap(ApplicantRepository.ApplicantRow::id, a -> a, (a, b) -> a));
        Map<String, TournamentOwnerRepository.OwnerRow> ownerByName = owners.list(tid).stream()
                .collect(Collectors.toMap(o -> o.name().strip().toLowerCase(java.util.Locale.ROOT), o -> o, (a, b) -> a));
        var current = draw.current() == null ? null : toPublicPick(code, draw.current(), teamById, applicantById, ownerByName);
        var saved = draw.saved().stream().map(p -> toPublicPick(code, p, teamById, applicantById, ownerByName)).toList();
        return new PublicCaptainDraw(draw.version(), draw.stage().name(), draw.manual(),
                draw.owners().size(), draw.teams().size(), draw.captains().size(), current, saved);
    }

    private static PublicPick toPublicPick(String code, CaptainDraw.Pick pick,
                                           Map<UUID, TeamRepository.TeamRow> teamById,
                                           Map<UUID, ApplicantRepository.ApplicantRow> applicantById,
                                           Map<String, TournamentOwnerRepository.OwnerRow> ownerByName) {
        var team = pick.team() == null ? null : teamById.get(pick.team());
        var captain = pick.captain() == null ? null : applicantById.get(pick.captain());
        var ownerRow = pick.owner() == null ? null : ownerByName.get(pick.owner().strip().toLowerCase(java.util.Locale.ROOT));
        String ownerPhotoUrl = ownerRow == null || ownerRow.photoSha() == null ? null
                : "/api/v1/viewer/" + code + "/owners/" + ownerRow.id() + "/photo?v=" + ownerRow.photoSha().substring(0, 12);
        String logoUrl = team == null || team.logoSha() == null ? null
                : "/api/v1/viewer/" + code + "/teams/" + team.position() + "/logo?v=" + team.logoSha().substring(0, 12);
        String captainPhotoUrl = captain == null || !"APPROVED".equals(captain.status()) || captain.photoImageId() == null
                ? null : "/api/v1/viewer/" + code + "/applicants/" + captain.id() + "/photo";
        return new PublicPick(pick.owner(), ownerPhotoUrl, team == null ? null : team.name(),
                team == null ? null : team.shortCode(), logoUrl,
                captain == null ? null : captain.name(), captainPhotoUrl);
    }

    @Transactional
    public Invitation invite(SessionUser user, UUID tid, int version, UUID key) {
        var tournament = tournaments.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(tournament);
        var draw = draws.latest(tid);
        if (tournament.auctionStartedAt() != null || draw.version() != version || !delegatable(draw)) {
            throw inviteUnavailable();
        }
        return new Invitation(invites.issue(tid, version, key));
    }

    @Transactional(readOnly = true)
    public OwnerStep ownerStep(UUID tid, UUID token) {
        var draw = draws.latest(tid);
        if (!delegatable(draw) || invites.activeVersion(tid, token).orElse(-1) != draw.version()) {
            throw inviteUnavailable();
        }
        return new OwnerStep(draw.version(), draw.current().owner(), draw.stage());
    }

    @Transactional
    public void pick(UUID tid, UUID token, int version, UUID key) {
        var tournament = tournamentRows.findAnyForUpdate(tid).orElseThrow(CaptainDrawService::inviteUnavailable);
        TournamentService.requireNotArchived(tournament);
        var draw = draws.latest(tid);
        if (tournament.auctionStartedAt() != null || draw.version() != version || !delegatable(draw)
                || !invites.consume(tid, token, version)) {
            throw inviteUnavailable();
        }
        var next = draw.advance(new CaptainDraw.Command(draw.stage().name(), false, null, null, null));
        draws.append(tid, key, next);
        audit.record(tid, Audit.Actor.SYSTEM, null, "OWNER_DRAW_" + draw.stage(), "captain_draw", tid,
                draw.current(), Map.of("version", next.version(), "stage", next.stage()));
    }

    private static boolean delegatable(CaptainDraw draw) {
        return !draw.manual() && (draw.stage() == CaptainDraw.Stage.TEAM || draw.stage() == CaptainDraw.Stage.CAPTAIN);
    }

    static ApiException inviteUnavailable() {
        return ApiException.notFound("DRAW_INVITE_UNAVAILABLE", "This invitation has expired or the draw has moved on.");
    }

    @Transactional(readOnly = true)
    public CaptainDraw read(SessionUser user, UUID tid) {
        tournaments.owned(user, tid);
        return draws.latest(tid);
    }

    @Transactional
    public CaptainDraw change(SessionUser user, UUID tid, UUID key, int version, CaptainDraw.Command command) {
        var tournament = tournaments.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(tournament);
        var current = draws.latest(tid);
        if (draws.recorded(tid, key)) return current;
        if (tournament.auctionStartedAt() != null) {
            throw ApiException.unprocessable("AUCTION_ALREADY_STARTED", "The auction has already started.");
        }
        if (current.version() != version) {
            throw new ApiException(HttpStatus.PRECONDITION_FAILED, "DRAW_CHANGED", "The draw changed. Review the latest step.");
        }
        CaptainDraw next;
        if ("START".equals(command.action())) {
            var active = members.listByTournament(tid).stream().filter(m -> "ACTIVE".equals(m.status())).toList();
            var available = teams.list(tid).stream().map(TeamRepository.TeamRow::id)
                    .filter(id -> active.stream().noneMatch(m -> id.equals(m.teamId()))).toList();
            next = current.start(command, available);
            for (UUID id : command.captains()) {
                var player = applicants.find(tid, id)
                        .orElseThrow(() -> ApiException.notFound("APPLICANT_NOT_FOUND", "Player not found."));
                if (!"APPROVED".equals(player.status()) || player.approvedRole() == null
                        || active.stream().anyMatch(m -> id.equals(m.applicantId()))) {
                    throw ApiException.unprocessable("DRAW_INELIGIBLE", "Choose approved players without a team.");
                }
            }
        } else {
            next = current.advance(command);
            if ("REVEAL".equals(command.action())) {
                squads.commitCaptain(user, tid, current.current().team(), current.current().captain());
            }
        }
        draws.append(tid, key, next);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "DRAW_" + command.action(), "captain_draw", tid,
                current.current(), Map.of("version", next.version(), "stage", next.stage()));
        return next;
    }

    /** Atomically records all physical-slip Team → Owner → Captain mappings at once and commits captains. */
    @Transactional
    public CaptainDraw registerAll(SessionUser user, UUID tid, UUID key, int version, List<ManualEntry> entries) {
        var tournament = tournaments.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(tournament);
        var current = draws.latest(tid);
        if (draws.recorded(tid, key)) return current;
        if (tournament.auctionStartedAt() != null) {
            throw ApiException.unprocessable("AUCTION_ALREADY_STARTED", "The auction has already started.");
        }
        if (current.version() != version) {
            throw new ApiException(HttpStatus.PRECONDITION_FAILED, "DRAW_CHANGED", "The draw changed. Review the latest step.");
        }
        if (current.active()) {
            throw ApiException.unprocessable("DRAW_ACTIVE", "Close or finish the current draw first.");
        }
        var active = members.listByTournament(tid).stream().filter(m -> "ACTIVE".equals(m.status())).toList();
        var availableTeams = teams.list(tid).stream().map(TeamRepository.TeamRow::id)
                .filter(id -> active.stream().noneMatch(m -> id.equals(m.teamId()))).toList();
        int n = availableTeams.size();
        if (n == 0 || entries == null || entries.size() != n) {
            throw ApiException.unprocessable("DRAW_INVALID",
                    "Select one team, one unique owner, and one approved captain for all " + n + " available teams.");
        }
        var seenOwners = new java.util.HashSet<String>();
        var seenTeams = new java.util.HashSet<UUID>();
        var seenCaptains = new java.util.HashSet<UUID>();
        var allPicks = new java.util.ArrayList<>(current.saved());
        for (ManualEntry e : entries) {
            String owner = e == null || e.owner() == null ? "" : e.owner().strip();
            if (owner.isEmpty() || owner.length() > 80 || e.teamId() == null || e.captainId() == null) {
                throw ApiException.unprocessable("DRAW_INVALID",
                        "Each row needs a team, an owner name, and an approved captain.");
            }
            String lower = owner.toLowerCase(java.util.Locale.ROOT);
            if (!seenOwners.add(lower) || current.saved().stream().anyMatch(p -> p.owner().equalsIgnoreCase(owner))) {
                throw ApiException.unprocessable("DRAW_INVALID", "Owner names must be unique: " + owner);
            }
            if (!availableTeams.contains(e.teamId()) || !seenTeams.add(e.teamId())) {
                throw ApiException.unprocessable("DRAW_INVALID", "Choose each available team exactly once.");
            }
            if (!seenCaptains.add(e.captainId())) {
                throw ApiException.unprocessable("DRAW_INVALID", "Choose each captain only once.");
            }
            var player = applicants.find(tid, e.captainId())
                    .orElseThrow(() -> ApiException.notFound("APPLICANT_NOT_FOUND", "Player not found."));
            if (!"APPROVED".equals(player.status()) || player.approvedRole() == null
                    || active.stream().anyMatch(m -> e.captainId().equals(m.applicantId()))) {
                throw ApiException.unprocessable("DRAW_INELIGIBLE", "Choose approved players without a team.");
            }
            squads.commitCaptain(user, tid, e.teamId(), e.captainId());
            allPicks.add(new CaptainDraw.Pick(owner, e.teamId(), e.captainId()));
        }
        var next = new CaptainDraw(current.version() + 1, CaptainDraw.Stage.COMPLETE, true,
                List.of(), List.of(), List.of(), null, allPicks);
        draws.append(tid, key, next);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "DRAW_MANUAL_REGISTRY", "captain_draw", tid,
                null, Map.of("version", next.version(), "count", entries.size()));
        return next;
    }
}
