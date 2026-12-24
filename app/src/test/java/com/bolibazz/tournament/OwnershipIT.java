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
    void AC_ACC_12_setupLinkCreatesAccountAndCanOnlyBeUsedOnce() {
        String username = "setup-" + UUID.randomUUID().toString().substring(0, 8);
        ApiClient.Response created = admin().post("/api/v1/admin/organizers",
                "{\"username\":\"" + username + "\",\"displayName\":\"Setup User\"}").expect(201);
        String path = created.json().get("path").asString();
        assertThat(path).startsWith("/set-password?token=");
        assertThat(created.json().has("temporaryPassword")).isFalse();
        String token = path.substring(path.indexOf("token=") + "token=".length());

        ApiClient c = anonymous();
        ApiClient.Response info = c.get("/api/v1/auth/password-action?token=" + token).expect(200);
        assertThat(info.json().get("username").asString()).isEqualTo(username);
        assertThat(info.json().get("purpose").asString()).isEqualTo("SETUP");

        String password = "setup-strong-pass-1";
        c.post("/api/v1/auth/password-action/complete",
                "{\"token\":\"" + token + "\",\"newPassword\":\"" + password + "\"}").expect(204);
        // Reusing the same link fails with 410 TOKEN_USED.
        ApiClient.Response reused = c.post("/api/v1/auth/password-action/complete",
                "{\"token\":\"" + token + "\",\"newPassword\":\"another-strong-pass-2\"}");
        assertThat(reused.status()).isEqualTo(410);
        assertThat(reused.code()).isEqualTo("TOKEN_USED");
        // Organizer can now sign in without a forced password change.
        ApiClient.Response login = c.post("/api/v1/auth/login",
                "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}").expect(200);
        assertThat(login.json().get("mustChangePassword").asBoolean()).isFalse();
    }

    @Test
    void AC_ACC_11_adminCannotCreateOrListTournamentsOrTemplates() {
        ApiClient a = admin();
        assertThat(a.get("/api/v1/tournaments").status()).isEqualTo(403);
        assertThat(a.post("/api/v1/tournaments", "{\"name\":\"Forbidden Cup\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).status()).isEqualTo(403);
        assertThat(a.get("/api/v1/templates").status()).isEqualTo(403);
    }

    @Test
    void AC_ACC_13_forgotPasswordRequestAndAdminResetLinkFlowWorks() {
        Organizer vikas = newOrganizer("vikas");
        // Unknown user gets the exact same generic 202 response.
        ApiClient.Response unknown = anonymous().post("/api/v1/auth/forgot-password",
                "{\"username\":\"nobody-here\"}").expect(202);
        ApiClient.Response known = anonymous().post("/api/v1/auth/forgot-password",
                "{\"username\":\"" + vikas.username() + "\"}").expect(202);
        assertThat(unknown.json().get("message")).isEqualTo(known.json().get("message"));

        // Admin sees the pending request and issues a one-time reset link.
        String requestsJson = admin().get("/api/v1/admin/password-reset-requests").expect(200).body();
        assertThat(requestsJson).contains(vikas.username());
        String reqId = jdbc.sql("SELECT id FROM password_reset_request WHERE user_id = :u AND status = 'PENDING'")
                .param("u", vikas.id()).query(UUID.class).single().toString();
        ApiClient.Response link = admin().post("/api/v1/admin/password-reset-requests/" + reqId + "/reset", null).expect(200);
        String path = link.json().get("path").asString();
        String token = path.substring(path.indexOf("token=") + "token=".length());

        // Old session ended immediately and request is no longer pending.
        assertThat(vikas.api().get("/api/v1/tournaments").code()).isEqualTo("SESSION_ENDED");
        assertThat(admin().get("/api/v1/admin/password-reset-requests").expect(200).body()).doesNotContain(vikas.username());

        // Resetting the platform admin via organizer endpoint is blocked.
        UUID adminId = jdbc.sql("SELECT id FROM app_user WHERE is_platform_admin = true LIMIT 1").query(UUID.class).single();
        assertThat(admin().post("/api/v1/admin/organizers/" + adminId + "/reset-password", null).status()).isEqualTo(422);

        // Organizer sets a new password via the link and signs in.
        String newPw = "fresh-captain-pass-9";
        anonymous().post("/api/v1/auth/password-action/complete",
                "{\"token\":\"" + token + "\",\"newPassword\":\"" + newPw + "\"}").expect(204);
        anonymous().post("/api/v1/auth/login",
                "{\"username\":\"" + vikas.username() + "\",\"password\":\"" + newPw + "\"}").expect(200);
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
        ApiClient.Response link = admin().post("/api/v1/admin/organizers/" + vikas.id() + "/reset-password", null).expect(200);
        assertThat(link.json().get("path").asString()).startsWith("/set-password?token=");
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
