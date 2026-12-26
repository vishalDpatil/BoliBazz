package com.bolibazz.fixtures;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** Branch coverage for FixtureService (reschedule, updateSchedule, walkover) and LineupService. */
public class FixtureBranchCoverageIT extends FixtureTestSupport {

    @Test
    public void reschedule_allMoveModes_andErrors() {
        MiniFixtures m = setup("fixres", "LEAGUE", 4, "DOUBLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode all = listFixtures(api, m.tid());
        assertThat(all).hasSize(12); // double round-robin 4 teams

        JsonNode m0 = all.get(0);
        UUID id0 = UUID.fromString(m0.get("id").asString());
        int v0 = m0.get("version").asInt();

        // Stale version
        api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + id0 + "/reschedule",
                "{\"move\":\"NONE\"}", "If-Match", String.valueOf(v0 + 99)).expect(409);

        // MOVE_LATER
        JsonNode afterLater = api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + id0 + "/reschedule",
                "{\"date\":\"2027-02-01\",\"time\":\"10:00:00\",\"court\":\"C1\",\"reason\":\"Rain\",\"move\":\"MOVE_LATER\"}",
                "If-Match", String.valueOf(v0)).expect(200).json();
        assertThat(afterLater.get(1).get("id").asString()).isEqualTo(id0.toString());

        // MOVE_EARLIER
        int v1 = afterLater.get(1).get("version").asInt();
        JsonNode afterEarlier = api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + id0 + "/reschedule",
                "{\"move\":\"MOVE_EARLIER\",\"court\":\"   \"}",
                "If-Match", String.valueOf(v1)).expect(200).json();
        assertThat(afterEarlier.get(0).get("id").asString()).isEqualTo(id0.toString());

        // MOVE_END
        int v2 = afterEarlier.get(0).get("version").asInt();
        JsonNode afterEnd = api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + id0 + "/reschedule",
                "{\"move\":\"MOVE_END\",\"reason\":\"   \"}",
                "If-Match", String.valueOf(v2)).expect(200).json();
        assertThat(afterEnd.get(afterEnd.size() - 1).get("id").asString()).isEqualTo(id0.toString());

        // updateSchedule with null body & stale version
        JsonNode last = afterEnd.get(afterEnd.size() - 1);
        int v3 = last.get("version").asInt();
        api.patch("/api/v1/tournaments/" + m.tid() + "/fixtures/" + id0, null,
                "If-Match", String.valueOf(v3)).expect(200);
        api.patch("/api/v1/tournaments/" + m.tid() + "/fixtures/" + id0, "{}",
                "If-Match", String.valueOf(v3)).expect(409);

        // walkover errors & both-absent
        api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + id0 + "/walkover",
                "{\"presentTeamId\":\"" + UUID.randomUUID() + "\"}",
                "If-Match", String.valueOf(v3 + 1)).expect(422);
        api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + id0 + "/walkover",
                "{}", "If-Match", String.valueOf(v3 + 99)).expect(409);
        api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + id0 + "/walkover",
                null, "If-Match", String.valueOf(v3 + 1)).expect(200);

        // Reschedule & walkover after match is ABANDONED_BOTH_ABSENT -> 422
        api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + id0 + "/reschedule",
                "{\"move\":\"NONE\"}", "If-Match", String.valueOf(v3 + 2)).expect(422);
        api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + id0 + "/walkover",
                "{}", "If-Match", String.valueOf(v3 + 2)).expect(422);
    }

    @Test
    public void lineup_validationErrors() {
        MiniFixtures m = setup("fixlin", "LEAGUE", 4, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID homeTeamId = UUID.fromString(match.get("homeTeam").get("teamId").asString());
        int version = match.get("version").asInt();

        JsonNode eligible = api.get("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId
                + "/lineups/" + homeTeamId + "/eligible-players").expect(200).json();
        List<String> ids = new ArrayList<>();
        eligible.forEach(p -> ids.add(p.get("squadMemberId").asString()));

        // Stale version
        api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId + "/lineups/" + homeTeamId,
                "{\"squadMemberIds\":[\"" + String.join("\",\"", ids) + "\"]}",
                "If-Match", String.valueOf(version + 99)).expect(409);

        // Duplicate player
        api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId + "/lineups/" + homeTeamId,
                "{\"squadMemberIds\":[\"" + ids.get(0) + "\",\"" + ids.get(0) + "\"]}",
                "If-Match", String.valueOf(version)).expect(422);

        // Invalid player
        api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId + "/lineups/" + homeTeamId,
                "{\"squadMemberIds\":[\"" + UUID.randomUUID() + "\"]}",
                "If-Match", String.valueOf(version)).expect(422);

        // Wrong size (empty)
        api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId + "/lineups/" + homeTeamId,
                "{\"squadMemberIds\":[]}",
                "If-Match", String.valueOf(version)).expect(422);
    }
}
