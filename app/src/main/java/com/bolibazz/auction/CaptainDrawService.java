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

    CaptainDrawService(TournamentService tournaments, CaptainDrawRepository draws, TeamRepository teams,
                       ApplicantRepository applicants, SquadMemberRepository members, SquadService squads, Audit audit,
                       CaptainDrawInviteRepository invites, TournamentRepository tournamentRows, ViewerService viewer) {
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
    }

    record Invitation(UUID token) {}
    record OwnerStep(int version, String owner, CaptainDraw.Stage stage) {}
    record PublicPick(String owner, String teamName, String shortCode, String logoUrl,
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
        var current = draw.current() == null ? null : toPublicPick(code, draw.current(), teamById, applicantById);
        var saved = draw.saved().stream().map(p -> toPublicPick(code, p, teamById, applicantById)).toList();
        return new PublicCaptainDraw(draw.version(), draw.stage().name(), draw.manual(),
                draw.owners().size(), draw.teams().size(), draw.captains().size(), current, saved);
    }

    private static PublicPick toPublicPick(String code, CaptainDraw.Pick pick,
                                           Map<UUID, TeamRepository.TeamRow> teamById,
                                           Map<UUID, ApplicantRepository.ApplicantRow> applicantById) {
        var team = pick.team() == null ? null : teamById.get(pick.team());
        var captain = pick.captain() == null ? null : applicantById.get(pick.captain());
        String logoUrl = team == null || team.logoSha() == null ? null
                : "/api/v1/viewer/" + code + "/teams/" + team.position() + "/logo?v=" + team.logoSha().substring(0, 12);
        String captainPhotoUrl = captain == null || !"APPROVED".equals(captain.status()) || captain.photoImageId() == null
                ? null : "/api/v1/viewer/" + code + "/applicants/" + captain.id() + "/photo";
        return new PublicPick(pick.owner(), team == null ? null : team.name(), team == null ? null : team.shortCode(),
                logoUrl, captain == null ? null : captain.name(), captainPhotoUrl);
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
}
