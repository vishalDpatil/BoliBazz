package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC_RND_01/02/03, AC_AUC_07/08/10, AC_RND_06 (P-38: TestNG, module 3). */
public class AuctionFlowIT extends AuctionTestSupport {

    @Test
    public void AC_RND_01_02_03_randomSetAndPlayerDrawOpensALotAtTheRightPrice() {
        MiniAuction m = setupMiniAuction("rnd");
        ApiClient api = m.organizer().api();
        JsonNode started = start(api, m.tid());
        assertThat(started.get("status").asString()).isEqualTo("RUNNING");
        JsonNode state = nextUntilLotOrFinished(api, m.tid(), started);

        assertThat(state.get("lot").isNull()).isFalse();
        JsonNode lot = state.get("lot");
        assertThat(lot.get("openingPrice").asInt()).isEqualTo(100); // base price, no price groups
        assertThat(List.of("BATSMAN", "BOWLER", "ALL_ROUNDER")).contains(lot.get("role").asString());
        assertThat(state.get("currentRole").asString()).isEqualTo(lot.get("role").asString());
        assertThat(lot.get("nextValidBid").asInt()).isEqualTo(100);
    }

    @Test
    public void AC_AUC_07_staleIfMatchOnABidReturns409WithTheCurrentState() {
        MiniAuction m = setupMiniAuction("stale");
        ApiClient api = m.organizer().api();
        JsonNode state = nextUntilLotOrFinished(api, m.tid(), start(api, m.tid()));
        UUID lotId = UUID.fromString(state.get("lot").get("lotId").asString());
        int staleVersion = state.get("version").asInt();

        bid(api, m.tid(), lotId, m.teamIds().get(0), 100, staleVersion).expect(201); // moves the version forward
        ApiClient.Response stale = bid(api, m.tid(), lotId, m.teamIds().get(1), 150, staleVersion); // same (now stale) version
        assertThat(stale.status()).isEqualTo(409);
        assertThat(stale.code()).isEqualTo("STALE_AUCTION");
        assertThat(stale.json().get("state").get("round").asInt()).isEqualTo(1); // full current state is in the body
    }

    @Test
    public void AC_AUC_08_closingTheSameLotTwiceSellsTheApplicantOnlyOnce() {
        MiniAuction m = setupMiniAuction("double-close");
        ApiClient api = m.organizer().api();
        JsonNode state = nextUntilLotOrFinished(api, m.tid(), start(api, m.tid()));
        UUID lotId = UUID.fromString(state.get("lot").get("lotId").asString());
        UUID applicantId = UUID.fromString(state.get("lot").get("applicantId").asString());

        bid(api, m.tid(), lotId, m.teamIds().get(0), 100, state.get("version").asInt()).expect(201);
        JsonNode afterBid = api.get("/api/v1/tournaments/" + m.tid() + "/auction").json();
        close(api, m.tid(), lotId, afterBid.get("version").asInt());

        ApiClient.Response retry = api.post("/api/v1/tournaments/" + m.tid() + "/auction/lots/" + lotId + "/close", null,
                "If-Match", String.valueOf(afterBid.get("version").asInt()), "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(retry.status()).isEqualTo(409); // the version already moved: no double sale is possible

        Integer count = jdbc.sql("SELECT count(*) FROM squad_member WHERE applicant_id = :id").param("id", applicantId)
                .query(Integer.class).single();
        assertThat(count).isEqualTo(1);
    }

    @Test
    public void AC_AUC_10_undoingTheLastBidClearsTheHighestBid() {
        MiniAuction m = setupMiniAuction("undo");
        ApiClient api = m.organizer().api();
        JsonNode state = nextUntilLotOrFinished(api, m.tid(), start(api, m.tid()));
        UUID lotId = UUID.fromString(state.get("lot").get("lotId").asString());

        bid(api, m.tid(), lotId, m.teamIds().get(0), 100, state.get("version").asInt()).expect(201);
        JsonNode afterBid = api.get("/api/v1/tournaments/" + m.tid() + "/auction").json();
        assertThat(afterBid.get("lot").get("highestBid").isNull()).isFalse();

        JsonNode afterUndo = api.post("/api/v1/tournaments/" + m.tid() + "/auction/lots/" + lotId + "/undo", null,
                "If-Match", String.valueOf(afterBid.get("version").asInt())).expect(200).json();
        assertThat(afterUndo.get("lot").get("highestBid").isNull()).isTrue();
        assertThat(afterUndo.get("lot").get("nextValidBid").asInt()).isEqualTo(100);
    }

    @Test
    public void AC_RND_06_historyIsFilterableAndShowsExpectedTypes() {
        MiniAuction m = setupMiniAuction("history");
        ApiClient api = m.organizer().api();
        nextUntilLotOrFinished(api, m.tid(), start(api, m.tid()));

        JsonNode all = api.get("/api/v1/tournaments/" + m.tid() + "/auction/history?afterSeq=0").expect(200).json();
        List<String> types = new ArrayList<>();
        all.forEach(e -> types.add(e.get("type").asString()));
        assertThat(types).contains("AUCTION_STARTED");
        assertThat(types).anyMatch(t -> t.equals("SET_DRAWN") || t.equals("PLAYER_DRAWN"));

        long firstSeq = all.get(0).get("seq").asLong();
        JsonNode filtered = api.get("/api/v1/tournaments/" + m.tid() + "/auction/history?afterSeq=" + firstSeq).expect(200).json();
        assertThat(filtered.size()).isLessThan(all.size());
    }

    @Test
    public void AC_AUC_05_teamViewBlockedCodeMatchesWhatABidWouldDo() {
        MiniAuction m = setupMiniAuction("blocked");
        ApiClient api = m.organizer().api();
        UUID teamA = m.teamIds().get(0);
        JsonNode state = nextUntilLotOrFinished(api, m.tid(), start(api, m.tid()));

        // Fill team A's 2-player squad (squadSize=2 in the mini auction) by winning the first two lots.
        for (int i = 0; i < 2; i++) {
            UUID lotId = UUID.fromString(state.get("lot").get("lotId").asString());
            bid(api, m.tid(), lotId, teamA, 100, state.get("version").asInt()).expect(201);
            JsonNode afterBid = api.get("/api/v1/tournaments/" + m.tid() + "/auction").json();
            JsonNode afterClose = close(api, m.tid(), lotId, afterBid.get("version").asInt());
            state = nextUntilLotOrFinished(api, m.tid(), afterClose.get("state"));
        }

        JsonNode teamAView = null;
        for (JsonNode t : state.get("teams")) {
            if (t.get("teamId").asString().equals(teamA.toString())) teamAView = t;
        }
        assertThat(teamAView).isNotNull();
        assertThat(teamAView.get("blockedCode").asString()).isEqualTo("TEAM_FULL");

        // The real bid endpoint agrees: a tap on team A for this lot is blocked for the same reason.
        UUID lotId = UUID.fromString(state.get("lot").get("lotId").asString());
        ApiClient.Response blocked = bid(api, m.tid(), lotId, teamA, state.get("lot").get("nextValidBid").asInt(),
                state.get("version").asInt());
        assertThat(blocked.status()).isEqualTo(422);
        assertThat(blocked.code()).isEqualTo("TEAM_FULL");
    }

    @Test
    public void auction404sForAnotherOrganizersTournament() {
        MiniAuction mine = setupMiniAuction("iso-a");
        MiniAuction theirs = setupMiniAuction("iso-b");
        ApiClient.Response r = mine.organizer().api().get("/api/v1/tournaments/" + theirs.tid() + "/auction");
        assertThat(r.status()).isEqualTo(404);
    }
}
