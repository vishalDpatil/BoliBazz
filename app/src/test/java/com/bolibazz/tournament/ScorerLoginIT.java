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
                .isEqualTo("Open registration or start the auction.");
    }

    @Test
    void longTournamentNameSlugDoesNotTruncateMidWord() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Mumbai Box Cricket League 2026");
        JsonNode created = vikas.api().post("/api/v1/tournaments/" + tid + "/access/scorer", null).expect(201).json();
        assertThat(created.get("username").asString()).startsWith("mumbaiboxcricket-scorer");
    }
}
