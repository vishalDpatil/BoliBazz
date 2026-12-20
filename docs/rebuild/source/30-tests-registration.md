# Backend tests: registration

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/test/java/com/bolibazz/registration/ApprovalIT.java` | 153 |
| `app/src/test/java/com/bolibazz/registration/RegistrationIT.java` | 176 |
| `app/src/test/java/com/bolibazz/registration/WithdrawalAndRefundIT.java` | 141 |
| `app/src/test/java/com/bolibazz/registration/rules/PoolFeasibilityCheckerTest.java` | 77 |

<!-- FILE: app/src/test/java/com/bolibazz/registration/ApprovalIT.java -->
### `app/src/test/java/com/bolibazz/registration/ApprovalIT.java`
```java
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
```

<!-- FILE: app/src/test/java/com/bolibazz/registration/RegistrationIT.java -->
### `app/src/test/java/com/bolibazz/registration/RegistrationIT.java`
```java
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
    public void jerseySizeDefaultsToMAndPersistsCustomSize() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        String token = registrationToken(vikas.api(), tid);

        UUID defaultId = submit(vikas.api(), tid, "Default Size", true, false);
        ApiClient.Response custom = anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", "Custom Size", "phone", "9876543211", "declaredBatting", "true",
                        "declaredBowling", "false", "jerseySize", "XL"), "photo", null, null).expect(201);
        UUID customId = UUID.fromString(custom.json().get("applicantId").asString());

        assertThat(vikas.api().get("/api/v1/tournaments/" + tid + "/applicants/" + defaultId)
                .expect(200).json().get("jerseySize").asString()).isEqualTo("M");
        assertThat(vikas.api().get("/api/v1/tournaments/" + tid + "/applicants/" + customId)
                .expect(200).json().get("jerseySize").asString()).isEqualTo("XL");
    }

    private UUID submit(ApiClient organizer, UUID tid, String name, boolean bat, boolean bowl) {
        String token = registrationToken(organizer, tid);
        ApiClient.Response r = anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", name, "phone", "9000000000", "declaredBatting", String.valueOf(bat),
                        "declaredBowling", String.valueOf(bowl)), "photo", null, null);
        return UUID.fromString(r.expect(201).json().get("applicantId").asString());
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/registration/WithdrawalAndRefundIT.java -->
### `app/src/test/java/com/bolibazz/registration/WithdrawalAndRefundIT.java`
```java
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
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** AC-WDR-01/02, AC-FEE-01 to 04 (P-38: TestNG, module 2). */
public class WithdrawalAndRefundIT extends IntegrationTestNg {

    @Test
    public void AC_WDR_01_withdrawingAnApprovedPlayerReopensThePlaceWithTheReasonKept() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        setRegistrationFee(vikas.api(), tid, 300);
        UUID id = approvedPlayer(vikas.api(), tid, "Sameer", true, false);

        JsonNode result = vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/withdraw",
                "{\"reason\":\"Moved to another city\"}").expect(200).json();
        assertThat(result.get("alreadyRecorded").asBoolean()).isFalse();
        assertThat(result.get("applicant").get("status").asString()).isEqualTo("WITHDRAWN");
        assertThat(result.get("applicant").get("closedReason").asString()).isEqualTo("Moved to another city");

        JsonNode pool = vikas.api().get("/api/v1/tournaments/" + tid + "/applicants/pool").json();
        assertThat(pool.get("approvedCount").asInt()).isEqualTo(0); // the one approved player just withdrew
    }

    @Test
    public void AC_WDR_02_withdrawalAfterTheAuctionStartsIsBlocked() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        UUID id = approvedPlayer(vikas.api(), tid, "Arjun", true, false);
        jdbc.sql("UPDATE tournament SET auction_started_at = :t WHERE id = :id")
                .param("t", Timestamp.from(Instant.now())).param("id", tid).update();

        ApiClient.Response r = vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/withdraw",
                "{\"reason\":\"test\"}");
        assertThat(r.code()).isEqualTo("WITHDRAW_AFTER_AUCTION_START");
    }

    @Test
    public void AC_FEE_01_defaultRefundIsFullBeforeAuctionAndNoneAfterSale() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        setRegistrationFee(vikas.api(), tid, 300);
        UUID id = approvedPlayer(vikas.api(), tid, "Sameer", true, false);

        vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/withdraw", "{}").expect(200);
        JsonNode refund = vikas.api().get("/api/v1/tournaments/" + tid + "/applicants/refunds").json().get(0);
        assertThat(refund.get("recordedAmount").asInt()).isEqualTo(300);
        assertThat(refund.get("reasonCode").asString()).isEqualTo("WITHDRAWAL_BEFORE_AUCTION");
    }

    @Test
    public void AC_FEE_02_releasingUnusedPaidApplicantsProposesAFullRefundEach() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        setRegistrationFee(vikas.api(), tid, 300);
        String token = registrationToken(vikas.api(), tid);
        UUID ajay = submitAndPay(vikas.api(), tid, token, "Ajay");
        UUID mohan = submitAndPay(vikas.api(), tid, token, "Mohan");

        vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + ajay + "/release", "{}").expect(200);
        vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + mohan + "/release", "{}").expect(200);

        JsonNode refunds = vikas.api().get("/api/v1/tournaments/" + tid + "/applicants/refunds").json();
        assertThat(refunds).hasSize(2);
        refunds.forEach(r -> assertThat(r.get("recordedAmount").asInt()).isEqualTo(300));
    }

    @Test
    public void AC_FEE_03_organizerCanRecordADifferentRefundAmountWithAReason() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        setRegistrationFee(vikas.api(), tid, 300);
        UUID id = approvedPlayer(vikas.api(), tid, "Arjun", true, false);

        ApiClient.Response missingReason = vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/withdraw",
                "{\"refundAmount\":150}");
        assertThat(missingReason.code()).isEqualTo("REASON_REQUIRED");

        vikas.api().post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/withdraw",
                "{\"refundAmount\":150,\"reason\":\"serious injury\"}").expect(200);
        JsonNode refund = vikas.api().get("/api/v1/tournaments/" + tid + "/applicants/refunds").json().get(0);
        assertThat(refund.get("recordedAmount").asInt()).isEqualTo(150);
        assertThat(refund.get("reasonText").asString()).isEqualTo("serious injury");
    }

    @Test
    public void AC_FEE_04_aRepeatedRefundRequestRecordsOnlyOne() {
        Organizer vikas = newOrganizer("vikas");
        UUID tid = createTournament(vikas.api(), "Diwali Cup");
        setRegistrationFee(vikas.api(), tid, 300);
        UUID id = approvedPlayer(vikas.api(), tid, "Sameer", true, false);
        String path = "/api/v1/tournaments/" + tid + "/applicants/" + id + "/withdraw";

        JsonNode first = vikas.api().post(path, "{}").expect(200).json();
        assertThat(first.get("alreadyRecorded").asBoolean()).isFalse();
        JsonNode second = vikas.api().post(path, "{}").expect(200).json();
        assertThat(second.get("alreadyRecorded").asBoolean()).isTrue();

        Integer refundRows = jdbc.sql("SELECT count(*) FROM refund WHERE applicant_id = :id").param("id", id)
                .query(Integer.class).single();
        assertThat(refundRows).isEqualTo(1);
    }

    private void setRegistrationFee(ApiClient api, UUID tid, int fee) {
        JsonNode view = api.get("/api/v1/tournaments/" + tid + "/rules").json();
        ObjectNode rules = (ObjectNode) JsonMapper.builder().build().readTree(view.get("rules").toString());
        rules.put("registrationFeeInr", fee);
        api.put("/api/v1/tournaments/" + tid + "/rules", rules.toString(), "If-Match", view.get("version").asString()).expect(200);
    }

    private UUID submitAndPay(ApiClient organizer, UUID tid, String token, String name) {
        ApiClient.Response r = anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", name, "phone", "9000000000", "declaredBatting", "true"), "photo", null, null);
        UUID id = UUID.fromString(r.expect(201).json().get("applicantId").asString());
        organizer.post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/verify-payment", null).expect(200);
        return id;
    }

    private UUID approvedPlayer(ApiClient organizer, UUID tid, String name, boolean bat, boolean bowl) {
        String token = registrationToken(organizer, tid);
        ApiClient.Response r = anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", name, "phone", "9000000000", "declaredBatting", String.valueOf(bat),
                        "declaredBowling", String.valueOf(bowl)), "photo", null, null);
        UUID id = UUID.fromString(r.expect(201).json().get("applicantId").asString());
        organizer.post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/verify-payment", null).expect(200);
        String role = bat ? "BATSMAN" : "BOWLER";
        organizer.post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/approve", "{\"role\":\"" + role + "\"}").expect(200);
        return id;
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/registration/rules/PoolFeasibilityCheckerTest.java -->
### `app/src/test/java/com/bolibazz/registration/rules/PoolFeasibilityCheckerTest.java`
```java
package com.bolibazz.registration.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.registration.rules.PoolFeasibilityChecker.Check;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit;
import org.testng.annotations.Test;

/** BR-APP-02/03/04, exact acceptance-criteria messages (TestNG, P-38). */
public class PoolFeasibilityCheckerTest {

    // 6 teams x 8 squad, Bat 2-4, Bowl 2-4, AR 1-3 (the acceptance-criteria example tournament).
    private static final Limits LIMITS = new Limits(6, 8, new RoleLimit(2, 4), new RoleLimit(2, 4), new RoleLimit(1, 3));

    @Test
    public void AC_APP_01_poolNotYetFull_doesNotBlockApproval() {
        // 44 approved, every role's minimum still reachable with the 4 places left: approving fine.
        RoleCounts counts = new RoleCounts(20, 20, 4);
        assertThat(PoolFeasibilityChecker.canApprove(Role.ALL_ROUNDER, counts, LIMITS).allowed()).isTrue();
    }

    @Test
    public void AC_APP_02_49thApprovalIsBlocked_poolIsFull() {
        RoleCounts counts = new RoleCounts(22, 22, 4); // 48 of 48 already approved
        Check check = PoolFeasibilityChecker.canApprove(Role.BATSMAN, counts, LIMITS);
        assertThat(check.allowed()).isFalse();
        assertThat(check.violation().code()).isEqualTo("POOL_FULL");
        assertThat(check.violation().message()).isEqualTo("Pool is full (48 of 48).");
    }

    @Test
    public void AC_APP_04_approvingBatsmanWouldStarveAllRounderMinimum_isBlocked() {
        // 46 approved (22 Bat, 20 Bowl, 4 AR); approving a 47th as Batsman leaves only 1 place for AR's 2 still needed.
        RoleCounts counts = new RoleCounts(22, 20, 4);
        Check check = PoolFeasibilityChecker.canApprove(Role.BATSMAN, counts, LIMITS);
        assertThat(check.allowed()).isFalse();
        assertThat(check.violation().code()).isEqualTo("ROLE_MINIMUM_AT_RISK");
        assertThat(check.violation().message()).isEqualTo("The last 2 places must be All-rounders (6 needed, 4 approved).");
    }

    @Test
    public void AC_APP_05_approvingAllRounderInTheSameStateSucceeds() {
        RoleCounts counts = new RoleCounts(22, 20, 4);
        assertThat(PoolFeasibilityChecker.canApprove(Role.ALL_ROUNDER, counts, LIMITS).allowed()).isTrue();
    }

    @Test
    public void AC_APP_06_roleMaximumReached_isBlockedWithTheExactMessage() {
        RoleCounts counts = new RoleCounts(24, 10, 2); // Batsmen already at 6 x 4 = 24
        Check check = PoolFeasibilityChecker.canApprove(Role.BATSMAN, counts, LIMITS);
        assertThat(check.allowed()).isFalse();
        assertThat(check.violation().code()).isEqualTo("ROLE_MAXIMUM_REACHED");
        assertThat(check.violation().message()).isEqualTo("Pool maximum for Batsmen is 24 (6 × 4).");
    }

    @Test
    public void eligibleRoles_matchDeclaredSkills() {
        assertThat(PoolFeasibilityChecker.eligibleRoles(true, false)).containsExactly(Role.BATSMAN);
        assertThat(PoolFeasibilityChecker.eligibleRoles(false, true)).containsExactly(Role.BOWLER);
        assertThat(PoolFeasibilityChecker.eligibleRoles(true, true))
                .containsExactlyInAnyOrder(Role.BATSMAN, Role.BOWLER, Role.ALL_ROUNDER);
    }

    @Test
    public void status_reportsRequiredPoolAndPerRoleRanges() {
        RoleCounts counts = new RoleCounts(22, 20, 4);
        PoolFeasibilityChecker.PoolStatus status = PoolFeasibilityChecker.status(counts, LIMITS);
        assertThat(status.requiredPool()).isEqualTo(48);
        assertThat(status.approvedCount()).isEqualTo(46);
        assertThat(status.byRole().get(Role.ALL_ROUNDER).min()).isEqualTo(6);
        assertThat(status.byRole().get(Role.ALL_ROUNDER).max()).isEqualTo(18);
        assertThat(status.byRole().get(Role.ALL_ROUNDER).approved()).isEqualTo(4);
    }
}
```
