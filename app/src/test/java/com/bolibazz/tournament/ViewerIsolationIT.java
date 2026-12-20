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
