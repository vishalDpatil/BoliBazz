package com.bolibazz.registration;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import com.bolibazz.support.IntegrationTestNg;
import java.util.Map;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** AC-REG-01 to 08, E-02, E-45 (P-38: TestNG, module 2). */
public class RegistrationIT extends IntegrationTestNg {

    @Test
    public void AC_REG_01_helperSubmissionIsVisibleOnlyToTheOrganizer() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String token = registrationToken(vikas.api(), tid);

        ApiClient.Response submitted = anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", "Rahul Sharma", "phone", "9876543210", "declaredBatting", "true",
                        "declaredBowling", "true", "submittedBy", "HELPER"), "photo", null, null);
        submitted.expect(201);
        assertThat(submitted.json().get("message").asString()).contains("Submitted").contains("cash");
        UUID applicantId = UUID.fromString(submitted.json().get("applicantId").asString());

        JsonNode list = vikas.api().get("/api/v1/tournaments/" + tid + "/applicants").json();
        assertThat(list).hasSize(1);
        assertThat(list.get(0).get("id").asString()).isEqualTo(applicantId.toString());
        assertThat(list.get(0).get("status").asString()).isEqualTo("SUBMITTED");
        assertThat(list.get(0).get("submittedBy").asString()).isEqualTo("HELPER");

        // A different organizer can't see Vikas's applicants (BR-ACC-02 isolation, E-27).
        Organizer priya = newOrganizer("priya");
        assertThat(priya.api().get("/api/v1/tournaments/" + tid + "/applicants").status()).isEqualTo(404);
        assertThat(priya.api().get("/api/v1/tournaments/" + tid + "/applicants/" + applicantId).status()).isEqualTo(404);
    }

    @Test
    public void AC_REG_02_approvalIsBlockedUntilPaymentIsVerified() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        UUID id = submit(vikas.api(), tid, "Rahul Sharma", true, false);

        ApiClient.Response r = vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/approve",
                "{\"role\":\"BATSMAN\"}");
        assertThat(r.code()).isEqualTo("PAYMENT_NOT_VERIFIED");
        assertThat(r.json().get("detail").asString()).isEqualTo("Verify payment first.");
    }

    @Test
    public void AC_REG_03_E_02_confirmingPaymentTwiceRecordsItOnce() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        UUID id = submit(vikas.api(), tid, "Rahul Sharma", true, false);
        String path = "/api/v1/tournaments/" + tid + "/applicants/" + id + "/verify-payment";

        JsonNode first = vikas.api().post(path, null).expect(200).json();
        assertThat(first.get("alreadyRecorded").asBoolean()).isFalse();
        assertThat(first.get("applicant").get("status").asString()).isEqualTo("PAYMENT_VERIFIED");

        JsonNode second = vikas.api().post(path, null).expect(200).json();
        assertThat(second.get("alreadyRecorded").asBoolean()).isTrue();

        Integer verifiedRows = jdbc.sql("SELECT count(*) FROM applicant WHERE id = :id AND payment_verified_at IS NOT NULL")
                .param("id", id).query(Integer.class).single();
        assertThat(verifiedRows).isEqualTo(1);
    }

    @Test
    public void AC_REG_04_organizerCanEditAHelperSubmittedApplication() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        UUID id = submit(vikas.api(), tid, "Rahul Sharma", true, false);

        JsonNode current = vikas.api().get("/api/v1/tournaments/" + tid + "/applicants/" + id).json();
        ApiClient.Response r = vikas.api().patch("/api/v1/tournaments/" + tid + "/applicants/" + id,
                "{\"phone\":\"9999999999\"}", "If-Match", current.get("version").asString());
        r.expect(200);
        assertThat(r.json().get("phone").asString()).isEqualTo("9999999999");
    }

    @Test
    public void AC_REG_05_photoCanBeSubmittedWithTheApplication() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String token = registrationToken(vikas.api(), tid);
        ApiClient.Response r = anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", "Sameer", "phone", "9876500000", "declaredBatting", "true"), "photo", "s.png", png(400, 400));
        r.expect(201);
        UUID id = UUID.fromString(r.json().get("applicantId").asString());
        JsonNode view = vikas.api().get("/api/v1/tournaments/" + tid + "/applicants/" + id).json();
        assertThat(view.get("photoUrl").isNull()).isFalse();
    }

    @Test
    public void AC_REG_06_E_45_photoIsPrivateUntilApprovedThenPublicByViewerCode() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String token = registrationToken(vikas.api(), tid);
        ApiClient.Response r = anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", "Ajay", "phone", "9876511111", "declaredBatting", "true"), "photo", "a.png", png(100, 100));
        UUID id = UUID.fromString(r.expect(201).json().get("applicantId").asString());
        String code = viewerCode(vikas.api(), tid);

        // Pending: not visible to any viewer request.
        assertThat(anonymous().get("/api/v1/viewer/" + code + "/applicants/" + id + "/photo").status()).isEqualTo(404);

        vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/verify-payment", null).expect(200);
        vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/approve", "{\"role\":\"BATSMAN\"}").expect(200);

        assertThat(anonymous().get("/api/v1/viewer/" + code + "/applicants/" + id + "/photo").status()).isEqualTo(200);
    }

    @Test
    public void AC_REG_08_privatePaymentStatusTracksSubmissionWithoutLeakingOtherPlayers() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String token = registrationToken(vikas.api(), tid);
        UUID otherTid = createTournament(vikas.api(), "Other Cup");
        String otherToken = registrationToken(vikas.api(), otherTid);

        ApiClient.Response submitted = anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", "Meera Patil", "phone", "9876543211", "declaredBatting", "true",
                        "declaredBowling", "false", "submittedBy", "SELF", "jerseySize", "40"), "photo", null, null);
        submitted.expect(201);
        UUID applicantId = UUID.fromString(submitted.json().get("applicantId").asString());
        String statusToken = submitted.json().get("statusToken").asString();
        String statusPath = "/api/v1/register/" + token + "/status";

        // Missing, malformed, wrong, and cross-tournament lookups all return 404.
        anonymous().get(statusPath).expect(404);
        anonymous().send("GET", statusPath, null, "X-Status-Token", "not-a-uuid").expect(404);
        anonymous().send("GET", statusPath, null, "X-Status-Token", UUID.randomUUID().toString()).expect(404);
        anonymous().send("GET", "/api/v1/register/" + otherToken + "/status", null, "X-Status-Token", statusToken).expect(404);

        JsonNode pending = anonymous().send("GET", statusPath, null, "X-Status-Token", statusToken).expect(200).json();
        assertThat(pending.get("playerName").asString()).isEqualTo("Meera Patil");
        assertThat(pending.get("status").asString()).isEqualTo("SUBMITTED");
        assertThat(pending.get("statusLabel").asString()).isEqualTo("Approval pending");
        assertThat(pending.toString()).doesNotContain("9876543211");

        vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + applicantId + "/verify-payment", null).expect(200);
        JsonNode verified = anonymous().send("GET", statusPath, null, "X-Status-Token", statusToken).expect(200).json();
        assertThat(verified.get("status").asString()).isEqualTo("PAYMENT_VERIFIED");
        assertThat(verified.get("statusLabel").asString()).isEqualTo("Payment confirmed");

        vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + applicantId + "/approve", "{\"role\":\"BATSMAN\"}").expect(200);
        JsonNode approved = anonymous().send("GET", statusPath, null, "X-Status-Token", statusToken).expect(200).json();
        assertThat(approved.get("status").asString()).isEqualTo("APPROVED");
        assertThat(approved.get("statusLabel").asString()).isEqualTo("Approved for auction");
    }

    @Test
    public void AC_REG_07_photoRequiredSettingIsEnforcedOnSubmission() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        JsonNode view = vikas.api().get("/api/v1/tournaments/" + tid + "/rules").json();
        ObjectNode rules = (ObjectNode) JsonMapper.builder().build().readTree(view.get("rules").toString());
        rules.put("photoRequired", true);
        vikas.api().put("/api/v1/tournaments/" + tid + "/rules", rules.toString(), "If-Match", view.get("version").asString())
                .expect(200);
        String token = registrationToken(vikas.api(), tid);

        ApiClient.Response withoutPhoto = anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", "Mohan", "phone", "9876522222", "declaredBatting", "true"), "photo", null, null);
        assertThat(withoutPhoto.code()).isEqualTo("PHOTO_REQUIRED");

        assertThat(anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", "Mohan", "phone", "9876522222", "declaredBatting", "true"), "photo", "m.png", png(50, 50))
                .status()).isEqualTo(201);
    }

    @Test
    public void AC_REG_08_organizerCanReplaceAnApplicantsPhoto() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        UUID id = submit(vikas.api(), tid, "Rahul Sharma", true, false);
        String path = "/api/v1/tournaments/" + tid + "/applicants/" + id + "/photo";
        vikas.api().upload("PUT", path, "first.png", png(64, 64)).expect(200);
        vikas.api().upload("PUT", path, "second.png", png(32, 32)).expect(200);
        Integer images = jdbc.sql("SELECT count(*) FROM image WHERE tournament_id = :t AND kind = 'PHOTO'")
                .param("t", tid).query(Integer.class).single();
        assertThat(images).isEqualTo(1); // the first photo was deleted, not left orphaned
    }

    @Test
    public void jerseySizeDefaultsTo38AndValidatesEvenDigits24To58() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String token = registrationToken(vikas.api(), tid);

        UUID defaultId = submit(vikas.api(), tid, "Default Size", true, false);
        ApiClient.Response custom = anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", "Custom Size", "phone", "9876543211", "declaredBatting", "true",
                        "declaredBowling", "false", "jerseySize", "42"), "photo", null, null).expect(201);
        UUID customId = UUID.fromString(custom.json().get("applicantId").asString());

        assertThat(vikas.api().get("/api/v1/tournaments/" + tid + "/applicants/" + defaultId)
                .expect(200).json().get("jerseySize").asString()).isEqualTo("38");
        assertThat(vikas.api().get("/api/v1/tournaments/" + tid + "/applicants/" + customId)
                .expect(200).json().get("jerseySize").asString()).isEqualTo("42");

        for (String bad : java.util.List.of("22", "25", "59", "60", "XL")) {
            ApiClient.Response r = anonymous().multipart("POST", "/api/v1/register/" + token,
                    Map.of("name", "Bad Size " + bad, "phone", "9876543299", "declaredBatting", "true",
                            "declaredBowling", "false", "jerseySize", bad), "photo", null, null)
                    .expect(422);
            assertThat(r.json().get("code").asString()).isEqualTo("JERSEY_SIZE_INVALID");
        }
    }

    @Test
    public void duplicateRegistrationWithSameNameAndPhoneIsRejectedWith409() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String token = registrationToken(vikas.api(), tid);

        anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", "Rohan Kulkarni", "phone", "9820100001", "declaredBatting", "true"),
                "photo", null, null).expect(201);

        ApiClient.Response dup = anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", "  rohan kulkarni ", "phone", "9820100001", "declaredBatting", "true"),
                "photo", null, null);
        assertThat(dup.status()).isEqualTo(409);
        assertThat(dup.code()).isEqualTo("DUPLICATE_APPLICANT");
        assertThat(dup.json().get("detail").asString())
                .isEqualTo("A player with this name and phone number is already registered for this tournament.");
    }

    private UUID submit(ApiClient organizer, UUID tid, String name, boolean bat, boolean bowl) {
        String token = registrationToken(organizer, tid);
        ApiClient.Response r = anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", name, "phone", "9000000000", "declaredBatting", String.valueOf(bat),
                        "declaredBowling", String.valueOf(bowl)), "photo", null, null);
        return UUID.fromString(r.expect(201).json().get("applicantId").asString());
    }
}
