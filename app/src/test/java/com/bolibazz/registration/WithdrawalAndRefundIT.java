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
