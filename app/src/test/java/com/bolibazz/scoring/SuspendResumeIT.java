package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC-INT-02/03, BR-INT-02/03: suspend/resume preserving state and free hit; abandonment -> immediate Official. */
public class SuspendResumeIT extends ScoringTestSupport {

    @Test
    public void AC_INT_02_suspendPreservesStateAndFreeHit_resumeContinuesFromSameBall() {
        ReadyMatch m = readyMatch("sus02");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        ApiClient api = m.organizer().api();
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        UUID h0 = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 0);
        UUID h1 = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 1);
        UUID a0 = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 0);

        JsonNode afterNb = ball(api, base, 1, "NO_BALL", a0, h0, h1);
        assertThat(afterNb.get("freeHitPending").asBoolean()).isTrue();

        JsonNode suspended = api.post(base + "/suspend", "{\"reason\":\"Rain\"}",
                "If-Match", String.valueOf(afterNb.get("version").asInt())).expect(200).json();
        assertThat(suspended.get("status").asString()).isEqualTo("SUSPENDED");
        assertThat(suspended.get("freeHitPending").asBoolean()).isTrue();

        String code = viewerCode(api, m.tid());
        JsonNode publicSuspended = anonymous().get("/api/v1/viewer/" + code + "/matches/" + m.matchId() + "/scoring")
                .expect(200).json();
        assertThat(publicSuspended.get("statusMessage").asString()).isEqualTo("Suspended");

        JsonNode resumed = api.post(base + "/resume", "{}",
                "If-Match", String.valueOf(suspended.get("version").asInt())).expect(200).json();
        assertThat(resumed.get("status").asString()).isEqualTo("LIVE");
        assertThat(resumed.get("freeHitPending").asBoolean()).isTrue();

        // Next ball continues from ballNumber 2 and clears the free hit on a legal ball.
        JsonNode afterFreeHit = ball(api, base, 2, "ONE", a0, h0, h1);
        assertThat(afterFreeHit.get("score").get("runs").asInt()).isEqualTo(2);
        assertThat(afterFreeHit.get("freeHitPending").asBoolean()).isFalse();
    }

    @Test
    public void AC_INT_03_abandon_isOfficialImmediatelyWithOnePointEachExcludedFromNrr() {
        ReadyMatch m = readyMatch("abd03");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        ApiClient api = m.organizer().api();
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        UUID h0 = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 0);
        UUID h1 = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 1);
        UUID a0 = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 0);
        JsonNode afterBall = ball(api, base, 1, "TWO", a0, h0, h1);

        JsonNode abandoned = api.post(base + "/abandon", "{\"reason\":\"Waterlogged\"}",
                "If-Match", String.valueOf(afterBall.get("version").asInt())).expect(200).json();
        assertThat(abandoned.get("status").asString()).isEqualTo("OFFICIAL");

        JsonNode standings = api.get("/api/v1/tournaments/" + m.tid() + "/standings").expect(200).json();
        assertThat(standings).hasSize(2);
        assertThat(standings.get(0).get("points").asInt()).isEqualTo(1);
        assertThat(standings.get(0).get("noResult").asInt()).isEqualTo(1);
        assertThat(standings.get(0).get("nrr").asDouble()).isZero();
    }

    private UUID memberOf(ApiClient api, UUID tid, UUID matchId, UUID teamId, int index) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId + "/eligible-players")
                .expect(200).json();
        return UUID.fromString(eligible.get(index).get("squadMemberId").asString());
    }
}
