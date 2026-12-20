package com.bolibazz.auction;

import com.bolibazz.support.ApiClient;
import com.bolibazz.support.IntegrationTestNg;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * A minimal 2-team x 2-squadSize tournament, approved and pool-full, ready for {@code POST .../auction/start}
 * (LLD §B.7: tests shouldn't need the full 32x25 scale to exercise the auction flow).
 */
public abstract class AuctionTestSupport extends IntegrationTestNg {

    protected record MiniAuction(Organizer organizer, UUID tid, List<UUID> teamIds, List<UUID> applicantIds) {
    }

    /** 4 approved players (2 Batsmen, 1 Bowler, 1 All-rounder) across 2 teams of squad size 2. */
    protected MiniAuction setupMiniAuction(String prefix) {
        Organizer org = newOrganizer(prefix);
        UUID tid = createTournament(org.api(), prefix + " Cup");
        setMiniRules(org.api(), tid, 0, 0, 0);
        List<UUID> teamIds = new ArrayList<>();
        org.api().get("/api/v1/tournaments/" + tid + "/teams").json()
                .forEach(t -> teamIds.add(UUID.fromString(t.get("id").asString())));
        List<UUID> applicantIds = new ArrayList<>();
        applicantIds.add(approvedPlayer(org.api(), tid, "Arjun", "BATSMAN", true, false));
        applicantIds.add(approvedPlayer(org.api(), tid, "Kiran", "BATSMAN", true, false));
        applicantIds.add(approvedPlayer(org.api(), tid, "Bhanu", "BOWLER", false, true));
        applicantIds.add(approvedPlayer(org.api(), tid, "Sameer", "ALL_ROUNDER", true, true));
        return new MiniAuction(org, tid, teamIds, applicantIds);
    }

    /** Sets a small, valid rule set (KNOCKOUT, 2 teams x 2 squad) so the pool and feasibility checks are cheap. */
    protected void setMiniRules(ApiClient api, UUID tid, int topupMax, int topupPoints, int topupFeeInr) {
        JsonNode view = api.get("/api/v1/tournaments/" + tid + "/rules").json();
        ObjectNode rules = (ObjectNode) JsonMapper.builder().build().readTree(view.get("rules").toString());
        rules.put("format", "KNOCKOUT");
        rules.put("teamCount", 2);
        rules.put("squadSize", 2);
        rules.put("playingSide", 2);
        rules.put("oversPerSide", 2);
        rules.put("batMin", 0);
        rules.put("batMax", 2);
        rules.put("bowlMin", 0);
        rules.put("bowlMax", 2);
        rules.put("arMin", 0);
        rules.put("arMax", 2);
        rules.put("purse", 2000);
        rules.put("basePrice", 100);
        rules.put("minIncrement", 10);
        rules.put("topupMax", topupMax);
        rules.put("topupPoints", topupPoints);
        rules.put("topupFeeInr", topupFeeInr);
        api.put("/api/v1/tournaments/" + tid + "/rules", rules.toString(), "If-Match", view.get("version").asString()).expect(200);
    }

    protected UUID approvedPlayer(ApiClient organizer, UUID tid, String name, String role, boolean bat, boolean bowl) {
        String token = registrationToken(organizer, tid);
        ApiClient.Response r = anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", name, "phone", "9000000000", "declaredBatting", String.valueOf(bat),
                        "declaredBowling", String.valueOf(bowl)), "photo", null, null);
        UUID id = UUID.fromString(r.expect(201).json().get("applicantId").asString());
        organizer.post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/verify-payment", null).expect(200);
        organizer.post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/approve", "{\"role\":\"" + role + "\"}").expect(200);
        return id;
    }

    /** A PAYMENT_VERIFIED applicant (on the replacement list), not yet approved. */
    protected UUID paidApplicant(ApiClient organizer, UUID tid, String name, boolean bat, boolean bowl) {
        String token = registrationToken(organizer, tid);
        ApiClient.Response r = anonymous().multipart("POST", "/api/v1/register/" + token,
                Map.of("name", name, "phone", "9000000000", "declaredBatting", String.valueOf(bat),
                        "declaredBowling", String.valueOf(bowl)), "photo", null, null);
        UUID id = UUID.fromString(r.expect(201).json().get("applicantId").asString());
        organizer.post("/api/v1/tournaments/" + tid + "/applicants/" + id + "/verify-payment", null).expect(200);
        return id;
    }

    protected JsonNode start(ApiClient api, UUID tid) {
        return api.post("/api/v1/tournaments/" + tid + "/auction/start", null).expect(200).json();
    }

    protected JsonNode next(ApiClient api, UUID tid, int version) {
        return api.post("/api/v1/tournaments/" + tid + "/auction/next", null, "If-Match", String.valueOf(version),
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
    }

    protected ApiClient.Response bid(ApiClient api, UUID tid, UUID lotId, UUID teamId, int amount, int version) {
        return api.post("/api/v1/tournaments/" + tid + "/auction/lots/" + lotId + "/bids",
                "{\"teamId\":\"" + teamId + "\",\"amount\":" + amount + "}",
                "If-Match", String.valueOf(version), "Idempotency-Key", UUID.randomUUID().toString());
    }

    protected JsonNode close(ApiClient api, UUID tid, UUID lotId, int version) {
        return api.post("/api/v1/tournaments/" + tid + "/auction/lots/" + lotId + "/close", null,
                "If-Match", String.valueOf(version), "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
    }

    /** Drives next() until a lot opens (skipping set-draw/round-transition-only calls), or the auction finishes. */
    protected JsonNode nextUntilLotOrFinished(ApiClient api, UUID tid, JsonNode state) {
        JsonNode s = state;
        for (int i = 0; i < 20 && s.get("lot").isNull() && !"FINISHED".equals(s.get("status").asString()); i++) {
            s = next(api, tid, s.get("version").asInt());
        }
        return s;
    }
}
