package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.testng.annotations.Test;

public class CaptainDrawIT extends AuctionTestSupport {
    @Test
    public void AC_DRAW_03_invitationDelegatesOneStepWithoutRevealingOtherSlips() {
        var mini = setupMiniAuction("invite");
        var api = mini.organizer().api();
        String tid = mini.tid().toString();
        String path = "/api/v1/tournaments/" + tid + "/captain-draw";
        String body = """
                {"action":"START","owners":["Arjun","Raj"],"captains":["%s","%s"]}
                """.formatted(mini.applicantIds().getFirst(), mini.applicantIds().get(1));
        api.post(path, body, "If-Match", "0", "Idempotency-Key", UUID.randomUUID().toString()).expect(200);
        api.post(path, "{\"action\":\"OWNER\"}", "If-Match", "1", "Idempotency-Key", UUID.randomUUID().toString()).expect(200);
        String token = api.post(path + "/invitations", null, "If-Match", "2", "Idempotency-Key", UUID.randomUUID().toString()).expect(200)
                .json().get("token").asString();
        String ownerPath = "/api/v1/owner-draw/" + tid;
        var owner = anonymous();
        String view = owner.send("GET", ownerPath, null, "X-Draw-Invitation", token).expect(200).body();
        assertThat(view).contains("TEAM").doesNotContain("captains", "saved", "teams");
        owner.post(ownerPath, null, "X-Draw-Invitation", token, "If-Match", "1", "Idempotency-Key", UUID.randomUUID().toString()).expect(404);
        owner.post(ownerPath, null, "X-Draw-Invitation", token, "If-Match", "2", "Idempotency-Key", UUID.randomUUID().toString()).expect(204);
        owner.send("GET", ownerPath, null, "X-Draw-Invitation", token).expect(404);
        assertThat(api.get(path).expect(200).json().get("stage").asString()).isEqualTo("CAPTAIN");

        // Public live reveal exposes only current revealed picks and remaining counts, never unrevealed pools.
        String code = viewerCode(api, mini.tid());
        var pub = anonymous().get("/api/v1/viewer/" + code + "/captain-draw").expect(200).json();
        assertThat(pub.get("stage").asString()).isEqualTo("CAPTAIN");
        assertThat(pub.get("remainingCaptains").asInt()).isEqualTo(2);
        assertThat(pub.get("current").get("teamName").isNull()).isFalse();
        assertThat(pub.toString()).doesNotContain("owners", "captains", mini.applicantIds().getFirst().toString());
        anonymous().get("/api/v1/viewer/INVALIDCODE/captain-draw").expect(404);
    }

    @Test
    public void AC_DRAW_02_ownerCanCaptainAndCaptainsConsumeOneSlotAndOneBasePrice() {
        var mini = setupMiniAuction("draw");
        var api = mini.organizer().api();
        var tid = mini.tid();
        String path = "/api/v1/tournaments/" + tid + "/captain-draw";
        newOrganizer("otherdraw").api().get(path).expect(404);
        String body = """
                {"action":"START","manual":true,"owners":["Arjun","Raj"],"captains":["%s","%s"]}
                """.formatted(mini.applicantIds().getFirst(), mini.applicantIds().get(1));
        String key = UUID.randomUUID().toString();
        api.post(path, body, "If-Match", "0", "Idempotency-Key", key).expect(200);
        api.post(path, body, "If-Match", "0", "Idempotency-Key", key).expect(200);
        api.post(path, body, "If-Match", "0", "Idempotency-Key", UUID.randomUUID().toString()).expect(412);
        api.post("/api/v1/tournaments/" + tid + "/auction/start", null).expect(422);
        int version = 1;
        for (String[] action : new String[][] {{"OWNER", "Arjun"}, {"TEAM", mini.teamIds().getFirst().toString()},
                {"CAPTAIN", mini.applicantIds().getFirst().toString()}, {"REVEAL", ""}, {"REVEAL", ""}}) {
            String step = """
                    {"action":"%s","choice":"%s"}
                    """.formatted(action[0], action[1]);
            api.post(path, step, "If-Match", String.valueOf(version++), "Idempotency-Key", UUID.randomUUID().toString()).expect(200);
        }
        var saved = api.get(path).expect(200).json().get("saved");
        assertThat(saved.size()).isEqualTo(2);
        assertThat(saved.get(0).get("owner").asString()).isEqualTo("Arjun");
        var state = start(api, tid);
        for (var team : state.get("teams")) {
            assertThat(team.get("pointsLeft").asInt()).isEqualTo(1900);
            assertThat(team.get("filled").asInt()).isEqualTo(1);
            assertThat(team.get("roleCounts").get("BATSMAN").asInt()).isEqualTo(1);
        }
        var lot = nextUntilLotOrFinished(api, tid, state).get("lot");
        assertThat(lot.get("name").asString()).isIn("Bhanu", "Sameer");
    }

    @Test
    public void AC_WDR_01_captainWithdrawalRestoresPurseAndSlot() {
        var mini = setupMiniAuction("drawwdr");
        var api = mini.organizer().api();
        String root = "/api/v1/tournaments/" + mini.tid();
        UUID captain = mini.applicantIds().getFirst();
        String body = """
                {"teamId":"%s","applicantId":"%s"}
                """.formatted(mini.teamIds().getFirst(), captain);
        String key = UUID.randomUUID().toString();
        for (int i = 0; i < 2; i++) {
            api.post(root + "/squads/assign-captain", body, "Idempotency-Key", key).expect(200);
        }
        api.post(root + "/applicants/" + captain + "/withdraw", "{}").expect(200);
        approvedPlayer(api, mini.tid(), "Rohit", "BATSMAN", true, false);
        var state = start(api, mini.tid());
        for (var team : state.get("teams")) {
            assertThat(team.get("pointsLeft").asInt()).isEqualTo(2000);
            assertThat(team.get("filled").asInt()).isZero();
        }
    }
}
