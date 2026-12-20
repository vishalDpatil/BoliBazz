package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.FixtureTestSupport;
import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC-COR-06/07, BR-COR-06/07: reopen an Official knockout result, replace winner, and enforce bracket protection. */
public class ReopenOfficialResultIT extends FixtureTestSupport {

    @Test
    public void AC_COR_06_07_reopenKnockoutResult_replacesWinnerUntilFinalStarts() {
        MiniFixtures m = setup("rop01", "KNOCKOUT", 4, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode all = listFixtures(api, m.tid());
        JsonNode sf1 = all.get(0);
        JsonNode sf2 = all.get(1);
        JsonNode finalMatch = all.get(2);

        UUID sf1Id = UUID.fromString(sf1.get("id").asString());
        UUID sf1Home = UUID.fromString(sf1.get("homeTeam").get("teamId").asString());
        UUID sf1Away = UUID.fromString(sf1.get("awayTeam").get("teamId").asString());

        JsonNode sf1Official = finishMatchWithWinner(api, m.tid(), sf1Id, sf1Home, sf1Away, sf1.get("version").asInt());
        assertThat(sf1Official.get("status").asString()).isEqualTo("OFFICIAL");

        // Final now has sf1Home in homeTeam.
        JsonNode finalAfterSf1 = findMatch(api, m.tid(), UUID.fromString(finalMatch.get("id").asString()));
        assertThat(finalAfterSf1.get("homeTeam").get("teamId").asString()).isEqualTo(sf1Home.toString());

        // Reopen SF1 -> viewer sees "Under correction", then replace winner with sf1Away.
        String sf1Base = "/api/v1/tournaments/" + m.tid() + "/matches/" + sf1Id + "/scoring";
        JsonNode reopened = api.post(sf1Base + "/reopen", "{\"reason\":\"Wrong score\"}",
                "If-Match", sf1Official.get("version").asString()).expect(200).json();
        assertThat(reopened.get("status").asString()).isEqualTo("UNDER_CORRECTION");

        String code = viewerCode(api, m.tid());
        JsonNode pub = anonymous().get("/api/v1/viewer/" + code + "/matches/" + sf1Id + "/scoring").expect(200).json();
        assertThat(pub.get("statusMessage").asString()).isEqualTo("Under correction");

        JsonNode replaced = api.post(sf1Base + "/reopen/winner", "{\"newWinnerTeamId\":\"" + sf1Away + "\"}",
                "If-Match", reopened.get("version").asString()).expect(200).json();
        assertThat(replaced.get("status").asString()).isEqualTo("OFFICIAL");

        JsonNode finalAfterReplace = findMatch(api, m.tid(), UUID.fromString(finalMatch.get("id").asString()));
        assertThat(finalAfterReplace.get("homeTeam").get("teamId").asString()).isEqualTo(sf1Away.toString());

        // Finish SF2 so Final can be lined up & started, then confirm BR-COR-07 blocks a second winner change.
        UUID sf2Id = UUID.fromString(sf2.get("id").asString());
        UUID sf2Home = UUID.fromString(sf2.get("homeTeam").get("teamId").asString());
        UUID sf2Away = UUID.fromString(sf2.get("awayTeam").get("teamId").asString());
        finishMatchWithWinner(api, m.tid(), sf2Id, sf2Home, sf2Away, sf2.get("version").asInt());

        JsonNode finalReady = findMatch(api, m.tid(), UUID.fromString(finalMatch.get("id").asString()));
        UUID finalId = UUID.fromString(finalReady.get("id").asString());
        JsonNode afterF1 = submitFullLineup(api, m.tid(), finalId, sf1Away, finalReady.get("version").asInt());
        JsonNode afterF2 = submitFullLineup(api, m.tid(), finalId, sf2Home, afterF1.get("match").get("version").asInt());
        api.post("/api/v1/tournaments/" + m.tid() + "/matches/" + finalId + "/scoring/toss",
                "{\"wonByTeamId\":\"" + sf1Away + "\",\"decision\":\"BAT\"}",
                "If-Match", afterF2.get("match").get("version").asString()).expect(200);

        JsonNode reopenedAgain = api.post(sf1Base + "/reopen", "{\"reason\":\"Late review\"}",
                "If-Match", replaced.get("version").asString()).expect(200).json();
        ApiClient.Response locked = api.post(sf1Base + "/reopen/winner", "{\"newWinnerTeamId\":\"" + sf1Home + "\"}",
                "If-Match", reopenedAgain.get("version").asString());
        assertThat(locked.status()).isEqualTo(409);
        assertThat(locked.code()).isEqualTo("BRACKET_LOCKED");
    }

    private JsonNode finishMatchWithWinner(ApiClient api, UUID tid, UUID matchId, UUID winner, UUID loser, int version) {
        JsonNode afterW = submitFullLineup(api, tid, matchId, winner, version);
        JsonNode afterL = submitFullLineup(api, tid, matchId, loser, afterW.get("match").get("version").asInt());
        String base = "/api/v1/tournaments/" + tid + "/matches/" + matchId + "/scoring";
        JsonNode afterToss = api.post(base + "/toss", "{\"wonByTeamId\":\"" + winner + "\",\"decision\":\"BAT\"}",
                "If-Match", afterL.get("match").get("version").asString()).expect(200).json();

        List<UUID> winPlayers = eligibleIds(api, tid, matchId, winner);
        List<UUID> losePlayers = eligibleIds(api, tid, matchId, loser);
        JsonNode b1 = api.post(base + "/balls", "{\"ballNumber\":1,\"control\":\"TWO\",\"bowlerSquadMemberId\":\""
                        + losePlayers.get(0) + "\",\"strikerSquadMemberId\":\"" + winPlayers.get(0)
                        + "\",\"nonStrikerSquadMemberId\":\"" + winPlayers.get(1) + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
        JsonNode inn2 = api.post(base + "/end-innings", "{}", "If-Match", b1.get("version").asString()).expect(200).json();
        JsonNode b2 = api.post(base + "/balls", "{\"ballNumber\":1,\"control\":\"DOT\",\"bowlerSquadMemberId\":\""
                        + winPlayers.get(0) + "\",\"strikerSquadMemberId\":\"" + losePlayers.get(0)
                        + "\",\"nonStrikerSquadMemberId\":\"" + losePlayers.get(1) + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
        JsonNode inn2Done = api.post(base + "/end-innings", "{}", "If-Match", b2.get("version").asString()).expect(200).json();
        JsonNode submitted = api.post(base + "/submit", "{}", "If-Match", inn2Done.get("version").asString()).expect(200).json();
        return api.post(base + "/confirm", "{}", "If-Match", submitted.get("version").asString()).expect(200).json();
    }

    private JsonNode findMatch(ApiClient api, UUID tid, UUID matchId) {
        JsonNode list = listFixtures(api, tid);
        for (JsonNode n : list) {
            if (matchId.toString().equals(n.get("id").asString())) {
                return n;
            }
        }
        throw new AssertionError("Match not found: " + matchId);
    }

    private JsonNode submitFullLineup(ApiClient api, UUID tid, UUID matchId, UUID teamId, int version) {
        List<String> ids = eligibleIds(api, tid, matchId, teamId).stream().map(UUID::toString).toList();
        return api.post("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId,
                "{\"squadMemberIds\":[\"" + String.join("\",\"", ids) + "\"]}",
                "If-Match", String.valueOf(version)).expect(200).json();
    }

    private List<UUID> eligibleIds(ApiClient api, UUID tid, UUID matchId, UUID teamId) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId + "/eligible-players")
                .expect(200).json();
        List<UUID> out = new ArrayList<>();
        eligible.forEach(p -> out.add(UUID.fromString(p.get("squadMemberId").asString())));
        return out;
    }
}
