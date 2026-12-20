package com.bolibazz.tournament;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import com.bolibazz.support.IntegrationTest;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Capacity and impact numbers through the real API (AC-SET-01/02/04, C-60, C-63). */
class CapacityIT extends IntegrationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void newTournamentStartsAtSixTeamsOfEightWithPoolOf48() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        JsonNode view = vikas.api().get("/api/v1/tournaments/" + tid + "/rules").expect(200).json();
        JsonNode impact = view.get("impact");
        assertThat(view.get("rules").get("teamCount").asInt()).isEqualTo(6);
        assertThat(view.get("rules").get("squadSize").asInt()).isEqualTo(8);
        assertThat(impact.get("requiredPool").asInt()).isEqualTo(48);
        assertThat(impact.get("leagueMatches").asInt()).isEqualTo(15);
        assertThat(impact.get("totalMatches").asInt()).isEqualTo(18);
        assertThat(impact.get("rolePool").get("batsman").get("min").asInt()).isEqualTo(12);
        assertThat(impact.get("rolePool").get("allRounder").get("max").asInt()).isEqualTo(18);
        assertThat(impact.get("auctionPoints").asLong()).isEqualTo(60_000L);
    }

    @Test
    void AC_SET_01_previewOfEightTeamsShows64And28AndSavesNothing() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        ObjectNode rules = rules(vikas.api(), tid);
        rules.put("teamCount", 8);

        JsonNode preview = vikas.api().post("/api/v1/tournaments/" + tid + "/rules/preview", rules.toString()).expect(200).json();
        assertThat(preview.get("violations")).isEmpty();
        assertThat(preview.get("impact").get("requiredPool").asInt()).isEqualTo(64);
        assertThat(preview.get("impact").get("leagueMatches").asInt()).isEqualTo(28);
        assertThat(preview.get("changes").get("requiredPool").get(0).asInt()).isEqualTo(48);
        assertThat(preview.get("changes").get("requiredPool").get(1).asInt()).isEqualTo(64);
        assertThat(preview.get("changes").get("leagueMatches").get(0).asInt()).isEqualTo(15);
        assertThat(preview.get("changes").get("leagueMatches").get(1).asInt()).isEqualTo(28);

        // Preview saved nothing.
        assertThat(vikas.api().get("/api/v1/tournaments/" + tid + "/rules").json().get("impact").get("requiredPool").asInt())
                .isEqualTo(48);
        assertThat(vikas.api().get("/api/v1/tournaments/" + tid + "/teams").json()).hasSize(6);
    }

    @Test
    void savingEightTeamsAddsTeamRowsAndViewerSeesNewCapacity() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String code = viewerCode(vikas.api(), tid);
        ObjectNode rules = rules(vikas.api(), tid);
        rules.put("teamCount", 8);
        JsonNode saved = save(vikas.api(), tid, rules, 0).expect(200).json();
        assertThat(saved.get("version").asInt()).isEqualTo(1);
        assertThat(saved.get("impact").get("requiredPool").asInt()).isEqualTo(64);

        JsonNode teams = vikas.api().get("/api/v1/tournaments/" + tid + "/teams").json();
        assertThat(teams).hasSize(8);
        assertThat(teams.get(7).get("name").asString()).isEqualTo("Team 8");
        assertThat(teams.get(7).get("shortCode").asString()).isEqualTo("TH");

        JsonNode viewer = anonymous().get("/api/v1/viewer/" + code).expect(200).json();
        assertThat(viewer.get("teamCount").asInt()).isEqualTo(8);
        assertThat(viewer.get("impact").get("requiredPool").asInt()).isEqualTo(64);
        assertThat(viewer.get("impact").get("leagueMatches").asInt()).isEqualTo(28);
        assertThat(viewer.get("teams")).hasSize(8);
    }

    @Test
    void AC_SET_02_roleMaximumsBelowSquadAreBlockedOnSave() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        ObjectNode rules = rules(vikas.api(), tid);
        rules.put("batMin", 1).put("batMax", 2).put("bowlMin", 1).put("bowlMax", 2).put("arMin", 1).put("arMax", 2);

        JsonNode preview = vikas.api().post("/api/v1/tournaments/" + tid + "/rules/preview", rules.toString()).json();
        assertThat(preview.get("violations").get(0).get("message").asString())
                .isEqualTo("Role maximums add up to 6, less than the squad size of 8.");

        ApiClient.Response r = save(vikas.api(), tid, rules, 0);
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.code()).isEqualTo("RULES_INVALID");
        assertThat(r.json().get("detail").asString()).isEqualTo("Role maximums add up to 6, less than the squad size of 8.");
        assertThat(r.json().get("violations").get(0).get("field").asString()).isEqualTo("batMax");
        assertThat(rules(vikas.api(), tid).get("batMax").asInt()).isEqualTo(4); // unchanged
    }

    @Test
    void platformLimitsAreEnforcedAtTheEdges() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        ObjectNode rules = rules(vikas.api(), tid);
        rules.put("format", "LEAGUE").put("teamCount", 33);
        assertThat(save(vikas.api(), tid, rules, 0).status()).isEqualTo(422);
        rules.put("teamCount", 1);
        assertThat(save(vikas.api(), tid, rules, 0).status()).isEqualTo(422);

        // 32 x 25 = 800 is the largest allowed tournament (C-63).
        rules.put("teamCount", 32).put("squadSize", 25).put("batMax", 25).put("bowlMax", 25).put("arMax", 25)
                .put("purse", 100_000);
        JsonNode saved = save(vikas.api(), tid, rules, 0).expect(200).json();
        assertThat(saved.get("impact").get("requiredPool").asInt()).isEqualTo(800);
        assertThat(saved.get("impact").get("leagueMatches").asInt()).isEqualTo(496);
        assertThat(saved.get("warnings").toString()).contains("Big tournament: 32 × 25 = 800 players");
        assertThat(vikas.api().get("/api/v1/tournaments/" + tid + "/teams").json()).hasSize(32);
    }

    @Test
    void loweringTeamCountAsksBeforeRemovingNamedTeams() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        JsonNode team6 = vikas.api().get("/api/v1/tournaments/" + tid + "/teams").json().get(5);
        vikas.api().patch("/api/v1/tournaments/" + tid + "/teams/" + team6.get("id").asString(),
                "{\"name\":\"Royals\",\"shortCode\":\"RYL\"}", "If-Match", "0").expect(200);

        ObjectNode rules = rules(vikas.api(), tid);
        rules.put("teamCount", 4);
        ApiClient.Response r = save(vikas.api(), tid, rules, 0);
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.code()).isEqualTo("TEAM_REMOVAL_NEEDS_CONFIRMATION");
        assertThat(r.json().get("detail").asString()).isEqualTo("Lowering to 4 teams removes Royals. Confirm to continue.");

        vikas.api().put("/api/v1/tournaments/" + tid + "/rules?confirmTeamRemoval=true", rules.toString(), "If-Match", "0")
                .expect(200);
        assertThat(vikas.api().get("/api/v1/tournaments/" + tid + "/teams").json()).hasSize(4);
    }

    @Test
    void staleVersionIsRefused() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        ObjectNode rules = rules(vikas.api(), tid);
        rules.put("teamCount", 7);
        save(vikas.api(), tid, rules, 0).expect(200);
        rules.put("teamCount", 8);
        ApiClient.Response stale = save(vikas.api(), tid, rules, 0); // a second tab still holding version 0
        assertThat(stale.status()).isEqualTo(409);
        assertThat(stale.code()).isEqualTo("STALE_VERSION");
        assertThat(stale.json().get("currentVersion").asInt()).isEqualTo(1);
    }

    @Test
    void AC_SET_04_capacityIsLockedOnceTheAuctionStarts() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        // Module 3 will set this milestone; here the test sets it directly.
        jdbc.sql("UPDATE tournament SET auction_started_at = :t WHERE id = :id")
                .param("t", Timestamp.from(Instant.parse("2026-12-14T13:35:00Z"))).param("id", tid).update();

        ObjectNode rules = rules(vikas.api(), tid);
        rules.put("teamCount", 8);
        ApiClient.Response r = save(vikas.api(), tid, rules, 0);
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.code()).isEqualTo("FIELD_LOCKED");
        assertThat(r.json().get("detail").asString())
                .isEqualTo("Locked because the auction started on 14 Dec 2026 at 19:05.");

        JsonNode view = vikas.api().get("/api/v1/tournaments/" + tid + "/rules").json();
        assertThat(view.get("locks").get("teamCount").get("locked").asBoolean()).isTrue();
        assertThat(view.get("locks").has("oversPerSide")).isFalse(); // match settings lock later, at the first toss

        rules.put("teamCount", 6).put("oversPerSide", 6);
        save(vikas.api(), tid, rules, 0).expect(200);
    }

    @Test
    void missingIfMatchIsRejected() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        ApiClient.Response r = vikas.api().put("/api/v1/tournaments/" + tid + "/rules", rules(vikas.api(), tid).toString());
        assertThat(r.status()).isEqualTo(428);
        assertThat(r.code()).isEqualTo("VERSION_REQUIRED");
    }

    private static ObjectNode rules(ApiClient api, UUID tid) {
        return (ObjectNode) JSON.readTree(api.get("/api/v1/tournaments/" + tid + "/rules").expect(200).json().get("rules").toString());
    }

    private static ApiClient.Response save(ApiClient api, UUID tid, ObjectNode rules, int version) {
        return api.put("/api/v1/tournaments/" + tid + "/rules", rules.toString(), "If-Match", String.valueOf(version));
    }
}
