package com.bolibazz.standings;

import com.bolibazz.scoring.ScoringDtos.StandingsRow;
import com.bolibazz.standings.StandingsDtos.LeaderboardsView;
import com.bolibazz.standings.StandingsDtos.QualificationOutlookView;
import com.bolibazz.standings.StandingsDtos.StandingsDetailView;
import com.bolibazz.viewer.ViewerCodeGuard;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public viewer endpoints for detailed standings, qualification outlook, and leaderboards (Module 6 LLD Â§B.5). */
@RestController
@RequestMapping("/api/v1/viewer/{code}")
public class PublicStandingsController {

    private final ViewerCodeGuard guard;
    private final StandingsService standings;
    private final QualificationOutlookService outlook;
    private final LeaderboardService leaderboards;

    public PublicStandingsController(ViewerCodeGuard guard, StandingsService standings,
                                     QualificationOutlookService outlook, LeaderboardService leaderboards) {
        this.guard = guard;
        this.standings = standings;
        this.outlook = outlook;
        this.leaderboards = leaderboards;
    }

    @GetMapping("/standings")
    public ResponseEntity<List<StandingsRow>> standings(@PathVariable String code, HttpServletRequest request) {
        UUID tid = guard.resolve(code, request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(standings.table(tid));
    }

    @GetMapping("/standings/detail")
    public ResponseEntity<StandingsDetailView> standingsDetail(@PathVariable String code, HttpServletRequest request) {
        UUID tid = guard.resolve(code, request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(standings.detailedTable(tid, code));
    }

    @GetMapping("/outlook")
    public ResponseEntity<QualificationOutlookView> outlook(@PathVariable String code, HttpServletRequest request) {
        UUID tid = guard.resolve(code, request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(outlook.outlook(tid));
    }

    @GetMapping("/leaderboards")
    public ResponseEntity<LeaderboardsView> leaderboards(@PathVariable String code, HttpServletRequest request) {
        UUID tid = guard.resolve(code, request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(leaderboards.leaderboards(tid));
    }
}
