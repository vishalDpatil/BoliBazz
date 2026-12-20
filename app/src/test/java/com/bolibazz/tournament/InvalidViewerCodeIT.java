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
