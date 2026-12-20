package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC_TOP_01 to 05 (P-38: TestNG, module 3, C-68: top-ups are per-team). */
public class TopUpIT extends AuctionTestSupport {

    @Test
    public void AC_TOP_01_activatingATopupCreditsOnlyTheNamedTeam() {
        MiniAuction m = setupMiniAuctionWithTopups("top01", 2, 500, 50);
        ApiClient api = m.organizer().api();
        JsonNode state = start(api, m.tid());

        JsonNode after = topUp(api, m.tid(), m.teamIds().get(0), state.get("version").asInt()).expect(200).json();
        JsonNode teamA = teamView(after, m.teamIds().get(0));
        JsonNode teamB = teamView(after, m.teamIds().get(1));
        assertThat(teamA.get("pointsLeft").asInt()).isEqualTo(2000 + 500); // purse 2000 + the top-up
        assertThat(teamB.get("pointsLeft").asInt()).isEqualTo(2000); // untouched
        assertThat(after.get("topups").get("used").asInt()).isEqualTo(1);
    }

    @Test
    public void AC_TOP_02_theFeeIsAttributedToTheActivatingTeamOnly() {
        MiniAuction m = setupMiniAuctionWithTopups("top02", 2, 500, 50);
        ApiClient api = m.organizer().api();
        JsonNode state = start(api, m.tid());
        topUp(api, m.tid(), m.teamIds().get(0), state.get("version").asInt()).expect(200);

        JsonNode records = m.organizer().api().get("/api/v1/tournaments/" + m.tid() + "/auction/topups").expect(200).json();
        assertThat(records).hasSize(1);
        assertThat(records.get(0).get("teamId").asString()).isEqualTo(m.teamIds().get(0).toString());
        assertThat(records.get(0).get("feeInr").asInt()).isEqualTo(50);
        assertThat(records.get(0).get("points").asInt()).isEqualTo(500);
    }

    @Test
    public void AC_TOP_03_topupsAreNotOfferedWhenMaxIsZero() {
        MiniAuction m = setupMiniAuction("top03"); // topupMax defaults to 0
        ApiClient api = m.organizer().api();
        JsonNode state = start(api, m.tid());

        ApiClient.Response r = topUp(api, m.tid(), m.teamIds().get(0), state.get("version").asInt());
        assertThat(r.status()).isEqualTo(404);
    }

    @Test
    public void AC_TOP_04_theActivationLimitIsCountedAcrossTheWholeTournament() {
        MiniAuction m = setupMiniAuctionWithTopups("top04", 2, 500, 50);
        ApiClient api = m.organizer().api();
        JsonNode state = start(api, m.tid());

        JsonNode after1 = topUp(api, m.tid(), m.teamIds().get(0), state.get("version").asInt()).expect(200).json();
        JsonNode after2 = topUp(api, m.tid(), m.teamIds().get(1), after1.get("version").asInt()).expect(200).json();
        assertThat(after2.get("topups").get("used").asInt()).isEqualTo(2);

        ApiClient.Response third = topUp(api, m.tid(), m.teamIds().get(0), after2.get("version").asInt());
        assertThat(third.status()).isEqualTo(422);
        assertThat(third.code()).isEqualTo("TOPUP_LIMIT_REACHED");
    }

    @Test
    public void AC_TOP_05_topupsAreBlockedWhileALotIsOpen() {
        MiniAuction m = setupMiniAuctionWithTopups("top05", 2, 500, 50);
        ApiClient api = m.organizer().api();
        JsonNode state = nextUntilLotOrFinished(api, m.tid(), start(api, m.tid()));
        assertThat(state.get("lot").isNull()).isFalse();

        ApiClient.Response r = topUp(api, m.tid(), m.teamIds().get(0), state.get("version").asInt());
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.code()).isEqualTo("TOPUP_DURING_BIDDING");
    }

    private MiniAuction setupMiniAuctionWithTopups(String prefix, int topupMax, int topupPoints, int topupFeeInr) {
        Organizer org = newOrganizer(prefix);
        UUID tid = createTournament(org.api(), prefix + " Cup");
        setMiniRules(org.api(), tid, topupMax, topupPoints, topupFeeInr);
        java.util.List<UUID> teamIds = new java.util.ArrayList<>();
        org.api().get("/api/v1/tournaments/" + tid + "/teams").json()
                .forEach(t -> teamIds.add(UUID.fromString(t.get("id").asString())));
        java.util.List<UUID> applicantIds = new java.util.ArrayList<>();
        applicantIds.add(approvedPlayer(org.api(), tid, "Arjun", "BATSMAN", true, false));
        applicantIds.add(approvedPlayer(org.api(), tid, "Kiran", "BATSMAN", true, false));
        applicantIds.add(approvedPlayer(org.api(), tid, "Bhanu", "BOWLER", false, true));
        applicantIds.add(approvedPlayer(org.api(), tid, "Sameer", "ALL_ROUNDER", true, true));
        return new MiniAuction(org, tid, teamIds, applicantIds);
    }

    private ApiClient.Response topUp(ApiClient api, UUID tid, UUID teamId, int version) {
        return api.post("/api/v1/tournaments/" + tid + "/auction/topups", "{\"teamId\":\"" + teamId + "\"}",
                "If-Match", String.valueOf(version), "Idempotency-Key", UUID.randomUUID().toString());
    }

    private JsonNode teamView(JsonNode state, UUID teamId) {
        for (JsonNode t : state.get("teams")) {
            if (t.get("teamId").asString().equals(teamId.toString())) {
                return t;
            }
        }
        throw new AssertionError("Team not found: " + teamId);
    }
}
