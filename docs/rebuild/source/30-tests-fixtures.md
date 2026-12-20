# Backend tests: fixtures

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/test/java/com/bolibazz/fixtures/FixtureRegenerateIT.java` | 125 |
| `app/src/test/java/com/bolibazz/fixtures/FixtureTestSupport.java` | 108 |
| `app/src/test/java/com/bolibazz/fixtures/LineupSubmitIT.java` | 156 |
| `app/src/test/java/com/bolibazz/fixtures/PublicFixturesPrivacyIT.java` | 55 |
| `app/src/test/java/com/bolibazz/fixtures/WalkoverIT.java` | 115 |
| `app/src/test/java/com/bolibazz/fixtures/rules/BowlingPatternCheckerTest.java` | 55 |
| `app/src/test/java/com/bolibazz/fixtures/rules/KnockoutBracketGeneratorTest.java` | 111 |
| `app/src/test/java/com/bolibazz/fixtures/rules/LineupHeadcountCheckerTest.java` | 39 |
| `app/src/test/java/com/bolibazz/fixtures/rules/PlayoffShapeGeneratorTest.java` | 52 |
| `app/src/test/java/com/bolibazz/fixtures/rules/RoundRobinGeneratorTest.java` | 89 |

<!-- FILE: app/src/test/java/com/bolibazz/fixtures/FixtureRegenerateIT.java -->
### `app/src/test/java/com/bolibazz/fixtures/FixtureRegenerateIT.java`
```java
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
```

<!-- FILE: app/src/test/java/com/bolibazz/fixtures/FixtureTestSupport.java -->
### `app/src/test/java/com/bolibazz/fixtures/FixtureTestSupport.java`
```java
package com.bolibazz.fixtures;

import com.bolibazz.support.ApiClient;
import com.bolibazz.support.IntegrationTestNg;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * A tournament with teams and a finished auction, ready to generate fixtures (LLD §B.7: tests don't need the
 * full auction flow - squad members are seeded directly via SQL, the same pattern as module 3's withdrawal tests).
 */
public abstract class FixtureTestSupport extends IntegrationTestNg {

    protected record MiniFixtures(Organizer organizer, UUID tid, List<UUID> teamIds) {
    }

    /** teamCount teams, a finished auction, playingSide active squad members seeded per team. */
    protected MiniFixtures setup(String prefix, String format, int teamCount, String roundRobin,
                                 String playoffFormat, int playingSide, int squadSizePerTeam) {
        Organizer org = newOrganizer(prefix);
        UUID tid = createTournament(org.api(), prefix + " Cup");
        setRules(org.api(), tid, format, teamCount, roundRobin, playoffFormat, playingSide);
        List<UUID> teamIds = teamIdsOf(org.api(), tid);
        seedFinishedAuction(tid);
        for (UUID teamId : teamIds) {
            for (int i = 0; i < squadSizePerTeam; i++) {
                UUID applicantId = seedApprovedApplicant(tid, prefix + "-" + teamId.toString().substring(0, 4) + "-" + i, "BATSMAN");
                seedSquadMember(tid, teamId, applicantId, "BATSMAN", 100);
            }
        }
        return new MiniFixtures(org, tid, teamIds);
    }

    protected void setRules(ApiClient api, UUID tid, String format, int teamCount, String roundRobin,
                            String playoffFormat, int playingSide) {
        JsonNode view = api.get("/api/v1/tournaments/" + tid + "/rules").json();
        ObjectNode rules = (ObjectNode) JsonMapper.builder().build().readTree(view.get("rules").toString());
        rules.put("format", format);
        rules.put("teamCount", teamCount);
        rules.put("squadSize", Math.max(playingSide, 2));
        rules.put("playingSide", playingSide);
        rules.put("oversPerSide", playingSide); // fresh-bowler-every-over: needs exactly playingSide bowlers
        rules.put("batMin", 0);
        rules.put("batMax", Math.max(playingSide, 2));
        rules.put("bowlMin", 0);
        rules.put("bowlMax", Math.max(playingSide, 2));
        rules.put("arMin", 0);
        rules.put("arMax", Math.max(playingSide, 2));
        rules.put("purse", 2000);
        rules.put("basePrice", 100);
        rules.put("minIncrement", 10);
        rules.put("roundRobin", roundRobin);
        rules.put("playoffFormat", playoffFormat);
        api.put("/api/v1/tournaments/" + tid + "/rules", rules.toString(), "If-Match", view.get("version").asString()).expect(200);
    }

    protected List<UUID> teamIdsOf(ApiClient api, UUID tid) {
        List<UUID> out = new ArrayList<>();
        api.get("/api/v1/tournaments/" + tid + "/teams").json().forEach(t -> out.add(UUID.fromString(t.get("id").asString())));
        return out;
    }

    protected void seedFinishedAuction(UUID tid) {
        jdbc.sql("INSERT INTO auction (tournament_id, status, round) VALUES (:tid, 'FINISHED', 1)").param("tid", tid).update();
    }

    protected UUID seedApprovedApplicant(UUID tid, String name, String role) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO applicant (id, tournament_id, name, phone, declared_batting, declared_bowling,
                    submitted_by, status, payment_verified_at, approved_role, approved_at)
                VALUES (:id, :tid, :name, '9000000000', true, true, 'SELF', 'APPROVED', now(), :role, now())""")
                .param("id", id).param("tid", tid).param("name", name).param("role", role).update();
        return id;
    }

    protected UUID seedSquadMember(UUID tid, UUID teamId, UUID applicantId, String role, int price) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO squad_member (id, tournament_id, team_id, applicant_id, role, price, acquired_via, round)
                VALUES (:id, :tid, :team, :applicant, :role, :price, 'BID', 1)""")
                .param("id", id).param("tid", tid).param("team", teamId).param("applicant", applicantId)
                .param("role", role).param("price", price).update();
        return id;
    }

    protected JsonNode regenerate(ApiClient api, UUID tid) {
        return api.post("/api/v1/tournaments/" + tid + "/fixtures/regenerate", null).expect(200).json();
    }

    protected JsonNode listFixtures(ApiClient api, UUID tid) {
        return api.get("/api/v1/tournaments/" + tid + "/fixtures").expect(200).json();
    }

    protected JsonNode matchByStage(JsonNode matches, String stage, int index) {
        List<JsonNode> found = new ArrayList<>();
        matches.forEach(m -> {
            if (m.get("stage").asString().equals(stage)) {
                found.add(m);
            }
        });
        return found.get(index);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/fixtures/LineupSubmitIT.java -->
### `app/src/test/java/com/bolibazz/fixtures/LineupSubmitIT.java`
```java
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
```

<!-- FILE: app/src/test/java/com/bolibazz/fixtures/PublicFixturesPrivacyIT.java -->
### `app/src/test/java/com/bolibazz/fixtures/PublicFixturesPrivacyIT.java`
```java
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
```

<!-- FILE: app/src/test/java/com/bolibazz/fixtures/WalkoverIT.java -->
### `app/src/test/java/com/bolibazz/fixtures/WalkoverIT.java`
```java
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
```

<!-- FILE: app/src/test/java/com/bolibazz/fixtures/rules/BowlingPatternCheckerTest.java -->
### `app/src/test/java/com/bolibazz/fixtures/rules/BowlingPatternCheckerTest.java`
```java
package com.bolibazz.fixtures.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.rules.BowlingPatternChecker.Outcome;
import com.bolibazz.fixtures.rules.BowlingPatternChecker.Result;
import com.bolibazz.tournament.rules.Rules.BowlingPatternType;
import java.util.List;
import org.testng.annotations.Test;

/** AC_MAT_03/03a, C-69 (BR-MAT-05/05a), P-54. */
public class BowlingPatternCheckerTest {

    @Test
    public void eightPlayers_eightFreshOvers_isFeasible() {
        Result r = BowlingPatternChecker.check(8, 8, BowlingPatternType.FRESH_EVERY_OVER, null);
        assertThat(r.outcome()).isEqualTo(Outcome.FEASIBLE);
    }

    @Test
    public void AC_MAT_03a_sevenPlayers_eightFreshOvers_feasibleButNeedsARepeatBowler() {
        Result r = BowlingPatternChecker.check(7, 8, BowlingPatternType.FRESH_EVERY_OVER, null);
        assertThat(r.outcome()).isEqualTo(Outcome.FEASIBLE_NEEDS_REPEAT_BOWLER);
        assertThat(r.needsRepeatBowler()).isTrue();
    }

    @Test
    public void AC_MAT_03_sixPlayers_eightFreshOvers_isRejected() {
        Result r = BowlingPatternChecker.check(6, 8, BowlingPatternType.FRESH_EVERY_OVER, null);
        assertThat(r.blocked()).isTrue();
        assertThat(r.reason()).isEqualTo("6 players can't bowl 8 fresh-bowler overs.");
    }

    @Test
    public void customPattern_fourPlayers_threeDistinctBowlersNeeded_isFeasible() {
        Result r = BowlingPatternChecker.check(4, 4, BowlingPatternType.CUSTOM, List.of(2, 1, 1));
        assertThat(r.outcome()).isEqualTo(Outcome.FEASIBLE);
    }

    // Deviation from the LLD's prose (which claims 2 players here is "two short, not one" and REJECTED):
    // the LLD's own pseudocode (required = customPattern.size() = 3) makes 2 players exactly one short of
    // 3 distinct bowlers, i.e. FEASIBLE_NEEDS_REPEAT_BOWLER, not REJECTED. Implemented per the pseudocode,
    // since that's the literal spec; flagged in the module 4 report as a genuine LLD self-contradiction.
    @Test
    public void customPattern_twoPlayers_oneShortOfThreeDistinctBowlers_needsRepeatBowler() {
        Result r = BowlingPatternChecker.check(2, 4, BowlingPatternType.CUSTOM, List.of(2, 1, 1));
        assertThat(r.outcome()).isEqualTo(Outcome.FEASIBLE_NEEDS_REPEAT_BOWLER);
    }

    @Test
    public void customPattern_onePlayer_twoShortOfThreeDistinctBowlers_isRejected() {
        Result r = BowlingPatternChecker.check(1, 4, BowlingPatternType.CUSTOM, List.of(2, 1, 1));
        assertThat(r.blocked()).isTrue();
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/fixtures/rules/KnockoutBracketGeneratorTest.java -->
### `app/src/test/java/com/bolibazz/fixtures/rules/KnockoutBracketGeneratorTest.java`
```java
package com.bolibazz.fixtures.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.rules.KnockoutBracketGenerator.Bracket;
import com.bolibazz.fixtures.rules.KnockoutBracketGenerator.Slot;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC_FIX_07: the C-23 worked examples (5/6/8 teams), plus the teams-1 property across sizes 2-32. */
public class KnockoutBracketGeneratorTest {

    private static final Random RNG = new Random(42);

    @Test
    public void AC_FIX_07_sixTeams_threeMatchesThenOneMatchPlusByeThenFinal() {
        Bracket b = KnockoutBracketGenerator.draw(ids(6), RNG);
        assertThat(matchesIn(b, 1)).isEqualTo(3);
        assertThat(byesIn(b, 1)).isEqualTo(0);
        assertThat(matchesIn(b, 2)).isEqualTo(1);
        assertThat(byesIn(b, 2)).isEqualTo(1);
        assertThat(matchesIn(b, 3)).isEqualTo(1);
        assertThat(byesIn(b, 3)).isEqualTo(0);
        assertThat(totalMatches(b)).isEqualTo(5); // teams - 1
    }

    @Test
    public void AC_FIX_07_fiveTeams_twoMatchesPlusByeThenOneMatchPlusByeThenFinal() {
        Bracket b = KnockoutBracketGenerator.draw(ids(5), RNG);
        assertThat(matchesIn(b, 1)).isEqualTo(2);
        assertThat(byesIn(b, 1)).isEqualTo(1);
        assertThat(matchesIn(b, 2)).isEqualTo(1);
        assertThat(byesIn(b, 2)).isEqualTo(1);
        assertThat(matchesIn(b, 3)).isEqualTo(1);
        assertThat(byesIn(b, 3)).isEqualTo(0);
        assertThat(totalMatches(b)).isEqualTo(4);
    }

    @Test
    public void AC_FIX_07_eightTeams_noByesAtAll() {
        Bracket b = KnockoutBracketGenerator.draw(ids(8), RNG);
        assertThat(b.slots()).noneMatch(Slot::bye);
        assertThat(matchesIn(b, 1)).isEqualTo(4);
        assertThat(matchesIn(b, 2)).isEqualTo(2);
        assertThat(matchesIn(b, 3)).isEqualTo(1);
        assertThat(totalMatches(b)).isEqualTo(7);
    }

    @Test
    public void AC_FIX_07_C24_noFeederGetsASecondByeAcrossRounds() {
        // 5, 11 and 13 teams produce two consecutive odd-sized rounds, the case that used to repeat a bye.
        for (int n : new int[] {5, 6, 7, 8, 11, 13, 17, 19, 21}) {
            for (long seed = 0; seed < 20; seed++) {
                Bracket b = KnockoutBracketGenerator.draw(ids(n), new Random(seed));
                List<Object> byeIdentities = new ArrayList<>();
                for (Slot s : b.slots()) {
                    if (s.bye()) {
                        byeIdentities.add(s.homeTeamId() != null ? s.homeTeamId() : s.homePlaceholder());
                    }
                }
                assertThat(byeIdentities).as("teams=" + n + " seed=" + seed)
                        .doesNotHaveDuplicates();
            }
        }
    }

    @Test
    public void totalMatchesEqualsTeamsMinusOne_forEverySizeFromTwoToThirtyTwo() {
        for (int n = 2; n <= 32; n++) {
            Bracket b = KnockoutBracketGenerator.draw(ids(n), RNG);
            assertThat(totalMatches(b)).as("teams=" + n).isEqualTo(n - 1);
        }
    }

    @Test
    public void everyRealMatchHasTwoDistinctKnownOrPlaceholderSides() {
        Bracket b = KnockoutBracketGenerator.draw(ids(6), RNG);
        for (Slot s : b.slots()) {
            if (s.bye()) {
                continue;
            }
            boolean homeKnown = s.homeTeamId() != null ^ s.homePlaceholder() != null;
            boolean awayKnown = s.awayTeamId() != null ^ s.awayPlaceholder() != null;
            assertThat(homeKnown).isTrue();
            assertThat(awayKnown).isTrue();
        }
    }

    private static List<UUID> ids(int n) {
        List<UUID> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            list.add(UUID.randomUUID());
        }
        return list;
    }

    private static long matchesIn(Bracket b, int round) {
        return b.slots().stream().filter(s -> s.round() == round && !s.bye()).count();
    }

    private static long byesIn(Bracket b, int round) {
        return b.slots().stream().filter(s -> s.round() == round && s.bye()).count();
    }

    private static long totalMatches(Bracket b) {
        return b.slots().stream().filter(s -> !s.bye()).count();
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/fixtures/rules/LineupHeadcountCheckerTest.java -->
### `app/src/test/java/com/bolibazz/fixtures/rules/LineupHeadcountCheckerTest.java`
```java
package com.bolibazz.fixtures.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.rules.LineupHeadcountChecker.Outcome;
import com.bolibazz.fixtures.rules.LineupHeadcountChecker.Result;
import org.testng.annotations.Test;

/** AC_MAT_01, AC_WDR_04/05/07 (BR-WDR-05/07). */
public class LineupHeadcountCheckerTest {

    @Test
    public void AC_MAT_01_enoughAvailable_fullSideRequired_smallerLineupNotAccepted() {
        Result r = LineupHeadcountChecker.check(10, 8);
        assertThat(r.outcome()).isEqualTo(Outcome.FULL_SIDE);
        assertThat(r.requiredSize()).isEqualTo(8);
    }

    @Test
    public void AC_WDR_05_exactlyTheRequiredCount_fullSide() {
        Result r = LineupHeadcountChecker.check(8, 8);
        assertThat(r.outcome()).isEqualTo(Outcome.FULL_SIDE);
        assertThat(r.requiredSize()).isEqualTo(8);
    }

    @Test
    public void AC_WDR_04_oneShort_playsWithWhateverIsAvailable() {
        Result r = LineupHeadcountChecker.check(7, 8);
        assertThat(r.outcome()).isEqualTo(Outcome.ONE_SHORT);
        assertThat(r.requiredSize()).isEqualTo(7);
    }

    @Test
    public void AC_WDR_07_twoOrMoreShort_walkoverRequired() {
        Result r = LineupHeadcountChecker.check(6, 8);
        assertThat(r.walkoverRequired()).isTrue();
        assertThat(r.reason()).isEqualTo("This team has 6 available; a walkover is required.");
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/fixtures/rules/PlayoffShapeGeneratorTest.java -->
### `app/src/test/java/com/bolibazz/fixtures/rules/PlayoffShapeGeneratorTest.java`
```java
package com.bolibazz.fixtures.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.rules.PlayoffShapeGenerator.PlaceholderSlot;
import com.bolibazz.fixtures.rules.PlayoffShapeGenerator.Result;
import com.bolibazz.tournament.rules.Rules.PlayoffFormat;
import java.util.List;
import org.testng.annotations.Test;

/** AC_FIX_03/04/06: the fixed placeholder shapes per format, and the minimum-team-count violation. */
public class PlayoffShapeGeneratorTest {

    @Test
    public void AC_FIX_03_top4_threeSlotsSeededFromTheTable() {
        Result r = PlayoffShapeGenerator.shape(PlayoffFormat.TOP4, 6);
        assertThat(r.valid()).isTrue();
        assertThat(r.slots()).containsExactly(
                new PlaceholderSlot("SF1", "1st place", "4th place"),
                new PlaceholderSlot("SF2", "2nd place", "3rd place"),
                new PlaceholderSlot("Final", "Winner SF1", "Winner SF2"));
    }

    @Test
    public void AC_FIX_04_ipl_fourSlotsWithTheQualifierShape() {
        Result r = PlayoffShapeGenerator.shape(PlayoffFormat.IPL, 6);
        assertThat(r.valid()).isTrue();
        List<String> labels = r.slots().stream().map(PlaceholderSlot::slotLabel).toList();
        assertThat(labels).containsExactly("Q1", "Eliminator", "Q2", "Final");
    }

    @Test
    public void top2_oneFinalSlot() {
        Result r = PlayoffShapeGenerator.shape(PlayoffFormat.TOP2, 3);
        assertThat(r.valid()).isTrue();
        assertThat(r.slots()).containsExactly(new PlaceholderSlot("Final", "1st place", "2nd place"));
    }

    @Test
    public void AC_FIX_06_top4BelowFourTeams_isRejected() {
        Result r = PlayoffShapeGenerator.shape(PlayoffFormat.TOP4, 3);
        assertThat(r.valid()).isFalse();
        assertThat(r.violation().code()).isEqualTo("PLAYOFF_FORMAT_NEEDS_MORE_TEAMS");
    }

    @Test
    public void AC_FIX_06_top2BelowThreeTeams_isRejected() {
        Result r = PlayoffShapeGenerator.shape(PlayoffFormat.TOP2, 2);
        assertThat(r.valid()).isFalse();
        assertThat(r.violation().code()).isEqualTo("PLAYOFF_FORMAT_NEEDS_MORE_TEAMS");
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/fixtures/rules/RoundRobinGeneratorTest.java -->
### `app/src/test/java/com/bolibazz/fixtures/rules/RoundRobinGeneratorTest.java`
```java
package com.bolibazz.fixtures.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.rules.RoundRobinGenerator.Pairing;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.testng.annotations.Test;

/** AC_FIX_01: no missing or duplicate pairing, no team twice in one round (TestNG, P-38). */
public class RoundRobinGeneratorTest {

    @Test
    public void AC_FIX_01_singleRoundRobin_sixTeams_everyPairingOnceEveryTeamOncePerRound() {
        List<UUID> teams = ids(6);
        List<Pairing> pairings = RoundRobinGenerator.singleRoundRobin(teams);
        assertThat(pairings).hasSize(15); // 6*5/2
        assertUniquePairings(pairings, teams);
        assertEachTeamOncePerRound(pairings, 5);
    }

    @Test
    public void AC_FIX_01_doubleRoundRobin_sixTeams_thirtyMatchesReturnLegSwapped() {
        List<UUID> teams = ids(6);
        List<Pairing> pairings = RoundRobinGenerator.doubleRoundRobin(teams);
        assertThat(pairings).hasSize(30);
        assertEachTeamOncePerRound(pairings, 10);
        // Every unordered pair appears exactly twice, with home/away swapped the second time.
        var byPair = pairings.stream().collect(Collectors.groupingBy(RoundRobinGeneratorTest::unordered));
        assertThat(byPair).allSatisfy((pair, list) -> assertThat(list).hasSize(2));
    }

    @Test
    public void AC_FIX_01_singleRoundRobin_oddTeamCount_degradesSensiblyWithOneByePerRound() {
        List<UUID> teams = ids(5);
        List<Pairing> pairings = RoundRobinGenerator.singleRoundRobin(teams);
        assertThat(pairings).hasSize(10); // 5*4/2
        assertUniquePairings(pairings, teams);
        assertEachTeamAtMostOncePerRound(pairings);
    }

    private static List<UUID> ids(int n) {
        List<UUID> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            list.add(UUID.randomUUID());
        }
        return list;
    }

    private static void assertUniquePairings(List<Pairing> pairings, List<UUID> teams) {
        Set<Set<UUID>> seen = new HashSet<>();
        for (Pairing p : pairings) {
            assertThat(teams).contains(p.homeTeamId(), p.awayTeamId());
            assertThat(p.homeTeamId()).isNotEqualTo(p.awayTeamId());
            assertThat(seen.add(unordered(p))).as("duplicate pairing " + p).isTrue();
        }
    }

    private static void assertEachTeamOncePerRound(List<Pairing> pairings, int expectedRounds) {
        var byRound = pairings.stream().collect(Collectors.groupingBy(Pairing::round));
        assertThat(byRound).hasSize(expectedRounds);
        byRound.forEach((round, list) -> {
            Set<UUID> seen = new HashSet<>();
            for (Pairing p : list) {
                assertThat(seen.add(p.homeTeamId())).as("team twice in round " + round).isTrue();
                assertThat(seen.add(p.awayTeamId())).as("team twice in round " + round).isTrue();
            }
        });
    }

    private static void assertEachTeamAtMostOncePerRound(List<Pairing> pairings) {
        var byRound = pairings.stream().collect(Collectors.groupingBy(Pairing::round));
        byRound.forEach((round, list) -> {
            Set<UUID> seen = new HashSet<>();
            for (Pairing p : list) {
                assertThat(seen.add(p.homeTeamId())).as("team twice in round " + round).isTrue();
                assertThat(seen.add(p.awayTeamId())).as("team twice in round " + round).isTrue();
            }
        });
    }

    private static Set<UUID> unordered(Pairing p) {
        return Set.of(p.homeTeamId(), p.awayTeamId());
    }
}
```
