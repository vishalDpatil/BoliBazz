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
