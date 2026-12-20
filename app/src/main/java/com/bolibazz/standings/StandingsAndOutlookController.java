package com.bolibazz.standings;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.scoring.ScoringDtos.StandingsRow;
import com.bolibazz.standings.StandingsDtos.LeaderboardsView;
import com.bolibazz.standings.StandingsDtos.QualificationOutlookView;
import com.bolibazz.standings.StandingsDtos.RecordDrawRequest;
import com.bolibazz.standings.StandingsDtos.StandingsDetailView;
import com.bolibazz.tournament.TournamentService;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Organizer endpoints for detailed standings, recorded random draws, qualification outlook, and leaderboards. */
@RestController
@RequestMapping("/api/v1/tournaments/{tid}")
public class StandingsAndOutlookController {

    private final TournamentService tournaments;
    private final StandingsService standings;
    private final QualificationOutlookService outlook;
    private final LeaderboardService leaderboards;

    public StandingsAndOutlookController(TournamentService tournaments, StandingsService standings,
                                         QualificationOutlookService outlook, LeaderboardService leaderboards) {
        this.tournaments = tournaments;
        this.standings = standings;
        this.outlook = outlook;
        this.leaderboards = leaderboards;
    }

    @GetMapping("/standings")
    public List<StandingsRow> standings(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        tournaments.owned(user, tid);
        return standings.table(tid);
    }

    @GetMapping("/standings/detail")
    public StandingsDetailView detailedStandings(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        tournaments.owned(user, tid);
        return standings.detailedTable(tid, null);
    }

    @PostMapping("/standings/draw")
    public StandingsDetailView recordDraw(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                          @RequestBody RecordDrawRequest body) {
        return standings.recordDraw(user, tid, body);
    }

    @GetMapping("/outlook")
    public QualificationOutlookView outlook(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        tournaments.owned(user, tid);
        return outlook.outlook(tid);
    }

    @GetMapping("/leaderboards")
    public LeaderboardsView leaderboards(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        tournaments.owned(user, tid);
        return leaderboards.leaderboards(tid);
    }
}
