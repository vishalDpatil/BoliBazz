package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import org.testng.annotations.Test;

/** BR-ACC-02: another organizer's or another tournament's scorer can never reach this match - 404, never 403. */
public class ScoringIsolationIT extends ScoringTestSupport {

    @Test
    public void AC_SCO_02_anotherOrganizersMatch_returns404NotForbidden() {
        ReadyMatch mine = readyMatch("iso01a");
        ReadyMatch other = readyMatch("iso01b");
        String otherBase = "/api/v1/tournaments/" + other.tid() + "/matches/" + other.matchId() + "/scoring";

        ApiClient.Response r = mine.organizer().api().get(otherBase);
        assertThat(r.status()).isEqualTo(404);
    }

    @Test
    public void AC_SCO_03_scorerScopedToOwnTournament_getsNotFoundForAnotherMatch() {
        ReadyMatch mine = readyMatch("iso02a");
        ReadyMatch other = readyMatch("iso02b");
        String otherBase = "/api/v1/scorer/matches/" + other.matchId() + "/scoring";

        ApiClient.Response r = mine.scorerApi().get(otherBase);
        assertThat(r.status()).isEqualTo(404);
    }
}
