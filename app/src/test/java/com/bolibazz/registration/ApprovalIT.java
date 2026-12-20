package com.bolibazz.registration;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import com.bolibazz.support.IntegrationTestNg;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC-APP-01 to 07, role feasibility end to end (P-38: TestNG, module 2). Default rules: 6 x 8, Bat 2-4, Bowl 2-4, AR 1-3. */
public class ApprovalIT extends IntegrationTestNg {

    @Test
    public void AC_APP_02_E_14_49thApprovalIsBlockedAndStaysPending() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        seedApproved(tid, "BATSMAN", 22);
        seedApproved(tid, "BOWLER", 22);
        seedApproved(tid, "ALL_ROUNDER", 4);
        UUID id = submitAndPay(vikas.api(), tid, "Mohan", true, true);

        ApiClient.Response r = vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/approve",
                "{\"role\":\"BATSMAN\"}");
        assertThat(r.code()).isEqualTo("POOL_FULL");
        assertThat(r.json().get("detail").asString()).isEqualTo("Pool is full (48 of 48).");
        assertThat(vikas.api().get("/api/v1/tournaments/" + tid + "/applicants/" + id).json().get("status").asString())
                .isEqualTo("PAYMENT_VERIFIED");
    }

    @Test
    public void AC_APP_03_onlyDeclaredRolesAreAccepted() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        UUID id = submitAndPay(vikas.api(), tid, "Rahul", true, false);

        ApiClient.Response blocked = vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/approve",
                "{\"role\":\"BOWLER\"}");
        assertThat(blocked.code()).isEqualTo("ROLE_NOT_DECLARED");

        ApiClient.Response ok = vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/approve",
                "{\"role\":\"BATSMAN\"}");
        assertThat(ok.expect(200).json().get("approvedRole").asString()).isEqualTo("BATSMAN");
    }

    @Test
    public void AC_APP_04_05_roleMinimumFeasibility() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        seedApproved(tid, "BATSMAN", 22);
        seedApproved(tid, "BOWLER", 20);
        seedApproved(tid, "ALL_ROUNDER", 4);
        UUID rahul = submitAndPay(vikas.api(), tid, "Rahul", true, false); // batting only
        UUID priya = submitAndPay(vikas.api(), tid, "Priya", true, true); // dual-skill

        ApiClient.Response blocked = vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + rahul + "/approve",
                "{\"role\":\"BATSMAN\"}");
        assertThat(blocked.code()).isEqualTo("ROLE_MINIMUM_AT_RISK");
        assertThat(blocked.json().get("detail").asString()).isEqualTo("The last 2 places must be All-rounders (6 needed, 4 approved).");

        ApiClient.Response ok = vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + priya + "/approve",
                "{\"role\":\"ALL_ROUNDER\"}");
        assertThat(ok.expect(200).json().get("approvedRole").asString()).isEqualTo("ALL_ROUNDER");
    }

    @Test
    public void AC_APP_06_roleMaximumIsBlockedWithTheExactMessage() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        seedApproved(tid, "BATSMAN", 24);
        UUID id = submitAndPay(vikas.api(), tid, "Karan", true, false);

        ApiClient.Response r = vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/approve",
                "{\"role\":\"BATSMAN\"}");
        assertThat(r.code()).isEqualTo("ROLE_MAXIMUM_REACHED");
        assertThat(r.json().get("detail").asString()).isEqualTo("Pool maximum for Batsmen is 24 (6 × 4).");
    }

    @Test
    public void AC_APP_07_priceGroupAssignedBeforeAuctionAndLockedAfter() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        JsonNode group = vikas.api().post("/api/v1/tournaments/" + tid + "/price-groups", "{\"name\":\"Gold\",\"price\":800}")
                .expect(201).json();
        UUID id = submitAndPay(vikas.api(), tid, "Karan", true, false);
        JsonNode approved = vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/approve",
                "{\"role\":\"BATSMAN\"}").expect(200).json();

        JsonNode view = vikas.api().patch("/api/v1/tournaments/" + tid + "/applicants/" + id + "/price-group",
                "{\"priceGroupId\":\"" + group.get("id").asString() + "\"}", "If-Match", approved.get("version").asString())
                .expect(200).json();
        assertThat(view.get("priceGroupId").asString()).isEqualTo(group.get("id").asString());

        jdbc.sql("UPDATE tournament SET auction_started_at = :t WHERE id = :id")
                .param("t", Timestamp.from(Instant.now())).param("id", tid).update();
        ApiClient.Response afterStart = vikas.api().patch("/api/v1/tournaments/" + tid + "/applicants/" + id + "/price-group",
                "{\"priceGroupId\":null}", "If-Match", view.get("version").asString());
        assertThat(afterStart.code()).isEqualTo("FIELD_LOCKED");
    }

    @Test
    public void bulkApproveVerifiesAndApprovesPendingWithinPoolLimits() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String token = registrationToken(vikas.api(), tid);
        // Seed 21 batsmen, 20 bowlers, 6 all-rounders = 47 of 48 (1 slot left, all role minimums met)
        seedApproved(tid, "BATSMAN", 21);
        seedApproved(tid, "BOWLER", 20);
        seedApproved(tid, "ALL_ROUNDER", 6);

        // Unverified batsman (will be verified and approved into the 48th slot)
        UUID batId = UUID.fromString(anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", "Bat One", "phone", "9111111111", "declaredBatting", "true", "declaredBowling", "false"),
                "photo", null, null).expect(201).json().get("applicantId").asString());
        // Already verified all-rounder (will be verified=0, skipped due to full pool)
        UUID arId = submitAndPay(vikas.api(), tid, "All Rounder", true, true);

        JsonNode res = vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/bulk-approve", null).expect(200).json();
        assertThat(res.get("verifiedCount").asInt()).isEqualTo(1);
        assertThat(res.get("approvedCount").asInt()).isEqualTo(1);
        assertThat(res.get("skippedCount").asInt()).isEqualTo(1);

        assertThat(vikas.api().get("/api/v1/tournaments/" + tid + "/applicants/" + batId).json().get("status").asString())
                .isEqualTo("APPROVED");
        assertThat(vikas.api().get("/api/v1/tournaments/" + tid + "/applicants/" + arId).json().get("status").asString())
                .isEqualTo("PAYMENT_VERIFIED");
    }

    private UUID submitAndPay(ApiClient organizer, UUID tid, String name, boolean bat, boolean bowl) {
        String token = registrationToken(organizer, tid);
        ApiClient.Response r = anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", name, "phone", "9000000000", "declaredBatting", String.valueOf(bat),
                        "declaredBowling", String.valueOf(bowl)), "photo", null, null);
        UUID id = UUID.fromString(r.expect(201).json().get("applicantId").asString());
        organizer.post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/verify-payment", null).expect(200);
        return id;
    }

    /** Seeds already-approved rows directly, to set up a pool state without 20+ real registrations per test. */
    private void seedApproved(UUID tid, String role, int count) {
        for (int i = 0; i < count; i++) {
            jdbc.sql("""
                    INSERT INTO applicant (id, tournament_id, name, phone, declared_batting, declared_bowling,
                        submitted_by, status, payment_verified_at, approved_role, approved_at)
                    VALUES (:id, :tid, :name, '9000000000', true, true, 'SELF', 'APPROVED', now(), :role, now())""")
                    .param("id", UUID.randomUUID()).param("tid", tid).param("name", "Seed-" + role + "-" + i)
                    .param("role", role).update();
        }
    }
}
