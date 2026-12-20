package com.bolibazz.fixtures;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC_FIX_01/02/07 end to end, the regenerate guard, and tournament isolation (P-38). */
public class FixtureRegenerateIT extends FixtureTestSupport {

    @Test
    public void AC_FIX_01_leagueRegenerate_producesSingleRoundRobinPairings() {
        MiniFixtures m = setup("fix01", "LEAGUE", 4, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        JsonNode result = regenerate(api, m.tid());
        assertThat(result.get("added").asInt()).isEqualTo(6); // 4 teams * 3 / 2
        assertThat(result.get("removed").asInt()).isEqualTo(0);
        assertThat(result.get("matches")).hasSize(6);
    }

    @Test
    public void AC_FIX_07_knockoutRegenerate_producesTeamsMinusOneMatches() {
        MiniFixtures m = setup("fix07", "KNOCKOUT", 6, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        JsonNode result = regenerate(api, m.tid());
        long realMatches = 0;
        for (JsonNode match : result.get("matches")) {
            if (!match.get("bye").asBoolean()) {
                realMatches++;
            }
        }
        assertThat(realMatches).isEqualTo(5); // 6 - 1
    }

    @Test
    public void leaguePlayoffs_insertsLeagueFixturesPlusPlayoffPlaceholders() {
        MiniFixtures m = setup("fixpo", "LEAGUE_PLAYOFFS", 4, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        JsonNode result = regenerate(api, m.tid());
        JsonNode matches = listFixtures(api, m.tid());
        long leagueCount = 0;
        long playoffCount = 0;
        for (JsonNode match : matches) {
            if ("LEAGUE".equals(match.get("stage").asString())) {
                leagueCount++;
            } else if ("PLAYOFF".equals(match.get("stage").asString())) {
                playoffCount++;
                assertThat(match.get("homeTeam").isNull()).isTrue();
                assertThat(match.get("homePlaceholder").asString()).isNotBlank();
            }
        }
        assertThat(leagueCount).isEqualTo(6);
        assertThat(playoffCount).isEqualTo(3); // TOP4: SF1, SF2, Final
        assertThat(result.get("added").asInt()).isEqualTo(9);
    }

    @Test
    public void AC_FIX_02_onlyScheduleFieldsAreEditable() {
        MiniFixtures m = setup("fix02", "LEAGUE", 4, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        int version = match.get("version").asInt();

        JsonNode updated = api.patch("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId,
                "{\"date\":\"2027-01-15\",\"time\":\"18:30:00\",\"court\":\"Court 2\"}",
                "If-Match", String.valueOf(version)).expect(200).json();
        assertThat(updated.get("date").asString()).isEqualTo("2027-01-15");
        assertThat(updated.get("court").asString()).isEqualTo("Court 2");
        // The teams themselves never change through this endpoint - no add/delete/re-pair control exists.
        assertThat(updated.get("homeTeam")).isEqualTo(match.get("homeTeam"));
        assertThat(updated.get("awayTeam")).isEqualTo(match.get("awayTeam"));
    }

    @Test
    public void regenerateIsBlockedOnceALineupExists() {
        MiniFixtures m = setup("fixlock", "LEAGUE", 4, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID homeTeamId = UUID.fromString(match.get("homeTeam").get("teamId").asString());
        JsonNode eligible = api.get("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId + "/lineups/" + homeTeamId + "/eligible-players")
                .expect(200).json();
        java.util.List<String> ids = new java.util.ArrayList<>();
        eligible.forEach(p -> ids.add(p.get("squadMemberId").asString()));
        api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId + "/lineups/" + homeTeamId,
                "{\"squadMemberIds\":[\"" + String.join("\",\"", ids) + "\"]}",
                "If-Match", String.valueOf(match.get("version").asInt())).expect(200);

        ApiClient.Response r = api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/regenerate", null);
        assertThat(r.status()).isEqualTo(409);
        assertThat(r.code()).isEqualTo("FIXTURES_IN_PROGRESS");
    }

    @Test
    public void anotherOrganizersMatchIdIs404() {
        MiniFixtures mine = setup("fixiso-a", "LEAGUE", 4, "SINGLE", "TOP4", 2, 2);
        MiniFixtures theirs = setup("fixiso-b", "LEAGUE", 4, "SINGLE", "TOP4", 2, 2);
        regenerate(theirs.organizer().api(), theirs.tid());
        JsonNode theirMatch = listFixtures(theirs.organizer().api(), theirs.tid()).get(0);
        UUID theirMatchId = UUID.fromString(theirMatch.get("id").asString());

        ApiClient.Response r = mine.organizer().api().patch(
                "/api/v1/tournaments/" + mine.tid() + "/fixtures/" + theirMatchId, "{\"court\":\"X\"}",
                "If-Match", String.valueOf(theirMatch.get("version").asInt()));
        assertThat(r.status()).isEqualTo(404);
    }

    @Test
    public void anotherOrganizersTeamIdIs404ForEligiblePlayers() {
        MiniFixtures mine = setup("fixiso-c", "LEAGUE", 4, "SINGLE", "TOP4", 2, 2);
        MiniFixtures theirs = setup("fixiso-d", "LEAGUE", 4, "SINGLE", "TOP4", 2, 2);
        regenerate(mine.organizer().api(), mine.tid());
        JsonNode myMatch = listFixtures(mine.organizer().api(), mine.tid()).get(0);
        UUID myMatchId = UUID.fromString(myMatch.get("id").asString());

        ApiClient.Response r = mine.organizer().api().get(
                "/api/v1/tournaments/" + mine.tid() + "/fixtures/" + myMatchId + "/lineups/" + theirs.teamIds().get(0) + "/eligible-players");
        assertThat(r.status()).isEqualTo(404);
    }
}
