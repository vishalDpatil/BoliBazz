package com.bolibazz.fixtures;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** Public fixture list (P-38): placeholders and walkover reasons are fine to expose; nothing else leaks. */
public class PublicFixturesPrivacyIT extends FixtureTestSupport {

    @Test
    public void publicFixturesShowScheduleAndPlaceholders_withNoSquadMemberOrInternalIds() {
        MiniFixtures m = setup("pub01", "LEAGUE_PLAYOFFS", 4, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID home = UUID.fromString(match.get("homeTeam").get("teamId").asString());
        api.patch("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId, "{\"court\":\"Court 1\"}",
                "If-Match", String.valueOf(match.get("version").asInt())).expect(200);

        String code = viewerCode(api, m.tid());
        ApiClient.Response r = anonymous().get("/api/v1/viewer/" + code + "/fixtures");
        r.expect(200);
        String body = r.body();
        assertThat(body).contains("\"stage\":\"LEAGUE\"");
        assertThat(body).contains("\"stage\":\"PLAYOFF\"");
        assertThat(body).contains("1st place"); // playoff placeholder, fine to show
        assertThat(body).contains("Court 1");
        assertThat(body).doesNotContain("squadMemberId");
        assertThat(body).doesNotContain(home.toString()); // no raw team UUIDs, names only
        assertThat(body).contains(matchId.toString()); // match IDs are exposed for public scorecard links
        assertThat(body).doesNotContain("version");
    }

    @Test
    public void publicFixturesShowWalkoverReason_whichIsNotPrivate() {
        MiniFixtures m = setup("pub02", "KNOCKOUT", 2, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID present = UUID.fromString(match.get("homeTeam").get("teamId").asString());
        api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId + "/walkover",
                "{\"presentTeamId\":\"" + present + "\",\"reason\":\"Rain washout, opponent conceded\"}",
                "If-Match", String.valueOf(match.get("version").asInt())).expect(200);

        String code = viewerCode(api, m.tid());
        String body = anonymous().get("/api/v1/viewer/" + code + "/fixtures").expect(200).body();
        assertThat(body).contains("Rain washout, opponent conceded");
        assertThat(body).contains("\"status\":\"WALKOVER\"");
    }
}
