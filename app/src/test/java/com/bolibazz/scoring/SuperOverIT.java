package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.FixtureTestSupport;
import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** AC-SO-01 to 06 / BR-SO-01 to 05: tied match routes to Super Over, chained tie, eligibility block, and standings. */
public class SuperOverIT extends FixtureTestSupport {

    @Test
    public void AC_SO_01_to_06_chainedSuperOvers_enforceEligibilityAndUpdateStandings() throws Exception {
        MiniFixtures m = setup("so01", "LEAGUE", 3, "SINGLE", "TOP4", 3, 3);
        ApiClient api = m.organizer().api();
        JsonNode rulesView = api.get("/api/v1/tournaments/" + m.tid() + "/rules").expect(200).json();
        ObjectNode rules = (ObjectNode) JsonMapper.builder().build().readTree(rulesView.get("rules").toString());
        rules.put("tiePolicy", "SUPER_OVER_ALWAYS");
        api.put("/api/v1/tournaments/" + m.tid() + "/rules", rules.toString(),
                "If-Match", rulesView.get("version").asString()).expect(200);

        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID home = UUID.fromString(match.get("homeTeam").get("teamId").asString());
        UUID away = UUID.fromString(match.get("awayTeam").get("teamId").asString());

        List<UUID> homePlayers = eligibleIds(api, m.tid(), matchId, home);
        List<UUID> awayPlayers = eligibleIds(api, m.tid(), matchId, away);
        JsonNode afterHome = submitLineup(api, m.tid(), matchId, home, homePlayers, match.get("version").asInt());
        JsonNode afterAway = submitLineup(api, m.tid(), matchId, away, awayPlayers, afterHome.get("match").get("version").asInt());

        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + matchId + "/scoring";
        JsonNode afterToss = api.post(base + "/toss", "{\"wonByTeamId\":\"" + home + "\",\"decision\":\"BAT\"}",
                "If-Match", afterAway.get("match").get("version").asString()).expect(200).json();

        // Tie normal match at 1-1 -> automatically enters SUPER_OVER with currentInnings = null.
        JsonNode b1 = ball(api, base, 1, "ONE", awayPlayers.get(0), homePlayers.get(0), homePlayers.get(1));
        JsonNode inn2 = api.post(base + "/end-innings", "{}", "If-Match", b1.get("version").asString()).expect(200).json();
        JsonNode b2 = ball(api, base, 1, "ONE", homePlayers.get(0), awayPlayers.get(0), awayPlayers.get(1));
        JsonNode tied = api.post(base + "/end-innings", "{}", "If-Match", b2.get("version").asString()).expect(200).json();
        assertThat(tied.get("status").asString()).isEqualTo("SUPER_OVER");
        assertThat(tied.get("currentInnings").isNull()).isTrue();

        // Round 1 nomination: away (batted second) bats first in SO1.
        String startR1 = startBody(awayPlayers, homePlayers.get(0), homePlayers, awayPlayers.get(0));
        JsonNode so1 = api.post(base + "/super-over/start", startR1,
                "If-Match", tied.get("version").asString()).expect(200).json();
        assertThat(so1.get("currentInnings").asString()).isEqualTo("SO1");
        assertThat(so1.get("battingTeamId").asString()).isEqualTo(away.toString());

        // Bowl 6 dots in SO1 -> auto-flips to SO1B with home batting and target 1.
        JsonNode afterSo1 = null;
        for (int i = 1; i <= 6; i++) {
            afterSo1 = ball(api, base, i, "DOT", homePlayers.get(0), awayPlayers.get(0), awayPlayers.get(1));
        }
        assertThat(afterSo1.get("currentInnings").asString()).isEqualTo("SO1B");
        assertThat(afterSo1.get("battingTeamId").asString()).isEqualTo(home.toString());
        assertThat(afterSo1.get("target").asInt()).isEqualTo(1);

        // Tied again -> returns to SUPER_OVER waiting for round 2 nominations.
        JsonNode tiedAgain = api.post(base + "/super-over/outcome",
                "{\"roundNumber\":1,\"tiedAgain\":true}",
                "If-Match", afterSo1.get("version").asString()).expect(200).json();
        assertThat(tiedAgain.get("status").asString()).isEqualTo("SUPER_OVER");
        assertThat(tiedAgain.get("currentInnings").isNull()).isTrue();

        // Submitting scorecard before Super Over outcome is recorded is blocked with 409.
        ApiClient.Response submitEarly = api.post(base + "/submit", "{}",
                "If-Match", tiedAgain.get("version").asString());
        assertThat(submitEarly.status()).isEqualTo(409);
        assertThat(submitEarly.code()).isEqualTo("SUPER_OVER_OUTCOME_REQUIRED");

        // Reusing round 1's bowler is blocked (BR-SO-03).
        ApiClient.Response repeatBowler = api.post(base + "/super-over/start", startR1,
                "If-Match", tiedAgain.get("version").asString());
        assertThat(repeatBowler.status()).isEqualTo(422);
        assertThat(repeatBowler.code()).isEqualTo("SUPER_OVER_PLAYER_INELIGIBLE");

        // Round 2 with new bowlers succeeds and awards win to away.
        String startR2 = startBody(awayPlayers, homePlayers.get(1), homePlayers, awayPlayers.get(1));
        JsonNode so2 = api.post(base + "/super-over/start", startR2,
                "If-Match", tiedAgain.get("version").asString()).expect(200).json();
        assertThat(so2.get("currentInnings").asString()).isEqualTo("SO2");

        JsonNode awaiting = api.post(base + "/super-over/outcome",
                "{\"roundNumber\":2,\"winnerTeamId\":\"" + away + "\",\"tiedAgain\":false}",
                "If-Match", so2.get("version").asString()).expect(200).json();
        assertThat(awaiting.get("status").asString()).isEqualTo("AWAITING_CONFIRMATION");

        JsonNode official = api.post(base + "/confirm", "{}",
                "If-Match", awaiting.get("version").asString()).expect(200).json();
        assertThat(official.get("status").asString()).isEqualTo("OFFICIAL");

        JsonNode standings = api.get("/api/v1/tournaments/" + m.tid() + "/standings").expect(200).json();
        assertThat(standings.get(0).get("teamId").asString()).isEqualTo(away.toString());
        assertThat(standings.get(0).get("won").asInt()).isEqualTo(1);
        assertThat(standings.get(0).get("tied").asInt()).isZero();
        assertThat(standings.get(0).get("points").asInt()).isEqualTo(2);
    }

    private static String startBody(List<UUID> teamABatters, UUID teamABowler, List<UUID> teamBBatters, UUID teamBBowler) {
        return "{\"teamABatters\":[\"" + teamABatters.get(0) + "\",\"" + teamABatters.get(1) + "\",\"" + teamABatters.get(2)
                + "\"],\"teamABowler\":\"" + teamABowler + "\",\"teamBBatters\":[\"" + teamBBatters.get(0) + "\",\""
                + teamBBatters.get(1) + "\",\"" + teamBBatters.get(2) + "\"],\"teamBBowler\":\"" + teamBBowler + "\"}";
    }

    private JsonNode ball(ApiClient api, String base, int ballNumber, String control, UUID bowler, UUID striker, UUID nonStriker) {
        return api.post(base + "/balls", "{\"ballNumber\":" + ballNumber + ",\"control\":\"" + control + "\","
                        + "\"bowlerSquadMemberId\":\"" + bowler + "\",\"strikerSquadMemberId\":\"" + striker + "\","
                        + "\"nonStrikerSquadMemberId\":\"" + nonStriker + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
    }

    private List<UUID> eligibleIds(ApiClient api, UUID tid, UUID matchId, UUID teamId) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId + "/eligible-players")
                .expect(200).json();
        List<UUID> out = new ArrayList<>();
        eligible.forEach(p -> out.add(UUID.fromString(p.get("squadMemberId").asString())));
        return out;
    }

    private JsonNode submitLineup(ApiClient api, UUID tid, UUID matchId, UUID teamId, List<UUID> ids, int version) {
        String quoted = ids.stream().map(UUID::toString).collect(java.util.stream.Collectors.joining("\",\""));
        return api.post("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId,
                "{\"squadMemberIds\":[\"" + quoted + "\"]}", "If-Match", String.valueOf(version)).expect(200).json();
    }
}
