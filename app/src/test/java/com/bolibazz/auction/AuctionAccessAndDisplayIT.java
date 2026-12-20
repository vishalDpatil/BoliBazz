package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import com.bolibazz.support.SseListener;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** Acceptance criteria AC-ACC-01/03/07 and AC-DSP-01/02/04 (viewer isolation, privacy, live auction display). */
public class AuctionAccessAndDisplayIT extends AuctionTestSupport {

    private static final long LIVE_TARGET_MS = 3000;

    private String stream(String code) {
        return "http://localhost:" + env.getProperty("local.server.port") + "/api/v1/viewer/" + code + "/stream";
    }

    private JsonNode publicAuction(String code) {
        return anonymous().get("/api/v1/viewer/" + code + "/auction?afterSeq=0").expect(200).json();
    }

    private JsonNode organizerAuction(ApiClient api, UUID tid) {
        return api.get("/api/v1/tournaments/" + tid + "/auction").expect(200).json();
    }

    private UUID lotId(JsonNode state) {
        return UUID.fromString(state.get("lot").get("lotId").asString());
    }

    @Test
    public void AC_ACC_01_bidInOneTournament_neverVisibleInAnother() throws Exception {
        MiniAuction diwali = setupMiniAuction("acc01");
        ApiClient api = diwali.organizer().api();
        UUID sunday = createTournament(api, "Sunday League");
        String diwaliCode = viewerCode(api, diwali.tid());
        String sundayCode = viewerCode(api, sunday);

        JsonNode state = nextUntilLotOrFinished(api, diwali.tid(), start(api, diwali.tid()));
        try (SseListener sundayFeed = new SseListener(stream(sundayCode))) {
            bid(api, diwali.tid(), lotId(state), diwali.teamIds().get(0), 100, state.get("version").asInt()).expect(201);

            // Diwali Cup shows it; Sunday League has no auction screen, feed or API response for it.
            assertThat(publicAuction(diwaliCode).get("lot").get("highestBid").get("amount").asInt()).isEqualTo(100);
            api.get("/api/v1/tournaments/" + sunday + "/auction").expect(404);
            anonymous().get("/api/v1/viewer/" + sundayCode + "/auction?afterSeq=0").expect(404);
            assertThat(api.get("/api/v1/tournaments/" + sunday + "/auction/history?afterSeq=0").body()).doesNotContain("\"BID\"");
            assertThat(sundayFeed.awaitMillis("TOURNAMENT_EVENT", 1500)).isEqualTo(-1);
        }
        assertThat(jdbc.sql("SELECT count(*) FROM auction_bid WHERE tournament_id = :t").param("t", sunday)
                .query(Integer.class).single()).isZero();
    }

    @Test
    public void AC_ACC_03_viewerSquadsAuctionFixtures_showNoContactFeeRefundPendingOrTopUpCash() {
        MiniAuction m = setupMiniAuction("acc03");
        ApiClient api = m.organizer().api();
        setMiniRules(api, m.tid(), 1, 500, 75);
        // A pending application (not yet payment-verified) with a distinctive name and phone.
        String token = registrationToken(api, m.tid());
        anonymous().multipart("POST", "/api/v1/register/" + token,
                java.util.Map.of("name", "Pendingpia", "phone", "9111111111", "declaredBatting", "true",
                        "declaredBowling", "false"), "photo", null, null).expect(201);

        JsonNode state = start(api, m.tid());
        api.post("/api/v1/tournaments/" + m.tid() + "/auction/topups", "{\"teamId\":\"" + m.teamIds().get(0) + "\"}",
                "If-Match", state.get("version").asString(), "Idempotency-Key", UUID.randomUUID().toString()).expect(200);
        state = nextUntilLotOrFinished(api, m.tid(), organizerAuction(api, m.tid()));
        bid(api, m.tid(), lotId(state), m.teamIds().get(0), 100, state.get("version").asInt()).expect(201);
        close(api, m.tid(), lotId(state), organizerAuction(api, m.tid()).get("version").asInt());

        String code = viewerCode(api, m.tid());
        for (String path : new String[] {"", "/auction?afterSeq=0", "/squads", "/fixtures", "/standings", "/standings/detail",
                "/outlook", "/leaderboards"}) {
            String body = anonymous().get("/api/v1/viewer/" + code + path).expect(200).body();
            assertThat(body).as(path).doesNotContain("9000000000", "9111111111", "Pendingpia", "feeInr", "fee",
                    "refund", "Refund", "PENDING", "topupFee", "cash", "email");
        }
    }

    @Test
    public void AC_ACC_07_viewerSeesNewHighestBidTeamAndPurseWithoutRefreshing() throws Exception {
        MiniAuction m = setupMiniAuction("acc07");
        ApiClient api = m.organizer().api();
        String code = viewerCode(api, m.tid());
        JsonNode state = nextUntilLotOrFinished(api, m.tid(), start(api, m.tid()));
        String teamName = api.get("/api/v1/tournaments/" + m.tid() + "/teams").json().get(0).get("name").asString();

        try (SseListener viewer = new SseListener(stream(code))) {
            bid(api, m.tid(), lotId(state), m.teamIds().get(0), 100, state.get("version").asInt()).expect(201);
            assertThat(viewer.awaitMillis("\"BID\"", LIVE_TARGET_MS)).isNotNegative();
            JsonNode lot = publicAuction(code).get("lot");
            assertThat(lot.get("highestBid").get("teamName").asString()).isEqualTo(teamName);
            assertThat(lot.get("highestBid").get("amount").asInt()).isEqualTo(100);

            close(api, m.tid(), lotId(state), organizerAuction(api, m.tid()).get("version").asInt());
            assertThat(viewer.awaitMillis("\"SOLD\"", LIVE_TARGET_MS)).isNotNegative();
            assertThat(purse(publicAuction(code), teamName)).isEqualTo(2000 - 100);
        }
    }

    private int purse(JsonNode publicAuction, String teamName) {
        for (JsonNode t : publicAuction.get("teams")) {
            if (t.get("name").asString().equals(teamName)) {
                return t.get("pointsLeft").asInt();
            }
        }
        throw new AssertionError("no team " + teamName);
    }

    @Test
    public void AC_DSP_01_bigScreenShowsLotHighestBidLastBidsTeamsAndSetProgress() {
        MiniAuction m = setupMiniAuction("dsp01");
        ApiClient api = m.organizer().api();
        String code = viewerCode(api, m.tid());
        JsonNode state = nextUntilLotOrFinished(api, m.tid(), start(api, m.tid()));
        bid(api, m.tid(), lotId(state), m.teamIds().get(0), 100, state.get("version").asInt()).expect(201);
        JsonNode v2 = organizerAuction(api, m.tid());
        bid(api, m.tid(), lotId(state), m.teamIds().get(1), 110, v2.get("version").asInt()).expect(201);

        JsonNode screen = publicAuction(code);
        String role = state.get("lot").get("role").asString();
        JsonNode lot = screen.get("lot");
        assertThat(lot.get("name").asString()).isEqualTo(state.get("lot").get("name").asString());
        assertThat(lot.get("role").asString()).isEqualTo(role);
        assertThat(lot.get("openingPrice").asInt()).isEqualTo(100);
        assertThat(lot.get("highestBid").get("amount").asInt()).isEqualTo(110);
        assertThat(lot.get("highestBid").get("teamName").asString()).isEqualTo(
                api.get("/api/v1/tournaments/" + m.tid() + "/teams").json().get(1).get("name").asString());
        assertThat(screen.get("lastBids")).hasSize(2);
        assertThat(screen.get("lastBids").get(0).get("amount").asInt()).isEqualTo(110);
        assertThat(screen.get("teams")).hasSize(2);
        for (JsonNode t : screen.get("teams")) {
            assertThat(t.get("pointsLeft").asInt()).isEqualTo(2000);
            assertThat(t.get("filled").asInt()).isZero();
            assertThat(t.get("squadSize").asInt()).isEqualTo(2);
            assertThat(t.get("roleCounts").has("BATSMAN")).isTrue();
        }
        // "Round 1 . <set> . n of m left" is built from these fields.
        assertThat(screen.get("round").asInt()).isEqualTo(1);
        assertThat(screen.get("setProgress").get("role").asString()).isEqualTo(role);
        assertThat(screen.get("setProgress").get("left").asInt()).isNotNegative();
        assertThat(screen.get("setProgress").get("total").asInt()).isGreaterThanOrEqualTo(screen.get("setProgress").get("left").asInt());
        // C-47: no photo uploaded -> no photoUrl (UI shows initials) and nothing to fetch.
        assertThat(lot.get("photoUrl").isNull()).isTrue();
        String photo = "/api/v1/viewer/" + code + "/auction/lot-photo";
        assertThat(anonymous().get(photo).status()).isEqualTo(404);
        // Approved + photo -> public photo URL, which contains no applicant ID.
        String applicantId = state.get("lot").get("applicantId").asString();
        api.upload("PUT", "/api/v1/tournaments/" + m.tid() + "/applicants/" + applicantId + "/photo", "p.png", png(64, 64)).expect(200);
        String url = publicAuction(code).get("lot").get("photoUrl").asString();
        assertThat(url).startsWith(photo).doesNotContain(applicantId);
        assertThat(anonymous().get(photo).status()).isEqualTo(200);
        // Not approved (e.g. released) -> never exposed.
        jdbc.sql("UPDATE applicant SET status = 'REJECTED' WHERE id = :id").param("id", UUID.fromString(applicantId)).update();
        assertThat(publicAuction(code).get("lot").get("photoUrl").isNull()).isTrue();
        assertThat(anonymous().get(photo).status()).isEqualTo(404);
    }

    @Test
    public void AC_DSP_02_closeShowsSoldAndPurseDrops_undoShowsBidUndoneAndPreviousBid() throws Exception {
        MiniAuction m = setupMiniAuction("dsp02");
        ApiClient api = m.organizer().api();
        String code = viewerCode(api, m.tid());
        String kings = api.get("/api/v1/tournaments/" + m.tid() + "/teams").json().get(0).get("name").asString();
        JsonNode state = nextUntilLotOrFinished(api, m.tid(), start(api, m.tid()));
        UUID lot = lotId(state);

        try (SseListener screen = new SseListener(stream(code))) {
            bid(api, m.tid(), lot, m.teamIds().get(0), 100, state.get("version").asInt()).expect(201);
            bid(api, m.tid(), lot, m.teamIds().get(1), 110, organizerAuction(api, m.tid()).get("version").asInt()).expect(201);

            api.post("/api/v1/tournaments/" + m.tid() + "/auction/lots/" + lot + "/undo", null,
                    "If-Match", organizerAuction(api, m.tid()).get("version").asString()).expect(200);
            assertThat(screen.awaitMillis("BID_UNDONE", LIVE_TARGET_MS)).isNotNegative();
            JsonNode afterUndo = publicAuction(code);
            assertThat(afterUndo.get("lot").get("highestBid").get("amount").asInt()).isEqualTo(100);
            assertThat(afterUndo.get("lot").get("highestBid").get("teamName").asString()).isEqualTo(kings);
            assertThat(afterUndo.get("events")).anyMatch(e -> e.get("type").asString().equals("BID_UNDONE"));

            close(api, m.tid(), lot, organizerAuction(api, m.tid()).get("version").asInt());
            assertThat(screen.awaitMillis("\"SOLD\"", LIVE_TARGET_MS)).isNotNegative();
            JsonNode afterSale = publicAuction(code);
            JsonNode sold = null;
            for (JsonNode e : afterSale.get("events")) {
                if (e.get("type").asString().equals("SOLD")) {
                    sold = e;
                }
            }
            assertThat(sold).isNotNull();
            assertThat(sold.get("teamName").asString()).isEqualTo(kings);
            assertThat(sold.get("amount").asInt()).isEqualTo(100);
            assertThat(purse(afterSale, kings)).isEqualTo(1900);
        }
    }

    @Test
    public void AC_DSP_04_round2AutomaticSale_isAnnouncedWithTeamAndPrice() {
        MiniAuction m = setupMiniAuction("dsp04");
        ApiClient api = m.organizer().api();
        String code = viewerCode(api, m.tid());
        String titans = api.get("/api/v1/tournaments/" + m.tid() + "/teams").json().get(1).get("name").asString();
        // Round 1: team 0 takes both batsmen, team 1 takes the bowler, the all-rounder goes unsold.
        // Round 2: nobody bids on him; only team 1 can still take him, so he is assigned automatically at his opening price.
        JsonNode s = start(api, m.tid());
        JsonNode autoSale = null;
        for (int i = 0; i < 30 && autoSale == null; i++) {
            s = nextUntilLotOrFinished(api, m.tid(), s);
            if ("FINISHED".equals(s.get("status").asString())) {
                break;
            }
            String name = s.get("lot").get("name").asString();
            int round = s.get("round").asInt();
            UUID lot = lotId(s);
            if (round == 1 && (name.equals("Arjun") || name.equals("Kiran"))) {
                s = bid(api, m.tid(), lot, m.teamIds().get(0), 100, s.get("version").asInt()).expect(201).json();
            } else if (round == 1 && name.equals("Bhanu")) {
                s = bid(api, m.tid(), lot, m.teamIds().get(1), 100, s.get("version").asInt()).expect(201).json();
            }
            JsonNode closed = close(api, m.tid(), lot, s.get("version").asInt());
            s = closed.get("state");
            if (!closed.get("automaticSales").isEmpty()) {
                autoSale = closed.get("automaticSales").get(0);
            }
        }
        assertThat(autoSale).as("an automatic sale happened in round 2").isNotNull();
        assertThat(autoSale.get("applicantName").asString()).isEqualTo("Sameer");
        assertThat(autoSale.get("teamName").asString()).isEqualTo(titans);
        assertThat(autoSale.get("price").asInt()).isEqualTo(100);

        JsonNode screen = publicAuction(code);
        JsonNode ev = null;
        for (JsonNode e : screen.get("events")) {
            if (e.get("type").asString().equals("AUTOMATIC_SALE")) {
                ev = e;
            }
        }
        assertThat(ev).isNotNull();
        assertThat(ev.get("teamName").asString()).isEqualTo(titans);
        assertThat(ev.get("amount").asInt()).isEqualTo(100);
        assertThat(ev.get("applicantName").asString()).isEqualTo("Sameer");
        // "All squads" cycling reads this feed: every team with its members.
        JsonNode squads = anonymous().get("/api/v1/viewer/" + code + "/squads").expect(200).json();
        assertThat(squads).hasSize(2);
        assertThat(squads.toString()).contains("\"acquiredVia\":\"AUTOMATIC\"");
        // NOT TESTABLE at API level: the big screen's "Automatic sale - Titans - 100" banner text and squad cycling timer are front-end.
    }
}
