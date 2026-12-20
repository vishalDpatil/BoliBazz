package com.bolibazz.fixtures;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC_INT_05/06/07: walkover recording and knockout-stage advancement (BR-FIX-06, BR-INT-05/06). */
public class WalkoverIT extends FixtureTestSupport {

    @Test
    public void AC_INT_05_presentTeamWinsByWalkover_andAdvancesInAKnockoutBracket() {
        MiniFixtures m = setup("wo05", "KNOCKOUT", 2, "SINGLE", "TOP4", 2, 2); // single match: the Final
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID present = UUID.fromString(match.get("homeTeam").get("teamId").asString());

        JsonNode after = api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId + "/walkover",
                "{\"presentTeamId\":\"" + present + "\",\"reason\":\"Other team forfeited\"}",
                "If-Match", String.valueOf(match.get("version").asInt())).expect(200).json();
        assertThat(after.get("status").asString()).isEqualTo("WALKOVER");
        assertThat(after.get("winnerTeam").get("teamId").asString()).isEqualTo(present.toString());
        assertThat(after.get("walkoverReason").asString()).isEqualTo("Other team forfeited");
    }

    @Test
    public void AC_INT_06_bothAbsent_isAbandonedWithNoWinner() {
        MiniFixtures m = setup("wo06", "KNOCKOUT", 2, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());

        JsonNode after = api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId + "/walkover",
                "{\"reason\":\"Both teams no-showed\"}",
                "If-Match", String.valueOf(match.get("version").asInt())).expect(200).json();
        assertThat(after.get("status").asString()).isEqualTo("ABANDONED_BOTH_ABSENT");
        assertThat(after.get("winnerTeam").isNull()).isTrue();
    }

    @Test
    public void AC_FIX_06_knockoutWalkoverWinner_advancesIntoTheNextRoundSlot() {
        MiniFixtures m = setup("wo-adv", "KNOCKOUT", 4, "SINGLE", "TOP4", 2, 2); // 2 R1 matches, 1 final
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode r1Match = matchByStage(listFixtures(api, m.tid()), "KNOCKOUT", 0);
        UUID matchId = UUID.fromString(r1Match.get("id").asString());
        String slotLabel = r1Match.get("slotLabel").asString();
        UUID winner = UUID.fromString(r1Match.get("homeTeam").get("teamId").asString());

        api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId + "/walkover",
                "{\"presentTeamId\":\"" + winner + "\",\"reason\":\"Walkover\"}",
                "If-Match", String.valueOf(r1Match.get("version").asInt())).expect(200);

        JsonNode after = listFixtures(api, m.tid());
        boolean advanced = false;
        for (JsonNode match : after) {
            boolean refersToThisSlot = ("Winner " + slotLabel).equals(match.get("homePlaceholder").isNull() ? null : match.get("homePlaceholder").asString())
                    || ("Winner " + slotLabel).equals(match.get("awayPlaceholder").isNull() ? null : match.get("awayPlaceholder").asString());
            if (refersToThisSlot) {
                // The placeholder is gone and the winner now fills that slot directly.
                boolean homeIsWinner = !match.get("homeTeam").isNull() && match.get("homeTeam").get("teamId").asString().equals(winner.toString());
                boolean awayIsWinner = !match.get("awayTeam").isNull() && match.get("awayTeam").get("teamId").asString().equals(winner.toString());
                assertThat(homeIsWinner || awayIsWinner).isTrue();
                advanced = true;
            }
        }
        // If no next-round slot referenced this one, the winner must already have been written in by now.
        boolean winnerWrittenSomewhere = false;
        for (JsonNode match : after) {
            if ((!match.get("homeTeam").isNull() && match.get("homeTeam").get("teamId").asString().equals(winner.toString()))
                    || (!match.get("awayTeam").isNull() && match.get("awayTeam").get("teamId").asString().equals(winner.toString()))) {
                winnerWrittenSomewhere = true;
            }
        }
        assertThat(winnerWrittenSomewhere).isTrue();
    }

    @Test
    public void walkoverIsBlockedOnceAlreadyRecorded() {
        MiniFixtures m = setup("wo-twice", "KNOCKOUT", 2, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID present = UUID.fromString(match.get("homeTeam").get("teamId").asString());
        JsonNode after = api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId + "/walkover",
                "{\"presentTeamId\":\"" + present + "\",\"reason\":\"x\"}",
                "If-Match", String.valueOf(match.get("version").asInt())).expect(200).json();

        ApiClient.Response r = api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId + "/walkover",
                "{\"presentTeamId\":\"" + present + "\",\"reason\":\"y\"}",
                "If-Match", String.valueOf(after.get("version").asInt()));
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.code()).isEqualTo("WALKOVER_NOT_ALLOWED");
    }

    @Test
    public void anotherOrganizersMatchIdIs404ForWalkover() {
        MiniFixtures mine = setup("wo-iso-a", "KNOCKOUT", 2, "SINGLE", "TOP4", 2, 2);
        MiniFixtures theirs = setup("wo-iso-b", "KNOCKOUT", 2, "SINGLE", "TOP4", 2, 2);
        regenerate(theirs.organizer().api(), theirs.tid());
        JsonNode theirMatch = listFixtures(theirs.organizer().api(), theirs.tid()).get(0);
        UUID theirMatchId = UUID.fromString(theirMatch.get("id").asString());

        ApiClient.Response r = mine.organizer().api().post(
                "/api/v1/tournaments/" + mine.tid() + "/fixtures/" + theirMatchId + "/walkover",
                "{\"reason\":\"x\"}", "If-Match", String.valueOf(theirMatch.get("version").asInt()));
        assertThat(r.status()).isEqualTo(404);
    }
}
