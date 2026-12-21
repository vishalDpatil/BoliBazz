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
    void AC_SET_05_expensiveGroupWarnsAndCheapGroupLowersTheMinimumPurse() {
        Organizer vikas = newOrganizer("vikas");
        ApiClient api = vikas.api();
        UUID tid = createTournament(api, "Diwali Cup");
        api.post("/api/v1/tournaments/" + tid + "/price-groups", "{\"name\":\"Platinum\",\"price\":2000}").expect(201);
        assertThat(api.get("/api/v1/tournaments/" + tid + "/rules").json().get("warnings").toString())
                .contains("If a team buys only Platinum players at 2,000, it can't fill its squad.");

        // Purse 3,500 is below 8 x 500, but a Bronze group at 400 makes 8 x 400 = 3,200 possible.
        api.post("/api/v1/tournaments/" + tid + "/price-groups", "{\"name\":\"Bronze\",\"price\":400}").expect(201);
        JsonNode view = api.get("/api/v1/tournaments/" + tid + "/rules").json();
        assertThat(view.get("impact").get("minimumSpend").asLong()).isEqualTo(19_200L);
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
