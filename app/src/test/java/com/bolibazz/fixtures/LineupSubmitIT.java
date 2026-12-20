package com.bolibazz.fixtures;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC_MAT_01/03/03a, AC_WDR_04/05/07: headcount, bowling-pattern feasibility, and the repeat-bowler flag. */
public class LineupSubmitIT extends FixtureTestSupport {

    @Test
    public void bothTeamsSubmittingLocksTheLineupAndTheMatch() {
        MiniFixtures m = setup("lin01", "KNOCKOUT", 2, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID home = UUID.fromString(match.get("homeTeam").get("teamId").asString());
        UUID away = UUID.fromString(match.get("awayTeam").get("teamId").asString());

        JsonNode afterHome = submitFullLineup(api, m.tid(), matchId, home, match.get("version").asInt());
        assertThat(afterHome.get("match").get("status").asString()).isEqualTo("SCHEDULED");
        JsonNode afterAway = submitFullLineup(api, m.tid(), matchId, away, afterHome.get("match").get("version").asInt());
        assertThat(afterAway.get("match").get("status").asString()).isEqualTo("LINEUPS_SET");
    }

    @Test
    public void AC_WDR_04_oneShortOfPlayingSide_feasibleWithRepeatBowlerFlagSet() {
        Organizer org = newOrganizer("lin02");
        UUID tid = createTournament(org.api(), "LIN-02 Cup");
        ApiClient api = org.api();
        setRules(api, tid, "KNOCKOUT", 2, "SINGLE", "TOP4", 8); // playingSide 8, oversPerSide 8 (fresh every over)
        List<UUID> teamIds = teamIdsOf(api, tid);
        seedFinishedAuction(tid);
        seedActiveMembers(tid, teamIds.get(0), 7); // one short
        seedActiveMembers(tid, teamIds.get(1), 8);
        regenerate(api, tid);
        JsonNode match = listFixtures(api, tid).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());

        List<String> ids = eligibleIds(api, tid, matchId, teamIds.get(0));
        assertThat(ids).hasSize(7);
        JsonNode result = submit(api, tid, matchId, teamIds.get(0), ids, match.get("version").asInt());
        assertThat(result.get("accepted").asInt()).isEqualTo(7);
        assertThat(result.get("repeatBowlerNeeded").asBoolean()).isTrue();
        assertThat(result.get("match").get("repeatBowlerTeam").get("teamId").asString()).isEqualTo(teamIds.get(0).toString());
    }

    @Test
    public void AC_WDR_07_twoShortOfPlayingSide_walkoverRequired() {
        Organizer org = newOrganizer("lin03");
        UUID tid = createTournament(org.api(), "LIN-03 Cup");
        ApiClient api = org.api();
        setRules(api, tid, "KNOCKOUT", 2, "SINGLE", "TOP4", 8);
        List<UUID> teamIds = teamIdsOf(api, tid);
        seedFinishedAuction(tid);
        seedActiveMembers(tid, teamIds.get(0), 6); // two short
        seedActiveMembers(tid, teamIds.get(1), 8);
        regenerate(api, tid);
        JsonNode match = listFixtures(api, tid).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        List<String> ids = eligibleIds(api, tid, matchId, teamIds.get(0));

        ApiClient.Response r = api.post("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamIds.get(0),
                "{\"squadMemberIds\":[\"" + String.join("\",\"", ids) + "\"]}",
                "If-Match", String.valueOf(match.get("version").asInt()));
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.code()).isEqualTo("WALKOVER_REQUIRED");
    }

    @Test
    public void submittingALineupForATeamNotInThisMatch_isRejected() {
        MiniFixtures m = setup("lin05", "LEAGUE", 4, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID home = UUID.fromString(match.get("homeTeam").get("teamId").asString());
        UUID away = UUID.fromString(match.get("awayTeam").get("teamId").asString());
        UUID outsider = m.teamIds().stream().filter(t -> !t.equals(home) && !t.equals(away)).findFirst().orElseThrow();

        ApiClient.Response eligible = api.get(
                "/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId + "/lineups/" + outsider + "/eligible-players");
        assertThat(eligible.status()).isEqualTo(404);
        assertThat(eligible.code()).isEqualTo("TEAM_NOT_IN_MATCH");

        ApiClient.Response r = api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId + "/lineups/" + outsider,
                "{\"squadMemberIds\":[]}", "If-Match", String.valueOf(match.get("version").asInt()));
        assertThat(r.status()).isEqualTo(404);
        assertThat(r.code()).isEqualTo("TEAM_NOT_IN_MATCH");
    }

    @Test
    public void submittingTheSamePlayerTwice_isRejected() {
        MiniFixtures m = setup("lin06", "KNOCKOUT", 2, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID home = UUID.fromString(match.get("homeTeam").get("teamId").asString());
        List<String> ids = eligibleIds(api, m.tid(), matchId, home);
        List<String> duplicated = new ArrayList<>(List.of(ids.get(0), ids.get(0)));

        ApiClient.Response r = api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId + "/lineups/" + home,
                "{\"squadMemberIds\":[\"" + String.join("\",\"", duplicated) + "\"]}", "If-Match",
                String.valueOf(match.get("version").asInt()));
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.code()).isEqualTo("LINEUP_DUPLICATE_PLAYER");
    }

    @Test
    public void AC_MAT_03_wrongSizeLineup_isRejected() {
        MiniFixtures m = setup("lin04", "KNOCKOUT", 2, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID home = UUID.fromString(match.get("homeTeam").get("teamId").asString());
        List<String> ids = eligibleIds(api, m.tid(), matchId, home);

        ApiClient.Response r = api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId + "/lineups/" + home,
                "{\"squadMemberIds\":[\"" + ids.get(0) + "\"]}", "If-Match", String.valueOf(match.get("version").asInt()));
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.code()).isEqualTo("LINEUP_WRONG_SIZE");
    }

    private void seedActiveMembers(UUID tid, UUID teamId, int count) {
        for (int i = 0; i < count; i++) {
            UUID applicantId = seedApprovedApplicant(tid, "P-" + teamId.toString().substring(0, 4) + "-" + i, "BATSMAN");
            seedSquadMember(tid, teamId, applicantId, "BATSMAN", 100);
        }
    }

    private JsonNode submitFullLineup(ApiClient api, UUID tid, UUID matchId, UUID teamId, int version) {
        List<String> ids = eligibleIds(api, tid, matchId, teamId);
        return submit(api, tid, matchId, teamId, ids, version);
    }

    private JsonNode submit(ApiClient api, UUID tid, UUID matchId, UUID teamId, List<String> ids, int version) {
        return api.post("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId,
                "{\"squadMemberIds\":[\"" + String.join("\",\"", ids) + "\"]}", "If-Match", String.valueOf(version))
                .expect(200).json();
    }

    private List<String> eligibleIds(ApiClient api, UUID tid, UUID matchId, UUID teamId) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId + "/eligible-players")
                .expect(200).json();
        List<String> ids = new ArrayList<>();
        eligible.forEach(p -> ids.add(p.get("squadMemberId").asString()));
        return ids;
    }
}
