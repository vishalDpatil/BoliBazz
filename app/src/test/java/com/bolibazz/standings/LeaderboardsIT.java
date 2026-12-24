package com.bolibazz.standings;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.ScoringTestSupport;
import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC-LDR-01 to 06, E-49: Official-only leaderboard updates, Top Performer, and snapshot preservation on reopen. */
public class LeaderboardsIT extends ScoringTestSupport {

    @Test
    public void AC_LDR_01_04_06_officialUpdatesOnly_preservedUnderCorrection_showsTopPerformer() {
        ReadyMatch m = readyMatch("ldr");
        ApiClient api = m.organizer().api();
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        String code = viewerCode(api, m.tid());

        toss(api, base, m.homeTeamId(), "BAT", m.version());
        List<UUID> homePlayers = rosterIds(api, base, m.homeTeamId());
        List<UUID> awayPlayers = rosterIds(api, base, m.awayTeamId());

        // Home batter 0 scores 2 (stays on strike); away bowler 0 takes a wicket (BOX_OUT) on ball 2 (12 MVP pts).
        ball(api, base, 1, "TWO", awayPlayers.get(0), homePlayers.get(0), homePlayers.get(1));
        api.post(base + "/balls",
                "{\"ballNumber\":2,\"control\":\"BOX_OUT\",\"dismissal\":\"BOX_OUT\","
                        + "\"dismissedSquadMemberId\":\"" + homePlayers.get(0) + "\","
                        + "\"bowlerSquadMemberId\":\"" + awayPlayers.get(0) + "\","
                        + "\"strikerSquadMemberId\":\"" + homePlayers.get(0) + "\","
                        + "\"nonStrikerSquadMemberId\":\"" + homePlayers.get(1) + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200);
        // End innings 1 -> innings 2: away batter scores 1, submits.
        api.post(base + "/end-innings", "{}", "If-Match",
                String.valueOf(api.get(base).expect(200).json().get("version").asInt())).expect(200);
        ball(api, base, 1, "ONE", homePlayers.get(0), awayPlayers.get(0), awayPlayers.get(1));
        JsonNode submitted = api.post(base + "/submit", "{}", "If-Match",
                String.valueOf(api.get(base).expect(200).json().get("version").asInt())).expect(200).json();

        // While AWAITING_CONFIRMATION: leaderboards must still be empty (AC-LDR-01).
        JsonNode beforeConfirm = anonymous().get("/api/v1/viewer/" + code + "/leaderboards").expect(200).json();
        assertThat(beforeConfirm.get("mostRuns")).isEmpty();

        // Confirm Official -> leaderboards update and public scorecard shows Top performer (AC-LDR-06).
        JsonNode official = api.post(base + "/confirm", "{}", "If-Match",
                String.valueOf(submitted.get("version").asInt())).expect(200).json();
        JsonNode afterConfirm = anonymous().get("/api/v1/viewer/" + code + "/leaderboards").expect(200).json();
        assertThat(afterConfirm.get("mostRuns")).isNotEmpty();
        assertThat(afterConfirm.get("mostRuns").get(0).get("runs").asInt()).isEqualTo(2);
        assertThat(afterConfirm.get("mostWickets").get(0).get("wickets").asInt()).isEqualTo(1);
        assertThat(afterConfirm.get("mvp").get(0).get("mvpPoints").asInt()).isEqualTo(13); // 12 wicket + 1 run

        JsonNode pubCard = anonymous().get("/api/v1/viewer/" + code + "/matches/" + m.matchId() + "/scoring")
                .expect(200).json();
        assertThat(pubCard.get("topPerformer").get("mvpPoints").asInt()).isEqualTo(13);

        // Reopen Official result -> UNDER_CORRECTION MUST keep previous Official leaderboard values (AC-LDR-04, E-49).
        api.post(base + "/reopen", "{\"reason\":\"Check runs\"}", "If-Match",
                String.valueOf(official.get("version").asInt())).expect(200);
        JsonNode whileReopened = anonymous().get("/api/v1/viewer/" + code + "/leaderboards").expect(200).json();
        assertThat(whileReopened.get("mostRuns")).isNotEmpty();
        assertThat(whileReopened.get("mostRuns").get(0).get("runs").asInt()).isEqualTo(2);
    }

    private List<UUID> rosterIds(ApiClient api, String base, UUID teamId) {
        JsonNode r = api.get(base + "/roster").expect(200).json();
        List<UUID> out = new ArrayList<>();
        for (JsonNode p : r) {
            if (teamId.toString().equals(p.get("teamId").asString())) {
                out.add(UUID.fromString(p.get("squadMemberId").asString()));
            }
        }
        return out;
    }
}
