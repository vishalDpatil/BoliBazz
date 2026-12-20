# Backend tests: viewer

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/test/java/com/bolibazz/viewer/PublicPortalPrivacyAndSseIT.java` | 90 |

<!-- FILE: app/src/test/java/com/bolibazz/viewer/PublicPortalPrivacyAndSseIT.java -->
### `app/src/test/java/com/bolibazz/viewer/PublicPortalPrivacyAndSseIT.java`
```java
package com.bolibazz.viewer;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.ScoringTestSupport;
import com.bolibazz.support.ApiClient;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;

/** AGENTS rule 2/3, C-55: tournament isolation (404), public privacy allow-lists, and SSE stream delivery. */
public class PublicPortalPrivacyAndSseIT extends ScoringTestSupport {

    @Test
    public void isolationAndPublicPrivacy_blocksCrossOrganizer404AndExposesNoSensitiveFields() {
        ReadyMatch mine = readyMatch("vp1");
        ReadyMatch other = readyMatch("vp2");
        ApiClient otherOrg = other.organizer().api();
        String code = viewerCode(mine.organizer().api(), mine.tid());

        // Cross-organizer isolation returns 404, never 403.
        otherOrg.get("/api/v1/tournaments/" + mine.tid() + "/standings/detail").expect(404);
        otherOrg.get("/api/v1/tournaments/" + mine.tid() + "/outlook").expect(404);
        otherOrg.get("/api/v1/tournaments/" + mine.tid() + "/leaderboards").expect(404);
        otherOrg.get("/api/v1/tournaments/" + mine.tid() + "/exports/squads.pdf").expect(404);
        otherOrg.get("/api/v1/tournaments/" + mine.tid() + "/exports/workbook.xlsx").expect(404);

        // Public endpoints never expose phone, feeInr, refund, or applicantId.
        for (String path : List.of(
                "/api/v1/viewer/" + code + "/standings/detail",
                "/api/v1/viewer/" + code + "/outlook",
                "/api/v1/viewer/" + code + "/leaderboards",
                "/api/v1/viewer/" + code + "/fixtures",
                "/api/v1/viewer/" + code + "/squads")) {
            String body = anonymous().get(path).expect(200).body();
            assertThat(body).doesNotContain("feeInr");
            assertThat(body).doesNotContain("refund");
            assertThat(body).doesNotContain("applicantId");
            assertThat(body).doesNotContain("9000000000");
        }
    }

    @Test
    public void C55_viewerSseStream_deliversConnectedAndLiveMatchEvent() throws Exception {
        ReadyMatch m = readyMatch("sse");
        String code = viewerCode(m.organizer().api(), m.tid());
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";

        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        HttpRequest req = HttpRequest.newBuilder(URI.create("http://localhost:" + env.getProperty("local.server.port")
                        + "/api/v1/viewer/" + code + "/stream"))
                .header("Accept", "text/event-stream")
                .timeout(Duration.ofSeconds(10))
                .GET().build();
        HttpResponse<InputStream> resp = client.send(req, HttpResponse.BodyHandlers.ofInputStream());
        assertThat(resp.statusCode()).isEqualTo(200);

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(resp.body(), StandardCharsets.UTF_8))) {
            StringBuilder seen = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                seen.append(line).append('\n');
                if (line.isEmpty() && seen.toString().contains("CONNECTED")) {
                    break;
                }
            }
            assertThat(seen.toString()).contains("CONNECTED");

            // Trigger a live scoring event and verify the SSE stream pushes TOURNAMENT_EVENT.
            toss(m.organizer().api(), base, m.homeTeamId(), "BAT", m.version());
            seen.setLength(0);
            while ((line = reader.readLine()) != null) {
                seen.append(line).append('\n');
                if (line.isEmpty() && seen.toString().contains("TOSS_RECORDED")) {
                    break;
                }
            }
            assertThat(seen.toString()).contains("TOURNAMENT_EVENT").contains("TOSS_RECORDED");
        }
    }
}
```
