package com.bolibazz.viewer;

import com.bolibazz.shared.ApiException;
import com.bolibazz.tournament.Codes;
import com.bolibazz.tournament.ImageRepository;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.SetupExtrasService;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.rules.Impact;
import com.bolibazz.tournament.rules.ImpactCalculator;
import com.bolibazz.tournament.rules.Rules;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only public access by viewer code (BR-ACC-04/05/07). Responses are built from an explicit allow-list
 * of public fields: no owner, contact details, fees, refunds, registration token or top-up cash amounts.
 */
@Service
public class ViewerService {

    public record Resolved(UUID tournamentId, String tournamentName) {
    }

    public record PublicTeam(int position, String name, String shortCode, String logoUrl) {
    }

    /** Everything a viewer may see in module 1. Virtual points are public; rupee amounts are not. */
    public record PublicSummary(String tournamentName, String status, String stage, String format, String roundRobin,
                                String playoffFormat, int teamCount, int squadSize, int playingSide, int oversPerSide,
                                int purse, int basePrice, int minIncrement, Impact impact, List<PublicTeam> teams,
                                Instant asOf) {
    }

    private final TournamentRepository tournaments;
    private final RulesRepository rules;
    private final TeamRepository teams;
    private final SetupExtrasService extras;

    public ViewerService(TournamentRepository tournaments, RulesRepository rules, TeamRepository teams,
                         SetupExtrasService extras) {
        this.tournaments = tournaments;
        this.rules = rules;
        this.teams = teams;
        this.extras = extras;
    }

    @Transactional(readOnly = true)
    public Resolved resolve(String rawCode) {
        TournamentRow t = byCode(rawCode);
        return new Resolved(t.id(), t.name());
    }

    @Transactional(readOnly = true)
    public PublicSummary summary(String rawCode) {
        TournamentRow t = byCode(rawCode);
        Rules r = rules.find(t.id()).orElseThrow(ViewerService::invalidCode).rules();
        List<PublicTeam> publicTeams = teams.list(t.id()).stream()
                .map(x -> new PublicTeam(x.position(), x.name(), x.shortCode(), x.logoSha() == null ? null
                        : "/api/v1/viewer/" + t.viewerCode() + "/teams/" + x.position() + "/logo?v=" + x.logoSha().substring(0, 12)))
                .toList();
        Impact impact = ImpactCalculator.calculate(r);
        // Top-up limits are organizer-side money terms; hide them from the public impact numbers.
        Impact publicImpact = new Impact(impact.requiredPool(), impact.rolePool(), impact.leagueMatches(),
                impact.leagueRounds(), impact.playoffMatches(), impact.knockoutMatches(), impact.knockoutRounds(),
                impact.totalMatches(), impact.auctionPoints(), impact.minimumSpend(), null, impact.bowlersNeeded());
        return new PublicSummary(t.name(), t.status(), t.stage(), r.format().name(), r.roundRobin().name(),
                r.playoffFormat().name(), r.teamCount(), r.squadSize(), r.playingSide(), r.oversPerSide(), r.purse(),
                r.basePrice(), r.minIncrement(), publicImpact, publicTeams, Instant.now());
    }

    @Transactional(readOnly = true)
    public ImageRepository.Image logo(String rawCode, int position) {
        TournamentRow t = byCode(rawCode);
        TeamRepository.TeamRow team = teams.list(t.id()).stream().filter(x -> x.position() == position).findFirst()
                .orElseThrow(() -> ApiException.notFound("LOGO_NOT_FOUND", "This team has no logo."));
        return extras.logoOf(t.id(), team);
    }

    private TournamentRow byCode(String rawCode) {
        String code = Codes.normalizeViewerCode(rawCode).orElseThrow(ViewerService::invalidCode);
        return tournaments.findByViewerCode(code).orElseThrow(ViewerService::invalidCode);
    }

    /** Same answer for a malformed, unknown or replaced code, so nothing can be learned by guessing. */
    static ApiException invalidCode() {
        return ApiException.notFound("VIEWER_CODE_INVALID",
                "That viewer code doesn't work. Check it with the organizer; it may have been changed.");
    }
}
