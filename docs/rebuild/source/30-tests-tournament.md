# Backend tests: tournament

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/test/java/com/bolibazz/tournament/CapacityIT.java` | 194 |
| `app/src/test/java/com/bolibazz/tournament/InvalidViewerCodeIT.java` | 105 |
| `app/src/test/java/com/bolibazz/tournament/LifecycleIT.java` | 136 |
| `app/src/test/java/com/bolibazz/tournament/OwnershipIT.java` | 242 |
| `app/src/test/java/com/bolibazz/tournament/PriceGroupsAndLogosIT.java` | 176 |
| `app/src/test/java/com/bolibazz/tournament/PwaIT.java` | 33 |
| `app/src/test/java/com/bolibazz/tournament/ReuseIT.java` | 150 |
| `app/src/test/java/com/bolibazz/tournament/ScorerLoginIT.java` | 133 |
| `app/src/test/java/com/bolibazz/tournament/ViewerIsolationIT.java` | 113 |
| `app/src/test/java/com/bolibazz/tournament/rules/ImpactCalculatorTest.java` | 70 |
| `app/src/test/java/com/bolibazz/tournament/rules/RulesValidatorTest.java` | 152 |

<!-- FILE: app/src/test/java/com/bolibazz/tournament/CapacityIT.java -->
### `app/src/test/java/com/bolibazz/tournament/CapacityIT.java`
```java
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
```

<!-- FILE: app/src/test/java/com/bolibazz/tournament/InvalidViewerCodeIT.java -->
### `app/src/test/java/com/bolibazz/tournament/InvalidViewerCodeIT.java`
```java
package com.bolibazz.tournament;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import com.bolibazz.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

/** Invalid, replaced and guessed viewer codes (AC-ACC-05, BR-ACC-04). */
class InvalidViewerCodeIT extends IntegrationTest {

    private static final String MESSAGE =
            "That viewer code doesn't work. Check it with the organizer; it may have been changed.";

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = {"ABCDEFGH", "abc", "ABCDEFGHJ", "ABCD0FGH", "ABCDIFGH", "' OR 1=1 --",
            "%00", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"})
    void unknownOrMalformedCodesAllGetTheSameNotFound(String code) {
        ApiClient.Response viaResolve = anonymous().post("/api/v1/viewer/resolve",
                "{\"code\":" + tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(code) + "}");
        assertInvalid(viaResolve);
        ApiClient.Response viaPath = anonymous().get("/api/v1/viewer/" + java.net.URLEncoder.encode(code,
                java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20"));
        assertThat(viaPath.status()).isIn(400, 404);
        if (viaPath.status() == 404 && !viaPath.body().isEmpty() && viaPath.body().startsWith("{")) {
            assertThat(viaPath.code()).isIn("VIEWER_CODE_INVALID", "NOT_FOUND");
        }
    }

    @Test
    void emptyAndMissingCodesAreRejected() {
        assertInvalid(anonymous().post("/api/v1/viewer/resolve", "{\"code\":\"\"}"));
        assertInvalid(anonymous().post("/api/v1/viewer/resolve", "{}"));
    }

    @Test
    void typedVariationsOfAValidCodeAreAccepted() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String code = viewerCode(vikas.api(), tid);
        String typed = " " + code.substring(0, 4).toLowerCase() + "-" + code.substring(4) + " ";
        JsonNode r = anonymous().post("/api/v1/viewer/resolve", "{\"code\":\"" + typed + "\"}").expect(200).json();
        assertThat(r.get("tournamentName").asString()).isEqualTo("Diwali Cup");
    }

    @Test
    void AC_ACC_05_regeneratedViewerCodeStopsTheOldOneImmediately() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String oldCode = viewerCode(vikas.api(), tid);
        anonymous().get("/api/v1/viewer/" + oldCode).expect(200);

        String newCode = vikas.api().post("/api/v1/tournaments/" + tid + "/access/viewer-code/regenerate", null)
                .expect(200).json().get("viewerCode").asString();
        assertThat(newCode).isNotEqualTo(oldCode).matches("[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{8}");

        assertInvalid(anonymous().get("/api/v1/viewer/" + oldCode));
        assertInvalid(anonymous().post("/api/v1/viewer/resolve", "{\"code\":\"" + oldCode + "\"}"));
        assertThat(anonymous().get("/api/v1/viewer/" + newCode).expect(200).json().get("tournamentName").asString())
                .isEqualTo("Diwali Cup");
        Integer audited = jdbc.sql("SELECT count(*) FROM audit_log WHERE tournament_id = :t AND action = 'VIEWER_CODE_REGENERATED'")
                .param("t", tid).query(Integer.class).single();
        assertThat(audited).isEqualTo(1);
    }

    @Test
    void registrationTokenIsNotAViewerCode() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String url = vikas.api().get("/api/v1/tournaments/" + tid + "/access").json().get("registrationUrl").asString();
        String token = url.substring(url.lastIndexOf('/') + 1);
        assertThat(token).hasSize(22);
        assertInvalid(anonymous().get("/api/v1/viewer/" + token));
        assertInvalid(anonymous().post("/api/v1/viewer/resolve", "{\"code\":\"" + token + "\"}"));
        assertInvalid(anonymous().post("/api/v1/viewer/resolve", "{\"code\":\"" + tid + "\"}"));
    }

    @Test
    void repeatedWrongCodesFromOneDeviceAreRateLimited() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String good = viewerCode(vikas.api(), tid);
        int limit = Integer.parseInt(env.getProperty("bolibazz.viewer.max-failures-per-minute"));
        for (int i = 0; i < limit; i++) {
            assertInvalid(anonymous().post("/api/v1/viewer/resolve", "{\"code\":\"ZZZZZZZ" + (i % 8 + 2) + "\"}"));
        }
        ApiClient.Response blocked = anonymous().post("/api/v1/viewer/resolve", "{\"code\":\"ZZZZZZZZ\"}");
        assertThat(blocked.status()).isEqualTo(429);
        assertThat(blocked.code()).isEqualTo("RATE_LIMITED");
        // Spectators on the same Wi-Fi (same address) with the right code keep watching.
        anonymous().get("/api/v1/viewer/" + good).expect(200);
        anonymous().post("/api/v1/viewer/resolve", "{\"code\":\"" + good + "\"}").expect(200);
        assertThat(anonymous().get("/api/v1/viewer/ZZZZZZZZ").status()).isEqualTo(429);
    }

    private static void assertInvalid(ApiClient.Response r) {
        assertThat(r.status()).as(r.body()).isEqualTo(404);
        assertThat(r.code()).isEqualTo("VIEWER_CODE_INVALID");
        assertThat(r.json().get("detail").asString()).isEqualTo(MESSAGE);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/tournament/LifecycleIT.java -->
### `app/src/test/java/com/bolibazz/tournament/LifecycleIT.java`
```java
package com.bolibazz.tournament;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.bolibazz.shared.ApiException;
import com.bolibazz.support.ApiClient;
import com.bolibazz.support.IntegrationTest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;

/** Archive, delete, organizer disable and platform-admin delete (C-51, C-64). */
class LifecycleIT extends IntegrationTest {

    @MockitoBean
    DatabaseBackup backup;

    @Test
    void archivedTournamentIsReadOnlyUntilUnarchived() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID tid = createTournament(api, "Diwali Cup");
        String code = viewerCode(api, tid);
        api.post("/api/v1/tournaments/" + tid + "/archive", null).expect(200);
        assertThat(api.get("/api/v1/tournaments?status=ACTIVE").json()).isEmpty();
        assertThat(api.get("/api/v1/tournaments?status=ARCHIVED").json()).hasSize(1);
        assertThat(api.patch("/api/v1/tournaments/" + tid, "{\"name\":\"New name\"}").code()).isEqualTo("TOURNAMENT_ARCHIVED");
        assertThat(api.post("/api/v1/tournaments/" + tid + "/price-groups", "{\"name\":\"Gold\",\"price\":800}").code())
                .isEqualTo("TOURNAMENT_ARCHIVED");
        assertThat(api.post("/api/v1/tournaments/" + tid + "/access/scorer", null).code()).isEqualTo("TOURNAMENT_ARCHIVED");
        anonymous().get("/api/v1/viewer/" + code).expect(200); // viewers can still look
        api.post("/api/v1/tournaments/" + tid + "/unarchive", null).expect(200);
        api.patch("/api/v1/tournaments/" + tid, "{\"name\":\"New name\"}").expect(200);
    }

    @Test
    void organizerDeleteRemovesEverythingAndFreesTheName() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID tid = createTournament(api, "Diwali Cup");
        String code = viewerCode(api, tid);
        api.post("/api/v1/tournaments/" + tid + "/price-groups", "{\"name\":\"Gold\",\"price\":800}").expect(201);
        api.post("/api/v1/tournaments/" + tid + "/access/scorer", null).expect(201);
        assertThat(newOrganizer("priya").api().send("DELETE", "/api/v1/tournaments/" + tid, null).status()).isEqualTo(404);

        api.send("DELETE", "/api/v1/tournaments/" + tid, null).expect(204);
        assertThat(api.get("/api/v1/tournaments/" + tid).status()).isEqualTo(404);
        assertThat(anonymous().get("/api/v1/viewer/" + code).status()).isEqualTo(404);
        for (String table : new String[] {"tournament_rules", "team", "price_group", "scorer_login", "image"}) {
            assertThat(jdbc.sql("SELECT count(*) FROM " + table + " WHERE tournament_id = :t").param("t", tid)
                    .query(Integer.class).single()).as(table).isZero();
        }
        assertThat(jdbc.sql("SELECT count(*) FROM tournament_tombstone WHERE tournament_id = :t").param("t", tid)
                .query(Integer.class).single()).isEqualTo(1);
        createTournament(api, "Diwali Cup");
    }

    @Test
    void disablingAnOrganizerEndsTheirSessionAndBlocksSignIn() {
        Organizer vikas = newOrganizer("vikas");
        vikas.api().get("/api/v1/tournaments").expect(200);
        admin().post("/api/v1/admin/organizers/" + vikas.id() + "/disable", null).expect(204);
        assertThat(vikas.api().get("/api/v1/tournaments").code()).isEqualTo("SESSION_ENDED");
        String login = "{\"username\":\"" + vikas.username() + "\",\"password\":\"" + vikas.password() + "\"}";
        assertThat(anonymous().post("/api/v1/auth/login", login).code()).isEqualTo("ACCOUNT_DISABLED");
        admin().post("/api/v1/admin/organizers/" + vikas.id() + "/enable", null).expect(204);
        anonymous().post("/api/v1/auth/login", login).expect(200);
    }

    @Test
    void adminSeesAllTournamentsWithoutPrivateData() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String code = viewerCode(vikas.api(), tid);
        String body = admin().get("/api/v1/admin/tournaments?ownerId=" + vikas.id()).expect(200).body();
        assertThat(body).contains("Diwali Cup").contains(vikas.username())
                .doesNotContain(code).doesNotContain("registration").doesNotContain("9876543210");
        assertThat(vikas.api().get("/api/v1/admin/tournaments").status()).isEqualTo(403);
    }

    @Test
    void adminDeleteNeedsTheExactNameAndStopsIfTheBackupFails() throws Exception {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        ApiClient admin = admin();
        assertThat(admin.post("/api/v1/admin/tournaments/" + tid + "/delete", "{\"confirmName\":\"diwali cup\",\"reason\":\"test\"}")
                .code()).isEqualTo("CONFIRM_NAME_MISMATCH");
        when(backup.run()).thenThrow(ApiException.unprocessable("BACKUP_FAILED", "The backup failed, so nothing was deleted."));
        assertThat(admin.post("/api/v1/admin/tournaments/" + tid + "/delete", "{\"confirmName\":\"Diwali Cup\",\"reason\":\"test\"}")
                .code()).isEqualTo("BACKUP_FAILED");
        vikas.api().get("/api/v1/tournaments/" + tid).expect(200);
        // The export made just before the failed backup is removed: no stray copy of the data.
        try (var files = Files.list(Path.of(env.getProperty("bolibazz.export-dir")))) {
            assertThat(files.map(Path::toString)).noneMatch(f -> f.contains(tid.toString()));
        } catch (java.nio.file.NoSuchFileException ignored) {
            // no export folder at all: nothing left behind either
        }
    }

    @Test
    void adminDeleteExportsBacksUpDeletesAndEndsTheScorerSession() throws Exception {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        ReuseIT.rename(vikas.api(), tid, 0, "Kings", "KNG");
        JsonNode cred = vikas.api().post("/api/v1/tournaments/" + tid + "/access/scorer", null).expect(201).json();
        ApiClient scorer = anonymous();
        scorer.post("/api/v1/auth/scorer/login", "{\"username\":\"" + cred.get("username").asString() + "\",\"password\":\""
                + cred.get("temporaryPassword").asString() + "\"}").expect(200);
        when(backup.run()).thenReturn("/backups/test.dump");

        JsonNode result = admin().post("/api/v1/admin/tournaments/" + tid + "/delete",
                "{\"confirmName\":\"Diwali Cup\",\"reason\":\"Duplicate created by mistake\"}").expect(200).json();
        Path export = Path.of(result.get("exportFile").asString());
        String exported = Files.readString(export);
        assertThat(exported).contains("Diwali Cup").contains("Kings").contains(cred.get("username").asString())
                .doesNotContain("password_hash").doesNotContain("$2a$");
        Files.deleteIfExists(export);
        assertThat(result.get("backupFile").asString()).isEqualTo("/backups/test.dump");

        assertThat(vikas.api().get("/api/v1/tournaments/" + tid).status()).isEqualTo(404);
        assertThat(scorer.get("/api/v1/auth/me").code()).isEqualTo("SESSION_ENDED");
        assertThat(jdbc.sql("SELECT reason FROM tournament_tombstone WHERE tournament_id = :t").param("t", tid)
                .query(String.class).single()).isEqualTo("Duplicate created by mistake");
    }

    @Test
    void permanentDeleteIsOffWhenNoBackupCommandIsSet() {
        ApiException e = org.junit.jupiter.api.Assertions.assertThrows(ApiException.class,
                () -> new DatabaseBackup("", "target/backups").run());
        assertThat(e.code()).isEqualTo("BACKUP_NOT_CONFIGURED");
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/tournament/OwnershipIT.java -->
### `app/src/test/java/com/bolibazz/tournament/OwnershipIT.java`
```java
package com.bolibazz.tournament;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import com.bolibazz.support.IntegrationTest;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** BR-ACC-01/02: one owner per tournament; nobody else can read or change it, and its existence isn't revealed. */
class OwnershipIT extends IntegrationTest {

    @Test
    void organizerCreatesTournamentWithDefaultsAndOwnsIt() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient.Response created = vikas.api().post("/api/v1/tournaments", "{\"name\":\"Diwali Cup\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(201);
        UUID tid = UUID.fromString(created.json().get("id").asString());
        assertThat(created.json().get("name").asString()).isEqualTo("Diwali Cup");
        assertThat(created.json().get("stage").asString()).isEqualTo("SETUP");

        JsonNode list = vikas.api().get("/api/v1/tournaments").expect(200).json();
        assertThat(list).hasSize(1);
        assertThat(list.get(0).get("id").asString()).isEqualTo(tid.toString());
        assertThat(list.get(0).get("nextStep").get("label").asString())
                .isEqualTo("Name your teams (6 still called Team 1, Team 2, Team 3 and 3 more)");

        assertThat(vikas.api().get("/api/v1/tournaments/" + tid + "/teams").expect(200).json()).hasSize(6);
        Integer owner = jdbc.sql("SELECT count(*) FROM tournament WHERE id = :t AND owner_id = :o")
                .param("t", tid).param("o", vikas.id()).query(Integer.class).single();
        assertThat(owner).isEqualTo(1);
        Integer audit = jdbc.sql("SELECT count(*) FROM audit_log WHERE tournament_id = :t AND action = 'TOURNAMENT_CREATED'")
                .param("t", tid).query(Integer.class).single();
        assertThat(audit).isEqualTo(1);
    }

    @Test
    void organizerCanOwnSeveralTournamentsAndListsOnlyTheirOwn() {
        Organizer vikas = newOrganizer("vikas");
        Organizer priya = newOrganizer("priya");
        createTournament(vikas.api(), "Diwali Cup");
        createTournament(vikas.api(), "Sunday League");
        createTournament(priya.api(), "Holi Bash");

        assertThat(vikas.api().get("/api/v1/tournaments").expect(200).json())
                .extracting(n -> n.get("name").asString()).containsExactlyInAnyOrder("Diwali Cup", "Sunday League");
        assertThat(priya.api().get("/api/v1/tournaments").expect(200).json())
                .extracting(n -> n.get("name").asString()).containsExactly("Holi Bash");
    }

    @Test
    void anotherOrganizerGets404OnEveryEndpointForSomeoneElsesTournament() {
        Organizer vikas = newOrganizer("vikas");
        Organizer priya = newOrganizer("priya");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String teamId = vikas.api().get("/api/v1/tournaments/" + tid + "/teams").json().get(0).get("id").asString();
        String rules = vikas.api().get("/api/v1/tournaments/" + tid + "/rules").json().get("rules").toString();
        String path = "/api/v1/tournaments/" + tid;

        ApiClient p = priya.api();
        assertNotFound(p.get(path));
        assertNotFound(p.get(path + "/rules"));
        assertNotFound(p.get(path + "/teams"));
        assertNotFound(p.get(path + "/access"));
        assertNotFound(p.get(path + "/progress"));
        assertNotFound(p.post(path + "/rules/preview", rules));
        assertNotFound(p.put(path + "/rules", rules, "If-Match", "0"));
        assertNotFound(p.patch(path, "{\"name\":\"Stolen Cup\"}"));
        assertNotFound(p.patch(path + "/teams/" + teamId, "{\"name\":\"Kings\",\"shortCode\":\"KNG\"}", "If-Match", "0"));
        assertNotFound(p.post(path + "/access/viewer-code/regenerate", null));

        // Nothing changed for the owner.
        JsonNode t = vikas.api().get(path).expect(200).json();
        assertThat(t.get("name").asString()).isEqualTo("Diwali Cup");
        assertThat(vikas.api().get(path + "/teams").json().get(0).get("name").asString()).isEqualTo("Team 1");
    }

    @Test
    void ownTournamentIdWithSomeoneElsesTeamIdIsNotFound() {
        Organizer vikas = newOrganizer("vikas");
        Organizer priya = newOrganizer("priya");
        UUID diwali = createTournament(vikas.api(), "Diwali Cup");
        UUID holi = createTournament(priya.api(), "Holi Bash");
        String vikasTeam = vikas.api().get("/api/v1/tournaments/" + diwali + "/teams").json().get(0).get("id").asString();

        ApiClient.Response r = priya.api().patch("/api/v1/tournaments/" + holi + "/teams/" + vikasTeam,
                "{\"name\":\"Kings\",\"shortCode\":\"KNG\"}", "If-Match", "0");
        assertThat(r.status()).isEqualTo(404);
        assertThat(r.code()).isEqualTo("TEAM_NOT_FOUND");
    }

    @Test
    void unknownAndMalformedTournamentIdsAreNotFound() {
        Organizer vikas = newOrganizer("vikas");
        assertNotFound(vikas.api().get("/api/v1/tournaments/" + UUID.randomUUID()));
        assertThat(vikas.api().get("/api/v1/tournaments/not-a-uuid").status()).isEqualTo(404);
    }

    @Test
    void signedOutRequestsAreRefused() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        ApiClient anon = anonymous();
        assertThat(anon.get("/api/v1/tournaments").status()).isEqualTo(401);
        assertThat(anon.get("/api/v1/tournaments/" + tid + "/access").status()).isEqualTo(401);
        assertThat(anon.post("/api/v1/tournaments", "{\"name\":\"Sneaky Cup\"}", "Idempotency-Key",
                UUID.randomUUID().toString()).status()).isEqualTo(401);
    }

    @Test
    void writesWithoutCsrfTokenAreRefused() {
        Organizer vikas = newOrganizer("vikas");
        vikas.api().withoutCsrf();
        ApiClient.Response r = vikas.api().post("/api/v1/tournaments", "{\"name\":\"Diwali Cup\"}",
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(r.status()).isEqualTo(403);
        assertThat(r.code()).isEqualTo("CSRF_INVALID");
    }

    @Test
    void sameIdempotencyKeyCreatesOneTournamentEvenWhenSentInParallel() throws Exception {
        Organizer vikas = newOrganizer("vikas");
        String key = UUID.randomUUID().toString();
        vikas.api().get("/api/v1/auth/me");
        CompletableFuture<ApiClient.Response> a = CompletableFuture.supplyAsync(() ->
                vikas.api().post("/api/v1/tournaments", "{\"name\":\"Diwali Cup\"}", "Idempotency-Key", key));
        CompletableFuture<ApiClient.Response> b = CompletableFuture.supplyAsync(() ->
                vikas.api().post("/api/v1/tournaments", "{\"name\":\"Diwali Cup\"}", "Idempotency-Key", key));
        ApiClient.Response ra = a.get().expect(201);
        ApiClient.Response rb = b.get().expect(201);
        assertThat(ra.json().get("id").asString()).isEqualTo(rb.json().get("id").asString());
        assertThat(vikas.api().get("/api/v1/tournaments").json()).hasSize(1);

        ApiClient.Response different = vikas.api().post("/api/v1/tournaments", "{\"name\":\"Other Cup\"}",
                "Idempotency-Key", key);
        assertThat(different.status()).isEqualTo(422);
        assertThat(different.code()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
    }

    @Test
    void createWithoutIdempotencyKeyIsRejected() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient.Response r = vikas.api().post("/api/v1/tournaments", "{\"name\":\"Diwali Cup\"}");
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.code()).isEqualTo("IDEMPOTENCY_KEY_REQUIRED");
    }

    @Test
    void tournamentNamesAreUniquePerOwnerOnly() {
        Organizer vikas = newOrganizer("vikas");
        Organizer priya = newOrganizer("priya");
        createTournament(vikas.api(), "Diwali Cup");
        ApiClient.Response dup = vikas.api().post("/api/v1/tournaments", "{\"name\":\"  diwali   CUP \"}",
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(dup.status()).isEqualTo(422);
        assertThat(dup.json().get("detail").asString()).isEqualTo("You already have a tournament called diwali CUP.");
        createTournament(priya.api(), "Diwali Cup"); // another organizer may use the same name
    }

    @Test
    void organizersCannotUseAdminEndpoints() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient.Response r = vikas.api().post("/api/v1/admin/organizers", "{\"username\":\"sneaky\",\"displayName\":\"S\"}");
        assertThat(r.status()).isEqualTo(403);
        assertThat(vikas.api().get("/api/v1/admin/organizers").status()).isEqualTo(403);
    }

    @Test
    void temporaryPasswordMustBeChangedBeforeAnythingElse() {
        String username = "temp-" + UUID.randomUUID().toString().substring(0, 8);
        String temp = admin().post("/api/v1/admin/organizers", "{\"username\":\"" + username + "\",\"displayName\":\"Temp\"}")
                .expect(201).json().get("temporaryPassword").asString();
        ApiClient c = anonymous();
        assertThat(c.post("/api/v1/auth/login", "{\"username\":\"" + username + "\",\"password\":\"" + temp + "\"}")
                .expect(200).json().get("mustChangePassword").asBoolean()).isTrue();
        ApiClient.Response blocked = c.get("/api/v1/tournaments");
        assertThat(blocked.status()).isEqualTo(403);
        assertThat(blocked.code()).isEqualTo("PASSWORD_CHANGE_REQUIRED");
    }

    @Test
    void fiveWrongPasswordsLockTheAccount() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient c = anonymous();
        for (int i = 0; i < 4; i++) {
            assertThat(c.post("/api/v1/auth/login", "{\"username\":\"" + vikas.username() + "\",\"password\":\"wrong-password\"}")
                    .code()).isEqualTo("BAD_CREDENTIALS");
        }
        ApiClient.Response fifth = c.post("/api/v1/auth/login",
                "{\"username\":\"" + vikas.username() + "\",\"password\":\"wrong-password\"}");
        assertThat(fifth.status()).isEqualTo(423);
        assertThat(fifth.json().get("detail").asString()).startsWith("Too many wrong passwords from this device. Try again at ");
        // Even the right password is refused while locked.
        assertThat(c.post("/api/v1/auth/login", "{\"username\":\"" + vikas.username() + "\",\"password\":\""
                + vikas.password() + "\"}").status()).isEqualTo(423);
    }

    @Test
    void unknownUserAndWrongPasswordGetTheSameAnswer() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient.Response unknown = anonymous().post("/api/v1/auth/login", "{\"username\":\"nobody-here\",\"password\":\"whatever-123\"}");
        ApiClient.Response wrong = anonymous().post("/api/v1/auth/login",
                "{\"username\":\"" + vikas.username() + "\",\"password\":\"whatever-123\"}");
        assertThat(unknown.status()).isEqualTo(401).isEqualTo(wrong.status());
        assertThat(unknown.json().get("detail")).isEqualTo(wrong.json().get("detail"));
    }

    @Test
    void passwordResetEndsTheOldSession() {
        Organizer vikas = newOrganizer("vikas");
        vikas.api().get("/api/v1/tournaments").expect(200);
        admin().post("/api/v1/admin/organizers/" + vikas.id() + "/reset-password", null).expect(200);
        ApiClient.Response r = vikas.api().get("/api/v1/tournaments");
        assertThat(r.status()).isEqualTo(401);
        assertThat(r.code()).isEqualTo("SESSION_ENDED");
    }

    @Test
    void privateOrganizerPhoneIsNeverInTournamentResponses() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        for (String p : new String[] {"", "/rules", "/teams", "/access", "/progress"}) {
            assertThat(vikas.api().get("/api/v1/tournaments/" + tid + p).body()).doesNotContain("9876543210");
        }
    }

    @Test
    void sessionsAreStoredInPostgresAndLastAFullMatchDay() {
        Organizer vikas = newOrganizer("vikas");
        Integer seconds = jdbc.sql("SELECT max(max_inactive_interval) FROM spring_session WHERE principal_name = :u")
                .param("u", vikas.username()).query(Integer.class).single();
        assertThat(seconds).isEqualTo(12 * 60 * 60);
    }

    private static void assertNotFound(ApiClient.Response r) {
        assertThat(r.status()).as(r.body()).isEqualTo(404);
        assertThat(r.code()).isEqualTo("TOURNAMENT_NOT_FOUND");
        assertThat(r.json().get("detail").asString()).isEqualTo("Tournament not found.");
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/tournament/PriceGroupsAndLogosIT.java -->
### `app/src/test/java/com/bolibazz/tournament/PriceGroupsAndLogosIT.java`
```java
package com.bolibazz.tournament;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import com.bolibazz.support.IntegrationTest;
import java.io.ByteArrayInputStream;
import java.awt.image.BufferedImage;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class PriceGroupsAndLogosIT extends IntegrationTest {

    @Test
    void priceGroupsCanBeAddedEditedAndDeleted() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID tid = createTournament(api, "Diwali Cup");
        String base = "/api/v1/tournaments/" + tid + "/price-groups";
        JsonNode g = api.post(base, "{\"name\":\"Platinum\",\"price\":1000}").expect(201).json();
        assertThat(api.post(base, "{\"name\":\"platinum\",\"price\":900}").code()).isEqualTo("PRICE_GROUP_NAME_TAKEN");
        assertThat(api.post(base, "{\"name\":\"Gold\",\"price\":0}").code()).isEqualTo("MUST_BE_POSITIVE");
        api.patch(base + "/" + g.get("id").asString(), "{\"name\":\"Platinum\",\"price\":1200}", "If-Match", "0").expect(200);
        assertThat(api.patch(base + "/" + g.get("id").asString(), "{\"name\":\"Platinum\",\"price\":1300}", "If-Match", "0")
                .status()).isEqualTo(409);
        api.send("DELETE", base + "/" + g.get("id").asString(), null).expect(204);
        assertThat(api.get(base).json()).isEmpty();
    }

    @Test
    void expensiveGroupWarnsAndCheapGroupLowersTheMinimumPurse() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID tid = createTournament(api, "Diwali Cup");
        api.post("/api/v1/tournaments/" + tid + "/price-groups", "{\"name\":\"Platinum\",\"price\":2000}").expect(201);
        assertThat(api.get("/api/v1/tournaments/" + tid + "/rules").json().get("warnings").toString())
                .contains("If a team buys only Platinum players at 2,000, it can't fill its squad.");

        // Purse 3,500 is below 8 x 500, but a Bronze group at 400 makes 8 x 400 = 3,200 possible.
        api.post("/api/v1/tournaments/" + tid + "/price-groups", "{\"name\":\"Bronze\",\"price\":400}").expect(201);
        JsonNode view = api.get("/api/v1/tournaments/" + tid + "/rules").json();
        ObjectNode rules = (ObjectNode) JsonMapper.builder().build().readTree(view.get("rules").toString());
        rules.put("purse", 3500);
        api.put("/api/v1/tournaments/" + tid + "/rules", rules.toString(), "If-Match", view.get("version").asString()).expect(200);
        // Removing Bronze now would leave a purse that can't fill a squad: refused with the reason.
        String bronze = api.get("/api/v1/tournaments/" + tid + "/price-groups").json().get(1).get("id").asString();
        ApiClient.Response r = api.send("DELETE", "/api/v1/tournaments/" + tid + "/price-groups/" + bronze, null);
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.json().get("detail").asString())
                .isEqualTo("Each team needs at least 8 × 500 = 4,000 points to fill its squad, but the purse is 3,500.");
    }

    @Test
    void priceGroupsLockWhenTheAuctionStartsAndAreIsolated() {
        Organizer vikas = newOrganizer("vikas");
        Organizer priya = newOrganizer("priya");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        assertThat(priya.api().get("/api/v1/tournaments/" + tid + "/price-groups").status()).isEqualTo(404);
        assertThat(priya.api().post("/api/v1/tournaments/" + tid + "/price-groups", "{\"name\":\"X\",\"price\":100}").status())
                .isEqualTo(404);
        jdbc.sql("UPDATE tournament SET auction_started_at = :t WHERE id = :id")
                .param("t", Timestamp.from(Instant.parse("2026-12-14T13:35:00Z"))).param("id", tid).update();
        ApiClient.Response r = vikas.api().post("/api/v1/tournaments/" + tid + "/price-groups", "{\"name\":\"Gold\",\"price\":800}");
        assertThat(r.code()).isEqualTo("FIELD_LOCKED");
        assertThat(r.json().get("detail").asString()).isEqualTo("Locked because the auction started on 14 Dec 2026 at 19:05.");
    }

    @Test
    void pngAndWebpLogosAreCroppedToSquarePngWithoutMetadata() throws Exception {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID tid = createTournament(api, "Diwali Cup");
        JsonNode teams = api.get("/api/v1/tournaments/" + tid + "/teams").json();
        String path = "/api/v1/tournaments/" + tid + "/teams/" + teams.get(0).get("id").asString() + "/logo";

        JsonNode team = api.upload("PUT", path, "kings.png", png(800, 400)).expect(200).json();
        byte[] stored = api.getBytes(team.get("logoUrl").asString());
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(stored));
        assertThat(img.getWidth()).isEqualTo(256);
        assertThat(img.getHeight()).isEqualTo(256);

        byte[] webp = getClass().getResourceAsStream("/images/logo.webp").readAllBytes();
        String path2 = "/api/v1/tournaments/" + tid + "/teams/" + teams.get(1).get("id").asString() + "/logo";
        api.upload("PUT", path2, "royals.webp", webp).expect(200);

        // Replacing a logo leaves no orphan image behind; removing clears it.
        api.upload("PUT", path, "kings2.png", png(300, 300)).expect(200);
        Integer images = jdbc.sql("SELECT count(*) FROM image WHERE tournament_id = :t").param("t", tid).query(Integer.class).single();
        assertThat(images).isEqualTo(2);
        assertThat(api.send("DELETE", path, null).expect(200).json().get("logoUrl").isNull()).isTrue();
    }

    @Test
    void badUploadsAreRefusedWithAReason() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID tid = createTournament(api, "Diwali Cup");
        String path = "/api/v1/tournaments/" + tid + "/teams/"
                + api.get("/api/v1/tournaments/" + tid + "/teams").json().get(0).get("id").asString() + "/logo";
        assertThat(api.upload("PUT", path, "evil.png", "<script>alert(1)</script>".getBytes()).code()).isEqualTo("LOGO_WRONG_TYPE");
        assertThat(api.upload("PUT", path, "huge.png", png(8001, 10)).code()).isEqualTo("LOGO_DIMENSIONS");
        byte[] broken = png(50, 50);
        java.util.Arrays.fill(broken, 33, broken.length, (byte) 7);
        assertThat(api.upload("PUT", path, "broken.png", broken).code()).isEqualTo("LOGO_UNREADABLE");
    }

    @Test
    void uploadsOverTheLimitGetAClearMessage() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID tid = createTournament(api, "Diwali Cup");
        String path = "/api/v1/tournaments/" + tid + "/teams/"
                + api.get("/api/v1/tournaments/" + tid + "/teams").json().get(0).get("id").asString() + "/logo";
        byte[] sevenMb = new byte[7 * 1024 * 1024];
        sevenMb[0] = (byte) 0x89; // looks like a PNG
        ApiClient.Response r = api.upload("PUT", path, "phone-photo.png", sevenMb);
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.code()).isEqualTo("LOGO_TOO_BIG");
    }

    @Test
    void phonePhotosAreTurnedTheRightWayUp() throws Exception {
        // Stored landscape (red left, blue right) with EXIF orientation 6: on screen it is portrait, red on top.
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID tid = createTournament(api, "Diwali Cup");
        String path = "/api/v1/tournaments/" + tid + "/teams/"
                + api.get("/api/v1/tournaments/" + tid + "/teams").json().get(0).get("id").asString() + "/logo";
        byte[] jpeg = getClass().getResourceAsStream("/images/rotated-phone.jpg").readAllBytes();
        String url = api.upload("PUT", path, "phone.jpg", jpeg).expect(200).json().get("logoUrl").asString();
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(api.getBytes(url)));
        int top = img.getRGB(128, 10);
        int bottom = img.getRGB(128, 245);
        assertThat((top >> 16) & 0xFF).as("top is red").isGreaterThan(200);
        assertThat(bottom & 0xFF).as("bottom is blue").isGreaterThan(200);
    }

    @Test
    void loweringTeamCountAsksBeforeDroppingATeamWithALogo() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID tid = createTournament(api, "Diwali Cup");
        String team6 = api.get("/api/v1/tournaments/" + tid + "/teams").json().get(5).get("id").asString();
        api.upload("PUT", "/api/v1/tournaments/" + tid + "/teams/" + team6 + "/logo", "t6.png", png(64, 64)).expect(200);
        JsonNode view = api.get("/api/v1/tournaments/" + tid + "/rules").json();
        ObjectNode rules = (ObjectNode) JsonMapper.builder().build().readTree(view.get("rules").toString());
        rules.put("teamCount", 5);
        ApiClient.Response r = api.put("/api/v1/tournaments/" + tid + "/rules", rules.toString(), "If-Match", "0");
        assertThat(r.code()).isEqualTo("TEAM_REMOVAL_NEEDS_CONFIRMATION");
        assertThat(r.json().get("detail").asString())
                .isEqualTo("Lowering to 5 teams removes Team 6 (with its logo). Confirm to continue.");
        api.put("/api/v1/tournaments/" + tid + "/rules?confirmTeamRemoval=true", rules.toString(), "If-Match", "0").expect(200);
        assertThat(jdbc.sql("SELECT count(*) FROM image WHERE tournament_id = :t").param("t", tid).query(Integer.class).single())
                .isZero();
    }

    @Test
    void viewersSeeLogosByCodeOnly() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID tid = createTournament(api, "Diwali Cup");
        String teamId = api.get("/api/v1/tournaments/" + tid + "/teams").json().get(0).get("id").asString();
        api.upload("PUT", "/api/v1/tournaments/" + tid + "/teams/" + teamId + "/logo", "k.png", png(100, 100)).expect(200);
        String code = viewerCode(api, tid);
        String logoUrl = anonymous().get("/api/v1/viewer/" + code).json().get("teams").get(0).get("logoUrl").asString();
        assertThat(anonymous().getBytes(logoUrl)).startsWith((byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G');
        assertThat(anonymous().get("/api/v1/tournaments/" + tid + "/teams/" + teamId + "/logo").status()).isEqualTo(401);
        assertThat(anonymous().get("/api/v1/viewer/" + code + "/teams/2/logo").status()).isEqualTo(404);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/tournament/PwaIT.java -->
### `app/src/test/java/com/bolibazz/tournament/PwaIT.java`
```java
package com.bolibazz.tournament;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.IntegrationTest;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;

/** The installable-app files are served as files, not swallowed by the screens' client-side routes. */
class PwaIT extends IntegrationTest {

    @Test
    void manifestServiceWorkerAndIconsAreServedWithTheirOwnTypes() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(getClass().getResource("/static/index.html") != null,
                "screens not built (-Dskip.web=true)");
        assertThat(contentType("/manifest.json")).startsWith("application/json");
        assertThat(contentType("/sw.js")).contains("javascript");
        assertThat(contentType("/icons/icon-192.png")).isEqualTo("image/png");
        assertThat(contentType("/icons/maskable-512.png")).isEqualTo("image/png");
        assertThat(contentType("/t/some-id/setup")).startsWith("text/html"); // client-side route -> app shell
    }

    private String contentType(String path) throws Exception {
        HttpResponse<Void> r = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + env.getProperty("local.server.port") + path)).build(),
                HttpResponse.BodyHandlers.discarding());
        assertThat(r.statusCode()).as(path).isEqualTo(200);
        return r.headers().firstValue("Content-Type").orElse("");
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/tournament/ReuseIT.java -->
### `app/src/test/java/com/bolibazz/tournament/ReuseIT.java`
```java
package com.bolibazz.tournament;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import com.bolibazz.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Copy from an earlier tournament and named templates (C-59, BR-SET-10, AC-SET-03). */
class ReuseIT extends IntegrationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void AC_SET_03_copyBringsRulesNotCredentials() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID diwali = createTournament(api, "Diwali Cup");
        setOvers(api, diwali, 6);
        api.post("/api/v1/tournaments/" + diwali + "/price-groups", "{\"name\":\"Platinum\",\"price\":1000}").expect(201);
        rename(api, diwali, 0, "Kings", "KNG");
        api.post("/api/v1/tournaments/" + diwali + "/access/scorer", null).expect(201);
        JsonNode diwaliAccess = api.get("/api/v1/tournaments/" + diwali + "/access").json();

        UUID sunday = create(api, "Sunday League", "{\"type\":\"TOURNAMENT\",\"id\":\"" + diwali + "\"}", false);
        assertThat(api.get("/api/v1/tournaments/" + sunday + "/rules").json().get("rules").get("oversPerSide").asInt()).isEqualTo(6);
        assertThat(api.get("/api/v1/tournaments/" + sunday + "/price-groups").json().get(0).get("name").asString()).isEqualTo("Platinum");
        assertThat(api.get("/api/v1/tournaments/" + sunday + "/teams").json().get(0).get("name").asString()).isEqualTo("Team 1");

        JsonNode access = api.get("/api/v1/tournaments/" + sunday + "/access").json();
        assertThat(access.get("viewerCode").asString()).isNotEqualTo(diwaliAccess.get("viewerCode").asString());
        assertThat(access.get("registrationUrl").asString()).isNotEqualTo(diwaliAccess.get("registrationUrl").asString());
        assertThat(access.get("scorer").isNull()).isTrue();
        Integer copiedFrom = jdbc.sql("SELECT count(*) FROM tournament WHERE id = :s AND copied_from_id = :d")
                .param("s", sunday).param("d", diwali).query(Integer.class).single();
        assertThat(copiedFrom).isEqualTo(1);
    }

    @Test
    void copyWithTeamsBringsNamesCodesAndLogos() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID diwali = createTournament(api, "Diwali Cup");
        JsonNode team = rename(api, diwali, 0, "Kings", "KNG");
        api.upload("PUT", "/api/v1/tournaments/" + diwali + "/teams/" + team.get("id").asString() + "/logo", "k.png", png(400, 300))
                .expect(200);

        UUID sunday = create(api, "Sunday League", "{\"type\":\"TOURNAMENT\",\"id\":\"" + diwali + "\"}", true);
        JsonNode copied = api.get("/api/v1/tournaments/" + sunday + "/teams").json().get(0);
        assertThat(copied.get("name").asString()).isEqualTo("Kings");
        assertThat(copied.get("shortCode").asString()).isEqualTo("KNG");
        assertThat(copied.get("logoUrl").asString()).startsWith("/api/v1/tournaments/" + sunday + "/");
        assertThat(api.get(copied.get("logoUrl").asString()).status()).isEqualTo(200);
    }

    @Test
    void cannotCopyAnotherOrganizersTournament() {
        Organizer vikas = newOrganizer("vikas");
        Organizer priya = newOrganizer("priya");
        UUID diwali = createTournament(vikas.api(), "Diwali Cup");
        ApiClient.Response r = priya.api().post("/api/v1/tournaments",
                "{\"name\":\"Copy Cat\",\"source\":{\"type\":\"TOURNAMENT\",\"id\":\"" + diwali + "\"}}",
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(r.status()).isEqualTo(404);
        assertThat(r.code()).isEqualTo("TOURNAMENT_NOT_FOUND");
    }

    @Test
    void templateSavesListsCreatesAndSurvivesDeletion() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID diwali = createTournament(api, "Diwali Cup");
        setOvers(api, diwali, 7);
        rename(api, diwali, 0, "Kings", "KNG");
        JsonNode template = api.post("/api/v1/tournaments/" + diwali + "/save-as-template",
                "{\"name\":\"Club standard\",\"includeTeams\":true}").expect(201).json();
        String tplId = template.get("id").asString();
        assertThat(template.get("summary").asString()).isEqualTo("6 × 8 · 7 overs · purse 10,000");
        assertThat(template.get("includesTeams").asBoolean()).isTrue();
        assertThat(api.get("/api/v1/templates").json()).hasSize(1);

        UUID holi = create(api, "Holi Bash", "{\"type\":\"TEMPLATE\",\"id\":\"" + tplId + "\"}", true);
        assertThat(api.get("/api/v1/tournaments/" + holi + "/rules").json().get("rules").get("oversPerSide").asInt()).isEqualTo(7);
        assertThat(api.get("/api/v1/tournaments/" + holi + "/teams").json().get(0).get("name").asString()).isEqualTo("Kings");

        api.patch("/api/v1/templates/" + tplId, "{\"name\":\"Club rules\"}").expect(200);
        api.send("DELETE", "/api/v1/templates/" + tplId, null).expect(204);
        assertThat(api.get("/api/v1/templates").json()).isEmpty();
        assertThat(api.get("/api/v1/tournaments/" + holi + "/rules").status()).isEqualTo(200);
        // Templates belong to the organizer: deleting the source tournament keeps others intact.
        api.send("DELETE", "/api/v1/tournaments/" + diwali, null).expect(204);
        assertThat(api.get("/api/v1/tournaments/" + holi).status()).isEqualTo(200);
    }

    @Test
    void templatesArePrivateToTheirOwner() {
        Organizer vikas = newOrganizer("vikas");
        Organizer priya = newOrganizer("priya");
        UUID diwali = createTournament(vikas.api(), "Diwali Cup");
        String tplId = vikas.api().post("/api/v1/tournaments/" + diwali + "/save-as-template", "{\"name\":\"Mine\"}")
                .expect(201).json().get("id").asString();
        assertThat(priya.api().get("/api/v1/templates").json()).isEmpty();
        assertThat(priya.api().get("/api/v1/templates/" + tplId).code()).isEqualTo("TEMPLATE_NOT_FOUND");
        assertThat(priya.api().send("DELETE", "/api/v1/templates/" + tplId, null).status()).isEqualTo(404);
        assertThat(priya.api().post("/api/v1/tournaments", "{\"name\":\"Copy Cat\",\"source\":{\"type\":\"TEMPLATE\",\"id\":\""
                + tplId + "\"}}", "Idempotency-Key", UUID.randomUUID().toString()).status()).isEqualTo(404);
    }

    @Test
    void templateThatNoLongerFitsTheRulesCannotCreateATournament() {
        Organizer vikas = newOrganizer("vikas");
        UUID diwali = createTournament(vikas.api(), "Diwali Cup");
        String tplId = vikas.api().post("/api/v1/tournaments/" + diwali + "/save-as-template", "{\"name\":\"Old one\"}")
                .expect(201).json().get("id").asString();
        // Simulate a template saved under older, wider limits.
        jdbc.sql("UPDATE settings_template SET rules = jsonb_set(rules, '{rules,teamCount}', '40') WHERE id = :id")
                .param("id", UUID.fromString(tplId)).update();
        ApiClient.Response r = vikas.api().post("/api/v1/tournaments",
                "{\"name\":\"Big Bash\",\"source\":{\"type\":\"TEMPLATE\",\"id\":\"" + tplId + "\"}}",
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.json().get("detail").asString())
                .isEqualTo("These settings don't fit the current rules: Choose between 2 and 32 teams.");
        assertThat(vikas.api().get("/api/v1/tournaments").json()).hasSize(1);
    }

    private UUID create(ApiClient api, String name, String source, boolean includeTeams) {
        return UUID.fromString(api.post("/api/v1/tournaments", "{\"name\":\"" + name + "\",\"source\":" + source
                        + ",\"includeTeams\":" + includeTeams + "}", "Idempotency-Key", UUID.randomUUID().toString())
                .expect(201).json().get("id").asString());
    }

    static void setOvers(ApiClient api, UUID tid, int overs) {
        JsonNode view = api.get("/api/v1/tournaments/" + tid + "/rules").json();
        ObjectNode rules = (ObjectNode) JSON.readTree(view.get("rules").toString());
        rules.put("oversPerSide", overs);
        api.put("/api/v1/tournaments/" + tid + "/rules", rules.toString(), "If-Match", view.get("version").asString()).expect(200);
    }

    static JsonNode rename(ApiClient api, UUID tid, int index, String name, String code) {
        JsonNode team = api.get("/api/v1/tournaments/" + tid + "/teams").json().get(index);
        return api.patch("/api/v1/tournaments/" + tid + "/teams/" + team.get("id").asString(),
                "{\"name\":\"" + name + "\",\"shortCode\":\"" + code + "\"}", "If-Match", team.get("version").asString())
                .expect(200).json();
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/tournament/ScorerLoginIT.java -->
### `app/src/test/java/com/bolibazz/tournament/ScorerLoginIT.java`
```java
package com.bolibazz.tournament;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import com.bolibazz.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** One scorer login per tournament (BR-ACC-03, BR-ACC-06, AC-ACC-10). */
class ScorerLoginIT extends IntegrationTest {

    private record Scorer(ApiClient api, String username, String password) {
    }

    private Scorer scorerFor(ApiClient organizer, UUID tid) {
        JsonNode created = organizer.post("/api/v1/tournaments/" + tid + "/access/scorer", null).expect(201).json();
        String username = created.get("username").asString();
        String temp = created.get("temporaryPassword").asString();
        ApiClient c = anonymous();
        JsonNode login = c.post("/api/v1/auth/scorer/login", "{\"username\":\"" + username + "\",\"password\":\"" + temp + "\"}")
                .expect(200).json();
        assertThat(login.get("mustChangePassword").asBoolean()).isTrue();
        assertThat(c.get("/api/v1/scorer/me").code()).isEqualTo("PASSWORD_CHANGE_REQUIRED");
        String password = "scorer-" + UUID.randomUUID();
        c.post("/api/v1/auth/change-password", "{\"currentPassword\":\"" + temp + "\",\"newPassword\":\"" + password + "\"}")
                .expect(204);
        return new Scorer(c, username, password);
    }

    @Test
    void organizerCreatesScorerWhoSignsInToThatTournamentOnly() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        Scorer s = scorerFor(vikas.api(), tid);
        assertThat(s.username()).startsWith("diwalicup-scorer");

        JsonNode me = s.api().get("/api/v1/scorer/me").expect(200).json();
        assertThat(me.get("tournamentId").asString()).isEqualTo(tid.toString());
        assertThat(me.get("tournamentName").asString()).isEqualTo("Diwali Cup");
        assertThat(me.get("viewerCode").asString()).isNotBlank();
        assertThat(s.api().get("/api/v1/scorer/fixtures").expect(200).json().isArray()).isTrue();
        assertThat(s.api().get("/api/v1/auth/me").json().get("roles").get(0).asString()).isEqualTo("SCORER");

        JsonNode access = vikas.api().get("/api/v1/tournaments/" + tid + "/access").json();
        assertThat(access.get("scorer").get("username").asString()).isEqualTo(s.username());
        assertThat(access.get("scorer").get("status").asString()).isEqualTo("ACTIVE");
        assertThat(vikas.api().post("/api/v1/tournaments/" + tid + "/access/scorer", null).code()).isEqualTo("SCORER_EXISTS");
    }

    @Test
    void scorerCannotUseOrganizerOrAdminEndpoints() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        Scorer s = scorerFor(vikas.api(), tid);
        assertThat(s.api().get("/api/v1/tournaments").status()).isEqualTo(403);
        assertThat(s.api().get("/api/v1/tournaments/" + tid + "/rules").status()).isEqualTo(403);
        assertThat(s.api().post("/api/v1/tournaments/" + tid + "/access/viewer-code/regenerate", null).status()).isEqualTo(403);
        assertThat(s.api().post("/api/v1/tournaments/" + tid + "/access/scorer/reset-password", null).status()).isEqualTo(403);
        assertThat(s.api().get("/api/v1/templates").status()).isEqualTo(403);
        assertThat(s.api().get("/api/v1/admin/organizers").status()).isEqualTo(403);
        // And an organizer session is not a scorer session.
        assertThat(vikas.api().get("/api/v1/scorer/me").status()).isEqualTo(403);
        assertThat(vikas.api().get("/api/v1/scorer/fixtures").status()).isEqualTo(403);
    }

    @Test
    void AC_ACC_10_resetEndsTheOldScorerSessionImmediately() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        Scorer s = scorerFor(vikas.api(), tid);
        s.api().get("/api/v1/scorer/me").expect(200);

        JsonNode reset = vikas.api().post("/api/v1/tournaments/" + tid + "/access/scorer/reset-password", null).expect(200).json();
        assertThat(s.api().get("/api/v1/scorer/me").code()).isEqualTo("SESSION_ENDED");
        assertThat(anonymous().post("/api/v1/auth/scorer/login", "{\"username\":\"" + s.username() + "\",\"password\":\""
                + s.password() + "\"}").status()).isEqualTo(401);
        anonymous().post("/api/v1/auth/scorer/login", "{\"username\":\"" + s.username() + "\",\"password\":\""
                + reset.get("temporaryPassword").asString() + "\"}").expect(200);
    }

    @Test
    void disabledScorerIsSignedOutAndRefusedUntilEnabled() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        Scorer s = scorerFor(vikas.api(), tid);
        vikas.api().post("/api/v1/tournaments/" + tid + "/access/scorer/disable", null).expect(200);
        assertThat(s.api().get("/api/v1/scorer/me").code()).isEqualTo("SESSION_ENDED");
        String login = "{\"username\":\"" + s.username() + "\",\"password\":\"" + s.password() + "\"}";
        assertThat(anonymous().post("/api/v1/auth/scorer/login", login).code()).isEqualTo("ACCOUNT_DISABLED");
        vikas.api().post("/api/v1/tournaments/" + tid + "/access/scorer/enable", null).expect(200);
        anonymous().post("/api/v1/auth/scorer/login", login).expect(200);
    }

    @Test
    void anotherOrganizerCannotManageMyScorer() {
        Organizer vikas = newOrganizer("vikas");
        Organizer priya = newOrganizer("priya");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        assertThat(priya.api().post("/api/v1/tournaments/" + tid + "/access/scorer", null).status()).isEqualTo(404);
        scorerFor(vikas.api(), tid);
        assertThat(priya.api().post("/api/v1/tournaments/" + tid + "/access/scorer/reset-password", null).status()).isEqualTo(404);
        assertThat(priya.api().post("/api/v1/tournaments/" + tid + "/access/scorer/disable", null).status()).isEqualTo(404);
    }

    @Test
    void scorerUsernamesAreUniqueAndOrganizerPasswordsDontWorkForScorerSignIn() {
        Organizer vikas = newOrganizer("vikas");
        UUID a = createTournament(vikas.api(), "Diwali Cup");
        UUID b = createTournament(vikas.api(), "Diwali Cup II");
        String name = "scorer-" + UUID.randomUUID().toString().substring(0, 6);
        vikas.api().post("/api/v1/tournaments/" + a + "/access/scorer", "{\"username\":\"" + name + "\"}").expect(201);
        assertThat(vikas.api().post("/api/v1/tournaments/" + b + "/access/scorer", "{\"username\":\"" + name + "\"}").code())
                .isEqualTo("SCORER_USERNAME_TAKEN");
        assertThat(anonymous().post("/api/v1/auth/scorer/login", "{\"username\":\"" + vikas.username() + "\",\"password\":\""
                + vikas.password() + "\"}").status()).isEqualTo(401);
    }

    @Test
    void progressAsksForTheScorerLogin() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        for (int i = 0; i < 6; i++) {
            ReuseIT.rename(vikas.api(), tid, i, "Side " + (char) ('A' + i), "S" + (char) ('A' + i));
        }
        assertThat(vikas.api().get("/api/v1/tournaments/" + tid + "/progress").json().get("nextStep").get("label").asString())
                .isEqualTo("Create the scorer login");
        vikas.api().post("/api/v1/tournaments/" + tid + "/access/scorer", null).expect(201);
        assertThat(vikas.api().get("/api/v1/tournaments/" + tid + "/progress").json().get("nextStep").get("label").asString())
                .isEqualTo("Share the viewer code. Registrations open in module 2.");
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/tournament/ViewerIsolationIT.java -->
### `app/src/test/java/com/bolibazz/tournament/ViewerIsolationIT.java`
```java
package com.bolibazz.tournament;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import com.bolibazz.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** BR-ACC-02/04/05: a viewer code opens exactly one tournament, read-only, with no private data. */
class ViewerIsolationIT extends IntegrationTest {

    @Test
    void viewerCodeShowsOnlyItsOwnTournament() {
        Organizer vikas = newOrganizer("vikas");
        UUID diwali = createTournament(vikas.api(), "Diwali Cup");
        UUID sunday = createTournament(vikas.api(), "Sunday League");
        String tid = diwali.toString();
        vikas.api().patch("/api/v1/tournaments/" + tid + "/teams/"
                        + vikas.api().get("/api/v1/tournaments/" + tid + "/teams").json().get(0).get("id").asString(),
                "{\"name\":\"Kings\",\"shortCode\":\"KNG\"}", "If-Match", "0").expect(200);

        String diwaliCode = viewerCode(vikas.api(), diwali);
        String sundayCode = viewerCode(vikas.api(), sunday);
        assertThat(diwaliCode).isNotEqualTo(sundayCode);

        JsonNode d = anonymous().get("/api/v1/viewer/" + diwaliCode).expect(200).json();
        assertThat(d.get("tournamentName").asString()).isEqualTo("Diwali Cup");
        assertThat(d.get("teams").get(0).get("name").asString()).isEqualTo("Kings");

        String s = anonymous().get("/api/v1/viewer/" + sundayCode).expect(200).body();
        assertThat(s).contains("Sunday League").doesNotContain("Diwali Cup").doesNotContain("Kings");

        JsonNode resolved = anonymous().post("/api/v1/viewer/resolve", "{\"code\":\"" + sundayCode + "\"}").expect(200).json();
        assertThat(resolved.get("tournamentId").asString()).isEqualTo(sunday.toString());
        assertThat(resolved.get("tournamentName").asString()).isEqualTo("Sunday League");
    }

    @Test
    void viewerResponsesContainNoPrivateOrOrganizerOnlyData() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        // Organizer sets a ₹300 registration fee and paid top-ups: both must stay private (BR-ACC-05).
        JsonNode view = vikas.api().get("/api/v1/tournaments/" + tid + "/rules").json();
        String rules = view.get("rules").toString()
                .replace("\"registrationFeeInr\":0", "\"registrationFeeInr\":300")
                .replace("\"topupFeeInr\":0", "\"topupFeeInr\":777")
                .replace("\"topupPoints\":0", "\"topupPoints\":2000")
                .replace("\"topupMax\":0", "\"topupMax\":2");
        vikas.api().put("/api/v1/tournaments/" + tid + "/rules", rules, "If-Match", view.get("version").asString()).expect(200);

        JsonNode access = vikas.api().get("/api/v1/tournaments/" + tid + "/access").json();
        String code = access.get("viewerCode").asString();
        String registrationUrl = access.get("registrationUrl").asString();
        String token = registrationUrl.substring(registrationUrl.lastIndexOf('/') + 1);

        for (ApiClient.Response r : new ApiClient.Response[] {
                anonymous().get("/api/v1/viewer/" + code).expect(200),
                anonymous().post("/api/v1/viewer/resolve", "{\"code\":\"" + code + "\"}").expect(200)}) {
            String body = r.body();
            assertThat(body).doesNotContain(token)
                    .doesNotContain(vikas.id().toString())
                    .doesNotContain(vikas.username())
                    .doesNotContain("9876543210")
                    .doesNotContain("registrationFee").doesNotContain("Inr").doesNotContain("refund")
                    .doesNotContain("topup").doesNotContain("777").doesNotContain("owner")
                    .doesNotContain("viewerCode").doesNotContain(code);
        }
    }

    @Test
    void viewerHasNoAccessToOrganizerApi() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String code = viewerCode(vikas.api(), tid);
        ApiClient viewer = anonymous();
        JsonNode resolved = viewer.post("/api/v1/viewer/resolve", "{\"code\":\"" + code + "\"}").expect(200).json();
        assertThat(resolved.get("tournamentId").asString()).isEqualTo(tid.toString());

        // Knowing the tournament ID and having looked at it with the code grants nothing on the organizer API.
        assertThat(viewer.get("/api/v1/tournaments/" + tid).status()).isEqualTo(401);
        assertThat(viewer.get("/api/v1/tournaments/" + tid + "/access").status()).isEqualTo(401);
        assertThat(viewer.get("/api/v1/tournaments/" + tid + "/rules").status()).isEqualTo(401);
        assertThat(viewer.post("/api/v1/tournaments/" + tid + "/access/viewer-code/regenerate", null).status())
                .isEqualTo(401);
    }

    @Test
    void viewerEndpointsAreReadOnly() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String code = viewerCode(vikas.api(), tid);
        ApiClient viewer = anonymous();
        assertThat(viewer.put("/api/v1/viewer/" + code, "{\"tournamentName\":\"Hacked\"}").status()).isEqualTo(405);
        assertThat(viewer.patch("/api/v1/viewer/" + code, "{\"tournamentName\":\"Hacked\"}").status()).isEqualTo(405);
        assertThat(viewer.send("DELETE", "/api/v1/viewer/" + code, null).status()).isEqualTo(405);
        assertThat(anonymous().get("/api/v1/viewer/" + code).json().get("tournamentName").asString()).isEqualTo("Diwali Cup");
    }

    @Test
    void anOrganizersSessionDoesNotChangeWhatTheViewerCodeShows() {
        Organizer vikas = newOrganizer("vikas");
        Organizer priya = newOrganizer("priya");
        UUID diwali = createTournament(vikas.api(), "Diwali Cup");
        createTournament(priya.api(), "Holi Bash");
        String code = viewerCode(vikas.api(), diwali);
        // Priya, signed in, opens Vikas's public viewer link: she sees the public view only, like anyone else.
        String body = priya.api().get("/api/v1/viewer/" + code).expect(200).body();
        assertThat(body).contains("Diwali Cup").doesNotContain("Holi Bash");
        assertThat(priya.api().get("/api/v1/tournaments/" + diwali).status()).isEqualTo(404);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/tournament/rules/ImpactCalculatorTest.java -->
### `app/src/test/java/com/bolibazz/tournament/rules/ImpactCalculatorTest.java`
```java
package com.bolibazz.tournament.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ImpactCalculatorTest {

    @Test
    void defaultsGiveTheWorkedExampleNumbers() {
        Impact i = ImpactCalculator.calculate(Rules.defaults());
        assertThat(i.requiredPool()).isEqualTo(48);
        assertThat(i.rolePool().batsman()).isEqualTo(new Impact.Range(12, 24));
        assertThat(i.rolePool().bowler()).isEqualTo(new Impact.Range(12, 24));
        assertThat(i.rolePool().allRounder()).isEqualTo(new Impact.Range(6, 18));
        assertThat(i.leagueMatches()).isEqualTo(15);
        assertThat(i.leagueRounds()).isEqualTo(5);
        assertThat(i.playoffMatches()).isEqualTo(3);
        assertThat(i.totalMatches()).isEqualTo(18);
        assertThat(i.auctionPoints()).isEqualTo(60_000L);
        assertThat(i.minimumSpend()).isEqualTo(24_000L);
        assertThat(i.maxTopupPointsPerTeam()).isZero();
        assertThat(i.bowlersNeeded()).isEqualTo(5);
    }

    @Test
    void AC_SET_01_eightTeamsChangesPoolAndMatches() {
        Impact before = ImpactCalculator.calculate(Rules.defaults());
        Impact after = ImpactCalculator.calculate(Rules.defaults().withTeamCount(8));
        assertThat(after.requiredPool()).isEqualTo(64);
        assertThat(after.leagueMatches()).isEqualTo(28);
        assertThat(after.totalMatches()).isEqualTo(31);
        assertThat(after.rolePool().batsman()).isEqualTo(new Impact.Range(16, 32));
        assertThat(after.auctionPoints()).isEqualTo(80_000L);
        assertThat(after.minimumSpend()).isEqualTo(32_000L);
        Map<String, List<Object>> changes = ImpactCalculator.changes(before, after);
        assertThat(changes.get("requiredPool")).containsExactly(48, 64);
        assertThat(changes.get("leagueMatches")).containsExactly(15, 28);
        assertThat(changes).doesNotContainKey("playoffMatches");
    }

    @ParameterizedTest(name = "knockout of {0}: {1} matches, {2} rounds")
    @CsvSource({"2,1,1", "5,4,3", "6,5,3", "8,7,3", "9,8,4", "32,31,5"})
    void knockoutMatchesAndRounds(int teams, int matches, int rounds) {
        Rules r = RulesValidatorTest.teams(Rules.Format.KNOCKOUT, Rules.PlayoffFormat.TOP4, teams, 8);
        Impact i = ImpactCalculator.calculate(r);
        assertThat(i.knockoutMatches()).isEqualTo(matches);
        assertThat(i.knockoutRounds()).isEqualTo(rounds);
        assertThat(i.totalMatches()).isEqualTo(matches);
        assertThat(i.leagueMatches()).isNull();
    }

    @Test
    void oddLeagueHasOneByePerRound() {
        Impact i = ImpactCalculator.calculate(RulesValidatorTest.teams(Rules.Format.LEAGUE, Rules.PlayoffFormat.TOP4, 5, 8));
        assertThat(i.leagueMatches()).isEqualTo(10);
        assertThat(i.leagueRounds()).isEqualTo(5);
        assertThat(i.playoffMatches()).isNull();
    }

    @Test
    void customPatternNeedsOneBowlerPerEntry() {
        Rules r = RulesValidatorTest.match(8, 8, 4, Rules.BowlingPatternType.CUSTOM, List.of(2, 1, 1));
        assertThat(ImpactCalculator.calculate(r).bowlersNeeded()).isEqualTo(3);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/tournament/rules/RulesValidatorTest.java -->
### `app/src/test/java/com/bolibazz/tournament/rules/RulesValidatorTest.java`
```java
package com.bolibazz.tournament.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.shared.Violation;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RulesValidatorTest {

    private static final Rules D = Rules.defaults();

    private static Rules roles(int batMin, int batMax, int bowlMin, int bowlMax, int arMin, int arMax) {
        return new Rules(D.format(), D.teamCount(), D.squadSize(), D.playingSide(), batMin, batMax, bowlMin, bowlMax,
                arMin, arMax, D.purse(), D.basePrice(), D.minIncrement(), D.topupFeeInr(), D.topupPoints(), D.topupMax(),
                D.oversPerSide(), D.bowlingPatternType(), D.bowlingPattern(), D.lastBatterPlaysAlone(),
                D.soloRunCounting(), D.freeHit(), D.tiePolicy(), D.pointsWin(), D.pointsTie(), D.pointsNoResult(),
                D.pointsLoss(), D.tieBreakers(), D.roundRobin(), D.playoffFormat(), D.registrationFeeInr(),
                D.refundBeforeAuction(), D.refundAfterAuctionStart(), D.refundReleasedUnapproved(), D.photoRequired(),
                D.mvpPointsRun(), D.mvpPointsWicket(), D.mvpPointsDot(), D.outlookThresholdPct());
    }

    static Rules match(int squad, int side, int overs, Rules.BowlingPatternType type, List<Integer> pattern) {
        return new Rules(D.format(), D.teamCount(), squad, side, 0, squad, 0, squad, 0, squad, D.purse(),
                D.basePrice(), D.minIncrement(), 0, 0, 0, overs, type, pattern, false, D.soloRunCounting(), true,
                D.tiePolicy(), 2, 1, 1, 0, D.tieBreakers(), D.roundRobin(), D.playoffFormat(), 0, D.refundBeforeAuction(),
                D.refundAfterAuctionStart(), D.refundReleasedUnapproved(), false, 1, 12, 1, 50);
    }

    static Rules teams(Rules.Format format, Rules.PlayoffFormat playoff, int teams, int squad) {
        return new Rules(format, teams, squad, Math.min(squad, 8), 0, squad, 0, squad, 0, squad, 100_000, 500, 50, 0, 0, 0,
                Math.min(5, Math.min(squad, 8)), Rules.BowlingPatternType.FRESH_EVERY_OVER, null, false,
                D.soloRunCounting(), true, D.tiePolicy(), 2, 1, 1, 0, D.tieBreakers(), D.roundRobin(), playoff, 0,
                D.refundBeforeAuction(), D.refundAfterAuctionStart(), D.refundReleasedUnapproved(), false, 1, 12, 1, 50);
    }

    private static List<String> messages(Rules r) {
        return RulesValidator.validate(r).violations().stream().map(Violation::message).toList();
    }

    @Test
    void defaultsAreValid() {
        assertThat(RulesValidator.validate(D).violations()).isEmpty();
    }

    @Test
    void AC_SET_02_roleMaximumsBelowSquadSizeAreBlockedWithExactMessage() {
        assertThat(messages(roles(1, 2, 1, 2, 1, 2)))
                .containsExactly("Role maximums add up to 6, less than the squad size of 8.");
    }

    @Test
    void roleMinimumsAboveSquadSizeAreBlocked() {
        assertThat(messages(roles(4, 4, 4, 4, 1, 3)))
                .containsExactly("Role minimums add up to 9, more than the squad size of 8.");
    }

    @Test
    void equalMinAndMaxIsAnExactRequirementAndValid() {
        assertThat(messages(roles(3, 3, 3, 3, 2, 2))).isEmpty();
    }

    @ParameterizedTest(name = "{0} teams -> valid={1}")
    @CsvSource({"1,false", "2,true", "32,true", "33,false"})
    void teamCountBoundsForKnockout(int n, boolean valid) {
        assertThat(RulesValidator.validate(teams(Rules.Format.KNOCKOUT, Rules.PlayoffFormat.TOP4, n, 8)).valid()).isEqualTo(valid);
    }

    @Test
    void top4PlayoffsNeedFourTeams() {
        assertThat(messages(teams(Rules.Format.LEAGUE_PLAYOFFS, Rules.PlayoffFormat.TOP4, 3, 8)))
                .containsExactly("Top-4 semi-finals need at least 4 teams; you have 3.");
    }

    @Test
    void largestTournamentIsAcceptedWithWarning() {
        Rules r = teams(Rules.Format.LEAGUE, Rules.PlayoffFormat.TOP4, 32, 25);
        RulesValidator.Result result = RulesValidator.validate(r);
        assertThat(result.violations()).isEmpty();
        assertThat(result.warnings()).extracting(Violation::message)
                .containsExactly("Big tournament: 32 × 25 = 800 players and 496 matches. Check you have enough match days.");
        assertThat(ImpactCalculator.calculate(r).requiredPool()).isEqualTo(800);
    }

    @Test
    void squadOf26IsRejected() {
        assertThat(RulesValidator.validate(teams(Rules.Format.LEAGUE, Rules.PlayoffFormat.TOP4, 6, 26)).valid()).isFalse();
    }

    @Test
    void purseMustCoverSquadAtBasePrice() {
        Rules r = new Rules(D.format(), 6, 8, 8, 2, 4, 2, 4, 1, 3, 3_000, 500, 50, 0, 0, 0, 5, D.bowlingPatternType(),
                null, false, D.soloRunCounting(), true, D.tiePolicy(), 2, 1, 1, 0, D.tieBreakers(), D.roundRobin(),
                D.playoffFormat(), 0, D.refundBeforeAuction(), D.refundAfterAuctionStart(), D.refundReleasedUnapproved(),
                false, 1, 12, 1, 50);
        assertThat(messages(r)).containsExactly(
                "Each team needs at least 8 × 500 = 4,000 points to fill its squad, but the purse is 3,000.");
    }

    @ParameterizedTest(name = "pattern {1} in {0} overs -> valid={2}")
    @CsvSource(delimiter = ';', value = {
            "4; 2,1,1; true",
            "5; 3,1,1; true",
            "4; 3,1; false",
            "6; 4,1,1; false",
            "5; 2,1,1; false"})
    void customBowlingPatterns(int overs, String pattern, boolean valid) {
        List<Integer> p = java.util.Arrays.stream(pattern.split(",")).map(Integer::parseInt).toList();
        Rules r = match(8, 8, overs, Rules.BowlingPatternType.CUSTOM, p);
        assertThat(RulesValidator.validate(r).valid()).as(messages(r).toString()).isEqualTo(valid);
    }

    @Test
    void patternThatForcesConsecutiveOversHasPlainMessage() {
        assertThat(messages(match(8, 8, 4, Rules.BowlingPatternType.CUSTOM, List.of(3, 1))))
                .containsExactly("Pattern 3–1 can't be bowled in 4 overs without someone bowling consecutive overs.");
    }

    @Test
    void freshBowlerEveryOverNeedsEnoughPlayers() {
        assertThat(messages(match(8, 6, 8, Rules.BowlingPatternType.FRESH_EVERY_OVER, null)))
                .containsExactly("Fresh bowler every over needs 8 bowlers; the playing side is 6.");
    }

    @Test
    void playingSideCannotExceedSquad() {
        assertThat(messages(match(8, 9, 5, Rules.BowlingPatternType.FRESH_EVERY_OVER, null)))
                .containsExactly("Playing side can't be more than the squad size of 8.");
    }

    @Test
    void missingValuesAreReportedNotDefaulted() {
        Rules r = new Rules(null, null, 8, 8, 2, 4, 2, 4, 1, 3, 10_000, 500, 50, 0, 0, 0, 5,
                Rules.BowlingPatternType.FRESH_EVERY_OVER, null, false, Rules.SoloRunCounting.ALL, true,
                Rules.TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER, 2, 1, 1, 0, Rules.DEFAULT_TIE_BREAKERS,
                Rules.RoundRobin.SINGLE, Rules.PlayoffFormat.TOP4, 0, Rules.Refund.FULL, Rules.Refund.NONE,
                Rules.Refund.FULL, false, 1, 12, 1, 50);
        assertThat(RulesValidator.validate(r).violations()).extracting(Violation::field)
                .containsExactly("format", "teamCount");
    }

    @Test
    void pointsMustBeFirstTieBreaker() {
        Rules r = new Rules(D.format(), 6, 8, 8, 2, 4, 2, 4, 1, 3, 10_000, 500, 50, 0, 0, 0, 5, D.bowlingPatternType(),
                null, false, D.soloRunCounting(), true, D.tiePolicy(), 2, 1, 1, 0,
                List.of("WINS", "POINTS", "NRR", "HEAD_TO_HEAD", "DRAW"), D.roundRobin(), D.playoffFormat(), 0,
                D.refundBeforeAuction(), D.refundAfterAuctionStart(), D.refundReleasedUnapproved(), false, 1, 12, 1, 50);
        assertThat(messages(r)).containsExactly("Points must always be the first tie-breaker.");
    }
}
```
