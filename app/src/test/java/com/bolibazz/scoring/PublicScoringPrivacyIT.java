package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.UUID;
import org.testng.annotations.Test;

/** AGENTS rule 3: viewer scoring is an explicit allow-list - version and pendingCorrection detail never leak. */
public class PublicScoringPrivacyIT extends ScoringTestSupport {

    @Test
    public void AC_SCO_17_publicScoringView_omitsVersionAndPendingCorrectionDetail() {
        ReadyMatch m = readyMatch("pub10");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        ApiClient api = m.organizer().api();
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        String code = viewerCode(api, m.tid());

        ApiClient.Response r = anonymous().get("/api/v1/viewer/" + code + "/matches/" + m.matchId() + "/scoring");
        r.expect(200);
        assertThat(r.body()).contains("\"status\":\"LIVE\"");
        assertThat(r.body()).doesNotContain("\"version\"");
        assertThat(r.body()).doesNotContain("pendingCorrection");
    }

    @Test
    public void AC_SCO_17b_anotherTournamentsViewerCode_cannotReachThisMatch() {
        ReadyMatch mine = readyMatch("pub11a");
        ReadyMatch other = readyMatch("pub11b");
        String otherCode = viewerCode(other.organizer().api(), other.tid());

        ApiClient.Response r = anonymous().get("/api/v1/viewer/" + otherCode + "/matches/" + mine.matchId() + "/scoring");
        assertThat(r.status()).isEqualTo(404);
    }
}
