package com.bolibazz.shared;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import com.bolibazz.support.IntegrationTest;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * Red-team / security-hardening regression tests covering rate-limiting, SSE revocation,
 * organizer delete protection (C-64), input validation, and security headers.
 */
class SecurityHardeningIT extends IntegrationTest {

    @Test
    void registrationLookupIsRateLimitedOnInvalidTokens() {
        for (int i = 0; i < 20; i++) {
            anonymous().get("/api/v1/register/bogus-token-" + i).expect(404);
        }
        assertThat(anonymous().get("/api/v1/register/bogus-token-21").code()).isEqualTo("RATE_LIMITED");
    }

    @Test
    void organizerCannotDeleteTournamentOnceAnApplicantRegisters() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID tid = createTournament(api, "Protected Cup");
        String link = api.get("/api/v1/tournaments/" + tid + "/access").expect(200).json().get("registrationUrl").asString();
        String token = link.substring(link.lastIndexOf('/') + 1);

        anonymous().multipart("POST", "/api/v1/register/" + token, Map.of(
                "name", "Rahul Sharma",
                "phone", "9876543210",
                "declaredBatting", "true",
                "declaredBowling", "false"
        ), "photo", null, null).expect(201);

        assertThat(api.send("DELETE", "/api/v1/tournaments/" + tid, null).code())
                .isEqualTo("TOURNAMENT_HAS_APPLICANTS");
        api.get("/api/v1/tournaments/" + tid).expect(200);
    }

    @Test
    void regeneratingViewerCodeDisconnectsActiveSseStreams() throws Exception {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID tid = createTournament(api, "Stream Cup");
        String code = viewerCode(api, tid);
        String baseUrl = "http://localhost:" + env.getProperty("local.server.port");

        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        HttpResponse<java.io.InputStream> res = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/api/v1/viewer/" + code + "/stream")).GET().build(),
                HttpResponse.BodyHandlers.ofInputStream());
        assertThat(res.statusCode()).isEqualTo(200);

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(res.body(), StandardCharsets.UTF_8))) {
            // Read initial CONNECTED event
            String line;
            boolean sawConnected = false;
            while ((line = reader.readLine()) != null) {
                if (line.contains("CONNECTED")) {
                    sawConnected = true;
                }
                if (sawConnected && line.isEmpty()) {
                    break;
                }
            }
            assertThat(sawConnected).isTrue();

            api.post("/api/v1/tournaments/" + tid + "/access/viewer-code/regenerate", null).expect(200);
            // Stream must close (EOF) rather than staying open after viewer code revocation.
            assertThat(reader.readLine()).isNull();
        }
    }

    @Test
    void malformedApplicantStatusAndNegativeAuctionLimitReturnCleanErrors() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID tid = createTournament(api, "Validation Cup");

        assertThat(api.get("/api/v1/tournaments/" + tid + "/applicants?status=%7Dbad").code())
                .isEqualTo("STATUS_INVALID");
        assertThat(api.get("/api/v1/tournaments/" + tid + "/auction/history?limit=-1").expect(200).json())
                .isEmpty();
    }

    @Test
    void scorerCannotReuseTemporaryPasswordWhenChangingPassword() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID tid = createTournament(api, "Scorer Pass Cup");
        JsonNode cred = api.post("/api/v1/tournaments/" + tid + "/access/scorer", null).expect(201).json();
        String user = cred.get("username").asString();
        String temp = cred.get("temporaryPassword").asString();

        ApiClient scorer = anonymous();
        scorer.post("/api/v1/auth/scorer/login",
                "{\"username\":\"" + user + "\",\"password\":\"" + temp + "\"}").expect(200);
        assertThat(scorer.post("/api/v1/auth/change-password",
                "{\"currentPassword\":\"" + temp + "\",\"newPassword\":\"" + temp + "\"}").code())
                .isEqualTo("PASSWORD_UNCHANGED");
    }

    @Test
    void securityHeadersPreventReferrerLeakageAndMimeSniffing() throws Exception {
        String baseUrl = "http://localhost:" + env.getProperty("local.server.port");
        HttpClient client = HttpClient.newHttpClient();
        HttpResponse<String> apiRes = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/api/v1/auth/me")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(apiRes.headers().firstValue("Referrer-Policy")).contains("no-referrer");
        assertThat(apiRes.headers().firstValue("X-Content-Type-Options")).contains("nosniff");
        assertThat(apiRes.headers().firstValue("Content-Security-Policy"))
                .isPresent()
                .get().asString().contains("default-src 'self'").contains("frame-ancestors 'none'");

        HttpResponse<String> htmlRes = client.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(htmlRes.headers().firstValue("Content-Security-Policy"))
                .isPresent()
                .get().asString().contains("default-src 'self'");
    }
}
