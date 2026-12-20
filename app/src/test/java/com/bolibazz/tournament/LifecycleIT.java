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
