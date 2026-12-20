# Backend tests: auction

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/test/java/com/bolibazz/auction/AuctionAccessAndDisplayIT.java` | 249 |
| `app/src/test/java/com/bolibazz/auction/AuctionCascadeDeleteIT.java` | 44 |
| `app/src/test/java/com/bolibazz/auction/AuctionFlowIT.java` | 139 |
| `app/src/test/java/com/bolibazz/auction/AuctionLoad800PlayersIT.java` | 150 |
| `app/src/test/java/com/bolibazz/auction/AuctionTestSupport.java` | 112 |
| `app/src/test/java/com/bolibazz/auction/PostAuctionWithdrawalIT.java` | 183 |
| `app/src/test/java/com/bolibazz/auction/PublicAuctionPrivacyIT.java` | 42 |
| `app/src/test/java/com/bolibazz/auction/TopUpIT.java` | 106 |
| `app/src/test/java/com/bolibazz/auction/rules/AllocationSolverTest.java` | 307 |
| `app/src/test/java/com/bolibazz/auction/rules/Auction800PlayerLoadTest.java` | 149 |
| `app/src/test/java/com/bolibazz/auction/rules/BidRulesTest.java` | 84 |

<!-- FILE: app/src/test/java/com/bolibazz/auction/AuctionAccessAndDisplayIT.java -->
### `app/src/test/java/com/bolibazz/auction/AuctionAccessAndDisplayIT.java`
```java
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
```

<!-- FILE: app/src/test/java/com/bolibazz/auction/AuctionCascadeDeleteIT.java -->
### `app/src/test/java/com/bolibazz/auction/AuctionCascadeDeleteIT.java`
```java
package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.bolibazz.support.ApiClient;
import com.bolibazz.tournament.DatabaseBackup;
import java.util.UUID;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/**
 * Deleting a tournament must take its auction_event rows with it, exercising the append-only trigger's
 * {@code pg_trigger_depth() < 2} escape hatch for a cascade delete (V007 migration, §B.2) for real.
 */
public class AuctionCascadeDeleteIT extends AuctionTestSupport {

    @MockitoBean
    DatabaseBackup backup;

    @Test
    public void deletingATournamentDeletesItsAuctionEventRowsTooCascade() {
        MiniAuction m = setupMiniAuction("cascade");
        ApiClient api = m.organizer().api();
        JsonNode state = nextUntilLotOrFinished(api, m.tid(), start(api, m.tid()));
        UUID lotId = UUID.fromString(state.get("lot").get("lotId").asString());
        // A blocked bid, so a BID_BLOCKED row exists too (not just the append-friendly ones).
        bid(api, m.tid(), lotId, m.teamIds().get(0), 1, state.get("version").asInt());

        Integer before = jdbc.sql("SELECT count(*) FROM auction_event WHERE tournament_id = :tid").param("tid", m.tid())
                .query(Integer.class).single();
        assertThat(before).isGreaterThan(0);

        when(backup.run()).thenReturn("/backups/test.dump");
        String tournamentName = api.get("/api/v1/tournaments/" + m.tid()).expect(200).json().get("name").asString();
        admin().post("/api/v1/admin/tournaments/" + m.tid() + "/delete",
                "{\"confirmName\":\"" + tournamentName + "\",\"reason\":\"Cascade delete test\"}").expect(200);

        Integer after = jdbc.sql("SELECT count(*) FROM auction_event WHERE tournament_id = :tid").param("tid", m.tid())
                .query(Integer.class).single();
        assertThat(after).isEqualTo(0);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/auction/AuctionFlowIT.java -->
### `app/src/test/java/com/bolibazz/auction/AuctionFlowIT.java`
```java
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
```

<!-- FILE: app/src/test/java/com/bolibazz/auction/AuctionLoad800PlayersIT.java -->
### `app/src/test/java/com/bolibazz/auction/AuctionLoad800PlayersIT.java`
```java
package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * C-63 / P-40: end-to-end HTTP + PostgreSQL 800-player (32 teams x 25 squad) auction load test
 * verifying start feasibility, Round 1 draw/bid/close throughput, and organizer/viewer state reads.
 */
public class AuctionLoad800PlayersIT extends AuctionTestSupport {

    private static final int TEAM_COUNT = 32;
    private static final int SQUAD_SIZE = 25;
    private static final int TOTAL_PLAYERS = TEAM_COUNT * SQUAD_SIZE; // 800

    @Test(timeOut = 60_000)
    public void C63_P40_800PlayerAuctionStartBidAndStateThroughput() {
        Organizer org = newOrganizer("load800");
        ApiClient api = org.api();
        UUID tid = createTournament(api, "Load 800 Cup");

        JsonNode rulesView = api.get("/api/v1/tournaments/" + tid + "/rules").expect(200).json();
        ObjectNode rules = (ObjectNode) JsonMapper.builder().build().readTree(rulesView.get("rules").toString());
        rules.put("format", "LEAGUE_PLAYOFFS");
        rules.put("teamCount", TEAM_COUNT);
        rules.put("squadSize", SQUAD_SIZE);
        rules.put("playingSide", 11);
        rules.put("oversPerSide", 5);
        rules.put("batMin", 0);
        rules.put("batMax", 25);
        rules.put("bowlMin", 0);
        rules.put("bowlMax", 25);
        rules.put("arMin", 0);
        rules.put("arMax", 25);
        rules.put("purse", 50_000);
        rules.put("basePrice", 300);
        rules.put("minIncrement", 50);
        api.put("/api/v1/tournaments/" + tid + "/rules", rules.toString(),
                "If-Match", rulesView.get("version").asString()).expect(200);

        List<UUID> teamIds = new ArrayList<>(TEAM_COUNT);
        api.get("/api/v1/tournaments/" + tid + "/teams").expect(200).json()
                .forEach(t -> teamIds.add(UUID.fromString(t.get("id").asString())));
        assertThat(teamIds).hasSize(TEAM_COUNT);

        // Seed 800 approved applicants (320 BATSMAN, 320 BOWLER, 160 ALL_ROUNDER) directly in DB for fast setup.
        long seedStart = System.nanoTime();
        for (int i = 0; i < TOTAL_PLAYERS; i++) {
            String role = i < 320 ? "BATSMAN" : (i < 640 ? "BOWLER" : "ALL_ROUNDER");
            boolean bat = !"BOWLER".equals(role);
            boolean bowl = !"BATSMAN".equals(role);
            jdbc.sql("""
                    INSERT INTO applicant (
                        id, tournament_id, name, phone, declared_batting, declared_bowling,
                        submitted_by, status, payment_verified_at, payment_verified_by,
                        approved_role, approved_at, approved_by
                    ) VALUES (
                        :id, :tid, :name, '9000000000', :bat, :bowl,
                        'SELF', 'APPROVED', now(), :by,
                        :role, now(), :by
                    )""")
                    .param("id", UUID.randomUUID())
                    .param("tid", tid)
                    .param("name", "Player " + i)
                    .param("bat", bat)
                    .param("bowl", bowl)
                    .param("by", org.id())
                    .param("role", role)
                    .update();
        }
        long seedMs = (System.nanoTime() - seedStart) / 1_000_000;

        // 1. Start auction (AllocationSolver.check on 32 x 25 = 800 players + 32 purse entries).
        long startCallBegin = System.nanoTime();
        JsonNode state = start(api, tid);
        long startCallMs = (System.nanoTime() - startCallBegin) / 1_000_000;
        assertThat(state.get("status").asString()).isEqualTo("RUNNING");
        assertThat(state.get("teams")).hasSize(TEAM_COUNT);

        // 2. Round 1 throughput: draw 32 lots, place 64 bids (2 per lot), and close 32 lots (24 SOLD, 8 UNSOLD).
        long workloadStart = System.nanoTime();
        int lotsDrawn = 0;
        int bidsPlaced = 0;
        long totalBidNs = 0;
        long maxBidMs = 0;

        for (int i = 0; i < 32; i++) {
            state = nextUntilLotOrFinished(api, tid, state);
            assertThat(state.get("lot").isNull()).isFalse();
            lotsDrawn++;
            UUID lotId = UUID.fromString(state.get("lot").get("lotId").asString());
            int openingPrice = state.get("lot").get("openingPrice").asInt();

            if (i < 24) {
                UUID teamA = teamIds.get(i % TEAM_COUNT);
                UUID teamB = teamIds.get((i + 1) % TEAM_COUNT);

                long b1Start = System.nanoTime();
                JsonNode afterB1 = bid(api, tid, lotId, teamA, openingPrice, state.get("version").asInt())
                        .expect(201).json();
                long b1Ns = System.nanoTime() - b1Start;
                totalBidNs += b1Ns;
                maxBidMs = Math.max(maxBidMs, b1Ns / 1_000_000);
                bidsPlaced++;

                long b2Start = System.nanoTime();
                JsonNode afterB2 = bid(api, tid, lotId, teamB, openingPrice + 50, afterB1.get("version").asInt())
                        .expect(201).json();
                long b2Ns = System.nanoTime() - b2Start;
                totalBidNs += b2Ns;
                maxBidMs = Math.max(maxBidMs, b2Ns / 1_000_000);
                bidsPlaced++;

                state = close(api, tid, lotId, afterB2.get("version").asInt()).get("state");
            } else {
                // Close without bids -> UNSOLD (queued for Round 2)
                state = close(api, tid, lotId, state.get("version").asInt()).get("state");
            }
        }
        long workloadMs = (System.nanoTime() - workloadStart) / 1_000_000;

        // 3. State read throughput: 30 organizer reads + 30 viewer reads.
        String code = viewerCode(api, tid);
        ApiClient viewer = anonymous();
        long readStart = System.nanoTime();
        for (int i = 0; i < 30; i++) {
            api.get("/api/v1/tournaments/" + tid + "/auction").expect(200);
            viewer.get("/api/v1/viewer/" + code + "/auction").expect(200);
        }
        long readsMs = (System.nanoTime() - readStart) / 1_000_000;

        long avgBidMs = (totalBidNs / bidsPlaced) / 1_000_000;
        System.out.printf(
                "[LOAD-800-IT] seed800=%dms, auctionStart=%dms, lots=%d bids=%d (avgBid=%dms, maxBid=%dms, totalR1=%dms), stateReads60=%dms%n",
                seedMs, startCallMs, lotsDrawn, bidsPlaced, avgBidMs, maxBidMs, workloadMs, readsMs);

        assertThat(lotsDrawn).isEqualTo(32);
        assertThat(bidsPlaced).isEqualTo(48);
        assertThat(avgBidMs).as("average bid latency at 800-player scale").isLessThan(1_000L);
        assertThat(readsMs).as("60 state reads at 800-player scale").isLessThan(10_000L);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/auction/AuctionTestSupport.java -->
### `app/src/test/java/com/bolibazz/auction/AuctionTestSupport.java`
```java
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
```

<!-- FILE: app/src/test/java/com/bolibazz/auction/PostAuctionWithdrawalIT.java -->
### `app/src/test/java/com/bolibazz/auction/PostAuctionWithdrawalIT.java`
```java
package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/**
 * AC_WDR_02/03/08 (P-38: TestNG, module 3). Post-auction state is seeded directly via SQL (the same
 * pattern {@code ApprovalIT.seedApproved} uses), so each test only has to set up the one scenario it checks.
 */
public class PostAuctionWithdrawalIT extends AuctionTestSupport {

    @Test
    public void AC_WDR_02_withdrawalIsBlockedBeforeTheAuctionFinishes() {
        MiniAuction m = setupMiniAuction("wdr02");
        ApiClient api = m.organizer().api();
        start(api, m.tid()); // auction RUNNING, not FINISHED
        UUID memberId = seedSquadMember(m.tid(), m.teamIds().get(0), m.applicantIds().get(0), "BATSMAN", 100);

        ApiClient.Response r = api.post("/api/v1/tournaments/" + m.tid() + "/squads/members/" + memberId + "/withdraw", "{}");
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.code()).isEqualTo("WITHDRAW_BEFORE_AUCTION_END");
    }

    @Test
    public void AC_WDR_03_replacementCandidatesShowAllowedAndBlockedRoles() {
        Organizer org = newOrganizer("wdr03");
        UUID tid = createTournament(org.api(), "WDR-03 Cup");
        ApiClient api = org.api();
        setRoleLimits(api, tid, 2, 3, 0, 1, 0, 2, 0, 1); // teamCount 2, squadSize 3, bat 0-1, bowl 0-2, ar 0-1
        var teamIds = teamIdsOf(api, tid);
        UUID team0 = teamIds.get(0);

        UUID arjun = seedApprovedApplicant(tid, "Arjun", "BATSMAN", true, false);
        UUID binod = seedApprovedApplicant(tid, "Binod", "BOWLER", false, true);
        UUID chetan = seedApprovedApplicant(tid, "Chetan", "BOWLER", false, true);
        seedFinishedAuction(tid);
        UUID arjunMember = seedSquadMember(tid, team0, arjun, "BATSMAN", 100);
        seedSquadMember(tid, team0, binod, "BOWLER", 100);
        seedSquadMember(tid, team0, chetan, "BOWLER", 100);
        UUID kiran = seedPaidApplicant(tid, "Kiran", true, true);

        api.post("/api/v1/tournaments/" + tid + "/squads/members/" + arjunMember + "/withdraw", "{}").expect(200);

        JsonNode candidates = api.get("/api/v1/tournaments/" + tid + "/squads/members/" + arjunMember + "/replacement-candidates")
                .expect(200).json();
        JsonNode kiranCandidate = findByApplicantId(candidates, kiran);
        java.util.List<String> allowed = new java.util.ArrayList<>();
        kiranCandidate.get("allowedRoles").forEach(r -> allowed.add(r.asString()));
        java.util.List<String> blocked = new java.util.ArrayList<>();
        kiranCandidate.get("blockedRoles").forEach(r -> blocked.add(r.get("role").asString()));
        assertThat(allowed).contains("BATSMAN", "ALL_ROUNDER");
        assertThat(blocked).contains("BOWLER"); // team0 already has 2 Bowlers (the max)
    }

    @Test
    public void AC_WDR_08_poolCapOnlyCountsActiveApprovedSoTheWithdrawnPlayerDoesNotBlockTheReplacement() {
        Organizer org = newOrganizer("wdr08");
        UUID tid = createTournament(org.api(), "WDR-08 Cup");
        ApiClient api = org.api();
        setRoleLimits(api, tid, 2, 3, 0, 1, 0, 2, 0, 1); // pool = 6
        var teamIds = teamIdsOf(api, tid);
        UUID team0 = teamIds.get(0);
        UUID team1 = teamIds.get(1);

        UUID arjun = seedApprovedApplicant(tid, "Arjun", "BATSMAN", true, false);
        UUID binod = seedApprovedApplicant(tid, "Binod", "BOWLER", false, true);
        UUID chetan = seedApprovedApplicant(tid, "Chetan", "BOWLER", false, true);
        seedApprovedApplicant(tid, "Deepak", "BOWLER", false, true);
        seedApprovedApplicant(tid, "Esha", "BOWLER", false, true);
        seedApprovedApplicant(tid, "Farah", "BOWLER", false, true);
        // Pool is exactly full (6 of 6) before the withdrawal.
        seedFinishedAuction(tid);
        UUID arjunMember = seedSquadMember(tid, team0, arjun, "BATSMAN", 100);
        seedSquadMember(tid, team0, binod, "BOWLER", 100);
        seedSquadMember(tid, team0, chetan, "BOWLER", 100);
        UUID kiran = seedPaidApplicant(tid, "Kiran", true, true);

        api.post("/api/v1/tournaments/" + tid + "/squads/members/" + arjunMember + "/withdraw", "{}").expect(200);

        ApiClient.Response r = api.post("/api/v1/tournaments/" + tid + "/squads/members/" + arjunMember + "/replace",
                "{\"applicantId\":\"" + kiran + "\",\"role\":\"ALL_ROUNDER\"}", "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(r.status()).isEqualTo(200);
        JsonNode squad = r.json().get("squad");
        boolean foundReplacement = false;
        for (JsonNode mem : squad.get("members")) {
            if (mem.get("applicantId").asString().equals(kiran.toString())) {
                assertThat(mem.get("acquiredVia").asString()).isEqualTo("REPLACEMENT");
                foundReplacement = true;
            }
        }
        assertThat(foundReplacement).isTrue();
    }

    @Test
    public void squadMember404sForAnotherOrganizersTournament() {
        MiniAuction mine = setupMiniAuction("wdr-iso-a");
        MiniAuction theirs = setupMiniAuction("wdr-iso-b");
        start(theirs.organizer().api(), theirs.tid());
        UUID theirMember = seedSquadMember(theirs.tid(), theirs.teamIds().get(0), theirs.applicantIds().get(0), "BATSMAN", 100);

        ApiClient.Response r = mine.organizer().api()
                .post("/api/v1/tournaments/" + mine.tid() + "/squads/members/" + theirMember + "/withdraw", "{}");
        assertThat(r.status()).isEqualTo(404);
    }

    // ---- seeding helpers (direct SQL, mirroring ApprovalIT.seedApproved) ----

    private UUID seedApprovedApplicant(UUID tid, String name, String role, boolean bat, boolean bowl) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO applicant (id, tournament_id, name, phone, declared_batting, declared_bowling,
                    submitted_by, status, payment_verified_at, approved_role, approved_at)
                VALUES (:id, :tid, :name, '9000000000', :bat, :bowl, 'SELF', 'APPROVED', now(), :role, now())""")
                .param("id", id).param("tid", tid).param("name", name).param("bat", bat).param("bowl", bowl)
                .param("role", role).update();
        return id;
    }

    private UUID seedPaidApplicant(UUID tid, String name, boolean bat, boolean bowl) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO applicant (id, tournament_id, name, phone, declared_batting, declared_bowling,
                    submitted_by, status, payment_verified_at)
                VALUES (:id, :tid, :name, '9000000000', :bat, :bowl, 'SELF', 'PAYMENT_VERIFIED', now())""")
                .param("id", id).param("tid", tid).param("name", name).param("bat", bat).param("bowl", bowl).update();
        return id;
    }

    private void seedFinishedAuction(UUID tid) {
        jdbc.sql("INSERT INTO auction (tournament_id, status, round) VALUES (:tid, 'FINISHED', 1)").param("tid", tid).update();
    }

    private UUID seedSquadMember(UUID tid, UUID teamId, UUID applicantId, String role, int price) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO squad_member (id, tournament_id, team_id, applicant_id, role, price, acquired_via, round)
                VALUES (:id, :tid, :team, :applicant, :role, :price, 'BID', 1)""")
                .param("id", id).param("tid", tid).param("team", teamId).param("applicant", applicantId)
                .param("role", role).param("price", price).update();
        return id;
    }

    private java.util.List<UUID> teamIdsOf(ApiClient api, UUID tid) {
        java.util.List<UUID> out = new java.util.ArrayList<>();
        api.get("/api/v1/tournaments/" + tid + "/teams").json().forEach(t -> out.add(UUID.fromString(t.get("id").asString())));
        return out;
    }

    private void setRoleLimits(ApiClient api, UUID tid, int teamCount, int squadSize, int batMin, int batMax,
                              int bowlMin, int bowlMax, int arMin, int arMax) {
        JsonNode view = api.get("/api/v1/tournaments/" + tid + "/rules").json();
        var rules = (tools.jackson.databind.node.ObjectNode) tools.jackson.databind.json.JsonMapper.builder().build()
                .readTree(view.get("rules").toString());
        rules.put("format", "KNOCKOUT");
        rules.put("teamCount", teamCount);
        rules.put("squadSize", squadSize);
        rules.put("playingSide", 2);
        rules.put("oversPerSide", 2);
        rules.put("batMin", batMin);
        rules.put("batMax", batMax);
        rules.put("bowlMin", bowlMin);
        rules.put("bowlMax", bowlMax);
        rules.put("arMin", arMin);
        rules.put("arMax", arMax);
        rules.put("purse", 2000);
        rules.put("basePrice", 100);
        rules.put("minIncrement", 10);
        api.put("/api/v1/tournaments/" + tid + "/rules", rules.toString(), "If-Match", view.get("version").asString()).expect(200);
    }

    private JsonNode findByApplicantId(JsonNode candidates, UUID applicantId) {
        for (JsonNode c : candidates) {
            if (c.get("applicantId").asString().equals(applicantId.toString())) {
                return c;
            }
        }
        throw new AssertionError("Candidate not found: " + applicantId);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/auction/PublicAuctionPrivacyIT.java -->
### `app/src/test/java/com/bolibazz/auction/PublicAuctionPrivacyIT.java`
```java
package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC_DSP_03 (P-38: TestNG, module 3, P-46): the viewer JSON has no fee, phone, blocked bid or applicant ID. */
public class PublicAuctionPrivacyIT extends AuctionTestSupport {

    @Test
    public void AC_DSP_03_viewerJsonHasNoFeePhoneBlockedBidOrApplicantId() {
        MiniAuction m = setupMiniAuction("privacy");
        ApiClient api = m.organizer().api();
        JsonNode state = nextUntilLotOrFinished(api, m.tid(), start(api, m.tid()));
        UUID lotId = UUID.fromString(state.get("lot").get("lotId").asString());

        // A blocked bid: committed as an organizer-only event (P-45), never shown to viewers (P-46).
        bid(api, m.tid(), lotId, m.teamIds().get(0), 1, state.get("version").asInt());
        JsonNode afterBlock = api.get("/api/v1/tournaments/" + m.tid() + "/auction").json();
        bid(api, m.tid(), lotId, m.teamIds().get(0), 100, afterBlock.get("version").asInt()).expect(201);
        JsonNode afterBid = api.get("/api/v1/tournaments/" + m.tid() + "/auction").json();
        close(api, m.tid(), lotId, afterBid.get("version").asInt());

        String code = viewerCode(api, m.tid());
        ApiClient.Response auctionView = anonymous().get("/api/v1/viewer/" + code + "/auction?afterSeq=0");
        ApiClient.Response squadsView = anonymous().get("/api/v1/viewer/" + code + "/squads");
        auctionView.expect(200);
        squadsView.expect(200);

        for (String body : new String[] {auctionView.body(), squadsView.body()}) {
            assertThat(body).doesNotContain("feeInr");
            assertThat(body).doesNotContain("9000000000"); // phone
            assertThat(body).doesNotContain("BID_BLOCKED");
            assertThat(body).doesNotContain("applicantId");
            assertThat(body).doesNotContain("\"memberId\"");
        }
        assertThat(squadsView.body()).contains("\"acquiredVia\":\"BID\""); // the sold player is shown, by name only
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/auction/TopUpIT.java -->
### `app/src/test/java/com/bolibazz/auction/TopUpIT.java`
```java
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
```

<!-- FILE: app/src/test/java/com/bolibazz/auction/rules/AllocationSolverTest.java -->
### `app/src/test/java/com/bolibazz/auction/rules/AllocationSolverTest.java`
```java
package com.bolibazz.auction.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.auction.rules.AllocationSolver.Feasibility;
import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.auction.rules.AuctionState.TeamState;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;
import org.testng.annotations.Test;

/**
 * BR-AUC-05 / BR-RND-04,05,07 (LLD Â§B.3, Â§B.7). {@code AC-RND-08} in the requirements doc is the worked
 * review example; {@link #AC_RND_08_fullWorkedExample_everyNamedReasonBranch()} replays it exactly.
 */
public class AllocationSolverTest {

    // --- AC-AUC-04/06: purse-vs-remaining-places (step 1.2) ---------------------------------------

    @Test
    public void AC_AUC_04_bidThatLeavesTooLittlePurseForRemainingPlacesIsBlocked() {
        Limits limits = new Limits(1, 5, new RoleLimit(0, 10), new RoleLimit(0, 10), new RoleLimit(0, 10));
        UUID kingsId = UUID.randomUUID();
        UUID biddingPlayer = UUID.randomUUID();
        TeamState kings = new TeamState(kingsId, "Kings", 1500, new RoleCounts(1, 1, 0)); // placesLeft = 3
        List<Remaining> remaining = List.of(
                new Remaining(biddingPlayer, "OnBlock", Role.BATSMAN, 800, null),
                new Remaining(UUID.randomUUID(), "Other1", Role.BOWLER, 500, null),
                new Remaining(UUID.randomUUID(), "Other2", Role.ALL_ROUNDER, 500, null));
        AuctionState state = new AuctionState(limits, List.of(kings), remaining);

        Feasibility result = AllocationSolver.checkAssignment(state, biddingPlayer, kingsId, 800);
        assertThat(result.ok()).isFalse();
        assertThat(result.violation().code()).isEqualTo("ALLOCATION_INFEASIBLE");
        assertThat(result.violation().message())
                .isEqualTo("Kings would have 700 left but need 2 more players at 500 minimum each (1,000).");
    }

    @Test
    public void AC_AUC_06_bidThatLeavesExactlyEnoughPurseIsAccepted() {
        Limits limits = new Limits(1, 5, new RoleLimit(0, 10), new RoleLimit(0, 10), new RoleLimit(0, 10));
        UUID kingsId = UUID.randomUUID();
        UUID biddingPlayer = UUID.randomUUID();
        TeamState kings = new TeamState(kingsId, "Kings", 1800, new RoleCounts(1, 1, 0)); // placesLeft = 3
        List<Remaining> remaining = List.of(
                new Remaining(biddingPlayer, "OnBlock", Role.ALL_ROUNDER, 800, null),
                new Remaining(UUID.randomUUID(), "Other1", Role.ALL_ROUNDER, 500, null),
                new Remaining(UUID.randomUUID(), "Other2", Role.ALL_ROUNDER, 500, null));
        AuctionState state = new AuctionState(limits, List.of(kings), remaining);

        Feasibility result = AllocationSolver.checkAssignment(state, biddingPlayer, kingsId, 800);
        assertThat(result.ok()).isTrue();
    }

    // --- AC-RND-04/07: single-eligible-team automatic assignment ---------------------------------

    @Test
    public void AC_RND_04_automaticAssignmentThatStrandsALaterSetPlayerIsRejected_validOneUsed() {
        Limits limits = new Limits(2, 3, new RoleLimit(0, 1), new RoleLimit(0, 1), new RoleLimit(0, 3));
        UUID teamAId = UUID.randomUUID();
        UUID teamBId = UUID.randomUUID();
        TeamState teamA = new TeamState(teamAId, "TeamA", 1000, new RoleCounts(0, 1, 1)); // Bowler maxed, placesLeft 1
        TeamState teamB = new TeamState(teamBId, "TeamB", 1000, new RoleCounts(0, 0, 2)); // placesLeft 1
        UUID x = UUID.randomUUID(); // offered now
        UUID y = UUID.randomUUID(); // later-set pending player
        List<Remaining> remaining = List.of(
                new Remaining(x, "X", Role.BATSMAN, 100, null),
                new Remaining(y, "Y", Role.BOWLER, 100, null));
        AuctionState state = new AuctionState(limits, List.of(teamA, teamB), remaining);

        // Assigning X to TeamB would leave Y (a Bowler) with no team: TeamA is Bowler-maxed, TeamB would be full.
        assertThat(AllocationSolver.checkAssignment(state, x, teamBId, 100).ok()).isFalse();
        // TeamA can safely take X instead, leaving TeamB free for Y.
        assertThat(AllocationSolver.checkAssignment(state, x, teamAId, 100).ok()).isTrue();
        assertThat(AllocationSolver.teamsThatCanTake(state, x)).containsExactly(teamAId);
    }

    @Test
    public void AC_RND_07_oneRemainingPlayerWithOnlyOneEligibleTeam_assignedToThatTeam() {
        Limits limits = new Limits(2, 4, new RoleLimit(0, 4), new RoleLimit(0, 4), new RoleLimit(0, 4));
        UUID pantherId = UUID.randomUUID();
        UUID fullTeamId = UUID.randomUUID();
        TeamState panthers = new TeamState(pantherId, "Panthers", 1000, new RoleCounts(1, 1, 1)); // placesLeft 1
        TeamState fullTeam = new TeamState(fullTeamId, "Full", 1000, new RoleCounts(2, 1, 1)); // placesLeft 0
        UUID lastPlayer = UUID.randomUUID();
        List<Remaining> remaining = List.of(new Remaining(lastPlayer, "Last", Role.BATSMAN, 500, null));
        AuctionState state = new AuctionState(limits, List.of(panthers, fullTeam), remaining);

        assertThat(AllocationSolver.teamsThatCanTake(state, lastPlayer)).containsExactly(pantherId);
    }

    // --- AC-RND-05: randomised final draw, 1000 seeded runs, every result valid -------------------

    @Test
    public void AC_RND_05_randomAllocation_everySeededRunProducesAValidAllocation() {
        Limits limits = new Limits(3, 4, new RoleLimit(0, 4), new RoleLimit(0, 4), new RoleLimit(0, 4));
        List<TeamState> teams = new ArrayList<>();
        List<Remaining> remaining = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            teams.add(new TeamState(UUID.randomUUID(), "Team" + i, 1000, new RoleCounts(1, 1, 1))); // placesLeft 1 each
            remaining.add(new Remaining(UUID.randomUUID(), "Player" + i, Role.BATSMAN, 100, null));
        }
        AuctionState state = new AuctionState(limits, teams, remaining);

        for (long seed = 0; seed < 1000; seed++) {
            RandomGenerator rng = java.util.random.RandomGeneratorFactory.of("L64X128MixRandom").create(seed);
            Optional<Map<UUID, UUID>> allocation = AllocationSolver.randomAllocation(state, rng);
            assertThat(allocation).as("seed " + seed).isPresent();
            assertValidAllocation(state, allocation.get());
        }
    }

    // --- The SOLVER_BUDGET shortcut (P-40) ----------------------------------------------------------

    @Test
    public void solverBudget_pathologicallyBranchyStateBlocksWithSolverBudgetCode() {
        // A tight role maximum (All-rounder max x teamCount == All-rounder supply exactly) forces every
        // team to hit its All-rounder maximum, but the search has no forward constraint propagation to
        // see that - it must discover it by backtracking through every team's other combinations first.
        Limits limits = new Limits(16, 25, new RoleLimit(0, 25), new RoleLimit(0, 25), new RoleLimit(3, 5));
        List<TeamState> teams = new ArrayList<>();
        List<Remaining> remaining = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            teams.add(new TeamState(UUID.randomUUID(), "Team" + i, 50_000, RoleCounts.ZERO));
        }
        for (int i = 0; i < 160; i++) {
            remaining.add(new Remaining(UUID.randomUUID(), "Bat" + i, Role.BATSMAN, 300, null));
        }
        for (int i = 0; i < 160; i++) {
            remaining.add(new Remaining(UUID.randomUUID(), "Bowl" + i, Role.BOWLER, 300, null));
        }
        for (int i = 0; i < 80; i++) {
            String group = i % 4 == 0 ? "Gold" : null;
            remaining.add(new Remaining(UUID.randomUUID(), "AR" + i, Role.ALL_ROUNDER, group != null ? 1000 : 300, group));
        }
        AuctionState state = new AuctionState(limits, teams, remaining);

        long start = System.nanoTime();
        Feasibility result = AllocationSolver.check(state);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        assertThat(result.ok()).isFalse();
        assertThat(result.violation().code()).isEqualTo("SOLVER_BUDGET");
        assertThat(elapsedMs).as("budget cutoff should abort quickly").isLessThan(10_000);
    }

    // --- AC-RND-08: the worked review example, exercising every named-reason branch ----------------

    private record Scenario(AuctionState state, UUID warriors, UUID panthers, UUID royals, UUID titans,
                             UUID aman, UUID dev, UUID sohail, UUID karan) {
    }

    /** Round 1 sold 44; the final four pending players, one place left on each of four active teams. */
    private static Scenario acRnd08Scenario() {
        Limits limits = new Limits(6, 8, new RoleLimit(2, 4), new RoleLimit(2, 4), new RoleLimit(1, 3));
        UUID strikersId = UUID.randomUUID();
        UUID kingsId = UUID.randomUUID();
        UUID warriorsId = UUID.randomUUID();
        UUID panthersId = UUID.randomUUID();
        UUID royalsId = UUID.randomUUID();
        UUID titansId = UUID.randomUUID();

        TeamState strikers = new TeamState(strikersId, "Strikers", 0, new RoleCounts(3, 3, 2)); // full
        TeamState kings = new TeamState(kingsId, "Kings", 0, new RoleCounts(3, 3, 2)); // full
        TeamState warriors = new TeamState(warriorsId, "Warriors", 600, new RoleCounts(3, 3, 1));
        TeamState panthers = new TeamState(panthersId, "Panthers", 500, new RoleCounts(2, 2, 3));
        TeamState royals = new TeamState(royalsId, "Royals", 700, new RoleCounts(4, 2, 1));
        TeamState titans = new TeamState(titansId, "Titans", 800, new RoleCounts(2, 4, 1));

        UUID aman = UUID.randomUUID();
        UUID dev = UUID.randomUUID();
        UUID sohail = UUID.randomUUID();
        UUID karan = UUID.randomUUID();
        List<Remaining> remaining = List.of(
                new Remaining(aman, "Aman", Role.BATSMAN, 500, null),
                new Remaining(dev, "Dev", Role.BOWLER, 500, null),
                new Remaining(sohail, "Sohail", Role.ALL_ROUNDER, 500, null),
                new Remaining(karan, "Karan", Role.ALL_ROUNDER, 800, "Gold"));

        AuctionState state = new AuctionState(limits, List.of(strikers, kings, warriors, panthers, royals, titans), remaining);
        return new Scenario(state, warriorsId, panthersId, royalsId, titansId, aman, dev, sohail, karan);
    }

    @Test
    public void AC_AUC_09_titansBidOnSohailBlockedBecauseKaranCouldThenGoToNoTeam() {
        Scenario sc = acRnd08Scenario();
        Feasibility result = AllocationSolver.checkAssignment(sc.state, sc.sohail, sc.titans, 500);
        assertThat(result.ok()).isFalse();
        assertThat(result.violation().message()).isEqualTo("Karan (Gold, 800) could then go to no team.");
    }

    @Test
    public void AC_RND_08_fullWorkedExample_everyNamedReasonBranch() {
        Scenario sc = acRnd08Scenario();
        AuctionState state = sc.state;

        // For Sohail: Panthers 500 is blocked - it would push Panthers' All-rounders past their maximum.
        Feasibility panthersOnSohail = AllocationSolver.checkAssignment(state, sc.sohail, sc.panthers, 500);
        assertThat(panthersOnSohail.ok()).isFalse();
        assertThat(panthersOnSohail.violation().message()).isEqualTo("Panthers would have 4 All-rounders (maximum 3).");

        // Titans 500 is blocked - Karan could then go to no team (already asserted in detail above).
        assertThat(AllocationSolver.checkAssignment(state, sc.sohail, sc.titans, 500).ok()).isFalse();

        // Royals 500 and Warriors 550 are both valid.
        assertThat(AllocationSolver.checkAssignment(state, sc.sohail, sc.royals, 500).ok()).isTrue();
        assertThat(AllocationSolver.checkAssignment(state, sc.sohail, sc.warriors, 550).ok()).isTrue();

        // Sohail is sold to Warriors for 550.
        state = state.with(sc.sohail, sc.warriors, 550);

        // Karan is now takeable only by Titans (Warriors full, Panthers AR-maxed, Royals' purse too short).
        assertThat(AllocationSolver.teamsThatCanTake(state, sc.karan)).containsExactly(sc.titans);
        state = state.with(sc.karan, sc.titans, 800);

        // For Dev: Panthers 500 is blocked - it would leave Aman (a Batsman) with no team (Royals are Bat-maxed).
        Feasibility panthersOnDev = AllocationSolver.checkAssignment(state, sc.dev, sc.panthers, 500);
        assertThat(panthersOnDev.ok()).isFalse();
        assertThat(panthersOnDev.violation().message()).isEqualTo("Aman (500) could then go to no team.");

        // Royals 500 wins for Dev.
        assertThat(AllocationSolver.checkAssignment(state, sc.dev, sc.royals, 500).ok()).isTrue();
        state = state.with(sc.dev, sc.royals, 500);

        // Aman is now takeable only by Panthers (every other team is full).
        assertThat(AllocationSolver.teamsThatCanTake(state, sc.aman)).containsExactly(sc.panthers);
        state = state.with(sc.aman, sc.panthers, 500);

        // Final squads: 48 sales, every squad full, every role limit met, no negative purse.
        assertThat(state.remaining()).isEmpty();
        assertThat(AllocationSolver.check(state).ok()).isTrue();
    }

    // --- 32 x 25 timing guard (P-40) -----------------------------------------------------------------

    @Test(timeOut = 10_000)
    public void timingGuard_32teamsBy25squad_completesWithinABudget() {
        // Role limits loose enough that no role is a scarce, tightly-binding resource (every class has
        // enough supply alone to fill any one team), so the search finds a witness without exhausting
        // the budget - this is the common case the budget shortcut is not meant to catch.
        Limits limits = new Limits(32, 25, new RoleLimit(0, 25), new RoleLimit(0, 25), new RoleLimit(0, 25));
        List<TeamState> teams = new ArrayList<>();
        for (int i = 0; i < 32; i++) {
            teams.add(new TeamState(UUID.randomUUID(), "Team" + i, 50_000, RoleCounts.ZERO));
        }
        List<Remaining> remaining = new ArrayList<>();
        // 32 x 10 Batsmen, 32 x 10 Bowlers, and All-rounders split across two ample price groups (base and Gold).
        for (int i = 0; i < 320; i++) {
            remaining.add(new Remaining(UUID.randomUUID(), "Bat" + i, Role.BATSMAN, 300, null));
        }
        for (int i = 0; i < 320; i++) {
            remaining.add(new Remaining(UUID.randomUUID(), "Bowl" + i, Role.BOWLER, 300, null));
        }
        for (int i = 0; i < 80; i++) {
            remaining.add(new Remaining(UUID.randomUUID(), "ARGold" + i, Role.ALL_ROUNDER, 1000, "Gold"));
        }
        for (int i = 0; i < 80; i++) {
            remaining.add(new Remaining(UUID.randomUUID(), "ARBase" + i, Role.ALL_ROUNDER, 300, null));
        }
        AuctionState state = new AuctionState(limits, teams, remaining);

        long start = System.nanoTime();
        Feasibility result = AllocationSolver.check(state);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        assertThat(result.ok()).isTrue();
        assertThat(elapsedMs).as("32x25 solver timing").isLessThan(9_000);
    }

    private static void assertValidAllocation(AuctionState s, Map<UUID, UUID> allocation) {
        Map<UUID, Remaining> byId = new HashMap<>();
        for (Remaining r : s.remaining()) {
            byId.put(r.applicantId(), r);
        }
        assertThat(allocation.keySet()).containsExactlyInAnyOrderElementsOf(byId.keySet());

        Map<UUID, List<Remaining>> byTeam = new HashMap<>();
        allocation.forEach((applicantId, teamId) ->
                byTeam.computeIfAbsent(teamId, k -> new ArrayList<>()).add(byId.get(applicantId)));

        for (TeamState t : s.teams()) {
            List<Remaining> assigned = byTeam.getOrDefault(t.id(), List.of());
            int placesLeft = s.limits().squadSize() - t.counts().total();
            assertThat(assigned).as(t.name() + " places filled").hasSize(placesLeft);
            RoleCounts counts = t.counts();
            int cost = 0;
            for (Remaining r : assigned) {
                counts = counts.plus(r.role());
                cost += r.price();
            }
            assertThat(cost).as(t.name() + " cost within purse").isLessThanOrEqualTo(t.pointsLeft());
            for (Role r : Role.values()) {
                assertThat(counts.of(r)).as(t.name() + " " + r + " within limits")
                        .isBetween(s.limits().of(r).min(), s.limits().of(r).max());
            }
        }
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/auction/rules/Auction800PlayerLoadTest.java -->
### `app/src/test/java/com/bolibazz/auction/rules/Auction800PlayerLoadTest.java`
```java
package com.bolibazz.auction.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.auction.rules.AllocationSolver.Feasibility;
import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.auction.rules.AuctionState.TeamState;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import org.testng.annotations.Test;

/**
 * C-63 / P-40: 800-player (32 teams x 25 squad) auction load and solver throughput test covering
 * initial feasibility, Round 1 bid-feasibility checks, Round 2 teamsThatCanTake scans, and
 * Round 2 final random valid-allocation draw.
 */
public class Auction800PlayerLoadTest {

    private static final int TEAM_COUNT = 32;
    private static final int SQUAD_SIZE = 25;
    private static final int TOTAL_PLAYERS = TEAM_COUNT * SQUAD_SIZE; // 800

    @Test(timeOut = 30_000)
    public void C63_P40_800PlayerRound1AndRound2AllocationThroughput() {
        Limits limits = new Limits(TEAM_COUNT, SQUAD_SIZE,
                new RoleLimit(0, 25), new RoleLimit(0, 25), new RoleLimit(0, 25));

        List<TeamState> teams = new ArrayList<>(TEAM_COUNT);
        for (int i = 0; i < TEAM_COUNT; i++) {
            teams.add(new TeamState(UUID.randomUUID(), "Team-" + i, 50_000, RoleCounts.ZERO));
        }

        List<Remaining> pool = new ArrayList<>(TOTAL_PLAYERS);
        // 320 Batsmen, 320 Bowlers, 80 Gold All-rounders, 80 Base All-rounders = 800 players.
        for (int i = 0; i < 320; i++) {
            pool.add(new Remaining(UUID.randomUUID(), "Bat-" + i, Role.BATSMAN, 300, null));
        }
        for (int i = 0; i < 320; i++) {
            pool.add(new Remaining(UUID.randomUUID(), "Bowl-" + i, Role.BOWLER, 300, null));
        }
        for (int i = 0; i < 80; i++) {
            pool.add(new Remaining(UUID.randomUUID(), "AR-Gold-" + i, Role.ALL_ROUNDER, 1000, "Gold"));
        }
        for (int i = 0; i < 80; i++) {
            pool.add(new Remaining(UUID.randomUUID(), "AR-Base-" + i, Role.ALL_ROUNDER, 300, null));
        }

        AuctionState state = new AuctionState(limits, teams, pool);

        long t0 = System.nanoTime();
        Feasibility initialCheck = AllocationSolver.check(state);
        long initialMs = (System.nanoTime() - t0) / 1_000_000;
        assertThat(initialCheck.ok()).isTrue();

        // Round 1: simulate 400 bids + sales across 32 teams (keeping remaining 400 for Round 2).
        // Distribute ~12-13 players per team with balanced roles so Round 2 remains feasible.
        long r1Start = System.nanoTime();
        int r1Checks = 0;
        int r1Sold = 0;
        List<Remaining> round1Order = new ArrayList<>(pool);
        // Interleave roles across teams: 5 Bat, 5 Bowl, 2 AR per team = 384, plus 16 more = 400.
        for (int i = 0; i < 400; i++) {
            Remaining candidate = round1Order.get((i * 7) % TOTAL_PLAYERS);
            UUID candidateId = candidate.applicantId();
            Remaining player = state.remaining().stream().anyMatch(r -> r.applicantId().equals(candidateId))
                    ? candidate
                    : state.remaining().get(0);
            TeamState target = state.teams().get(i % TEAM_COUNT);
            int bidPrice = player.price() + ((i % 3) * 100);
            Feasibility f = AllocationSolver.checkAssignment(state, player.applicantId(), target.id(), bidPrice);
            r1Checks++;
            if (f.ok()) {
                state = state.with(player.applicantId(), target.id(), bidPrice);
                r1Sold++;
            } else {
                // Fallback to any feasible team if the round-robin team hit a role/purse bound
                List<UUID> eligible = AllocationSolver.teamsThatCanTake(state, player.applicantId());
                assertThat(eligible).isNotEmpty();
                state = state.with(player.applicantId(), eligible.get(0), player.price());
                r1Sold++;
            }
        }
        long r1Ms = (System.nanoTime() - r1Start) / 1_000_000;
        assertThat(r1Sold).isEqualTo(400);
        assertThat(state.remaining()).hasSize(400);

        // Round 2: scan 64 pending players with teamsThatCanTake (simulating auto-assign loop checks).
        long r2ScanStart = System.nanoTime();
        int scanCount = 64;
        for (int i = 0; i < scanCount; i++) {
            UUID applicantId = state.remaining().get(i).applicantId();
            List<UUID> canTake = AllocationSolver.teamsThatCanTake(state, applicantId);
            assertThat(canTake).isNotEmpty();
        }
        long r2ScanMs = (System.nanoTime() - r2ScanStart) / 1_000_000;

        // Round 2 final random valid-allocation draw on the remaining 400 players.
        long r2DrawStart = System.nanoTime();
        Optional<Map<UUID, UUID>> finalDraw = AllocationSolver.randomAllocation(state, new Random(42));
        long r2DrawMs = (System.nanoTime() - r2DrawStart) / 1_000_000;
        assertThat(finalDraw).isPresent();
        assertValidFinalAllocation(state, finalDraw.get());

        long totalMs = (System.nanoTime() - t0) / 1_000_000;
        System.out.printf(
                "[LOAD-800-UNIT] initialCheck=%dms, r1Checks=%d (%dms), r2TeamsThatCanTake(%d)=%dms, r2RandomDraw(400)=%dms, total=%dms%n",
                initialMs, r1Checks, r1Ms, scanCount, r2ScanMs, r2DrawMs, totalMs);

        assertThat(totalMs).as("800-player full Round 1 + Round 2 solver load").isLessThan(15_000L);
    }

    private static void assertValidFinalAllocation(AuctionState s, Map<UUID, UUID> allocation) {
        Map<UUID, Remaining> byId = new HashMap<>();
        for (Remaining r : s.remaining()) {
            byId.put(r.applicantId(), r);
        }
        assertThat(allocation.keySet()).containsExactlyInAnyOrderElementsOf(byId.keySet());

        Map<UUID, List<Remaining>> byTeam = new HashMap<>();
        allocation.forEach((applicantId, teamId) ->
                byTeam.computeIfAbsent(teamId, k -> new ArrayList<>()).add(byId.get(applicantId)));

        for (TeamState t : s.teams()) {
            List<Remaining> assigned = byTeam.getOrDefault(t.id(), List.of());
            int placesLeft = s.limits().squadSize() - t.counts().total();
            assertThat(assigned).as(t.name() + " places filled").hasSize(placesLeft);
            RoleCounts counts = t.counts();
            int cost = 0;
            for (Remaining r : assigned) {
                counts = counts.plus(r.role());
                cost += r.price();
            }
            assertThat(cost).as(t.name() + " cost within purse").isLessThanOrEqualTo(t.pointsLeft());
            for (Role r : Role.values()) {
                assertThat(counts.of(r)).as(t.name() + " " + r + " within limits")
                        .isBetween(s.limits().of(r).min(), s.limits().of(r).max());
            }
        }
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/auction/rules/BidRulesTest.java -->
### `app/src/test/java/com/bolibazz/auction/rules/BidRulesTest.java`
```java
package com.bolibazz.auction.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.auction.rules.AuctionState.TeamState;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit;
import com.bolibazz.shared.Violation;
import java.util.Optional;
import java.util.UUID;
import org.testng.annotations.Test;

/** BR-AUC-02/03/04, exact acceptance-criteria messages (TestNG, P-38). */
public class BidRulesTest {

    private static final Limits LIMITS =
            new Limits(6, 8, new RoleLimit(2, 4), new RoleLimit(2, 4), new RoleLimit(1, 3));

    @Test
    public void AC_AUC_01_openingBidBelowBasePriceIsBlocked_atOrAboveIsAccepted() {
        Optional<Violation> blocked = BidRules.minimum(450, 500, null, 50);
        assertThat(blocked).isPresent();
        assertThat(blocked.get().code()).isEqualTo("BID_BELOW_MINIMUM");
        assertThat(blocked.get().message()).isEqualTo("Next valid bid is 500.");

        assertThat(BidRules.minimum(500, 500, null, 50)).isEmpty();
    }

    @Test
    public void AC_AUC_02_bidBelowHighestPlusIncrementIsBlocked_exactIncrementIsAccepted() {
        Optional<Violation> blocked = BidRules.minimum(520, 500, 500, 50);
        assertThat(blocked).isPresent();
        assertThat(blocked.get().code()).isEqualTo("BID_BELOW_MINIMUM");
        assertThat(blocked.get().message()).isEqualTo("Next valid bid is 550.");

        assertThat(BidRules.minimum(550, 500, 500, 50)).isEmpty();
    }

    @Test
    public void AC_AUC_03_marqueeGroupOpeningBidBelowGroupPriceIsBlocked() {
        // "Marquee" group price of 1,000 is passed as openingPrice; no bid yet.
        Optional<Violation> blocked = BidRules.minimum(900, 1000, null, 50);
        assertThat(blocked).isPresent();
        assertThat(blocked.get().code()).isEqualTo("BID_BELOW_MINIMUM");
        assertThat(blocked.get().message()).isEqualTo("Next valid bid is 1000.");

        assertThat(BidRules.minimum(1000, 1000, null, 50)).isEmpty();
    }

    @Test
    public void AC_AUC_05_bidOnARoleAlreadyAtItsMaximumIsBlockedWithTheRoleReason() {
        TeamState kings = new TeamState(UUID.randomUUID(), "Kings", 1000, new RoleCounts(2, 4, 1));
        Optional<Violation> blocked = BidRules.teamFit(kings, Role.BOWLER, 500, LIMITS);
        assertThat(blocked).isPresent();
        assertThat(blocked.get().code()).isEqualTo("ROLE_MAXIMUM");
        assertThat(blocked.get().message()).isEqualTo("Kings already have 4 Bowlers (maximum 4).");
    }

    @Test
    public void teamFit_squadFullIsBlockedBeforeRoleOrPurseChecks() {
        TeamState kings = new TeamState(UUID.randomUUID(), "Kings", 1000, new RoleCounts(4, 3, 1));
        Optional<Violation> blocked = BidRules.teamFit(kings, Role.BOWLER, 500, LIMITS);
        assertThat(blocked).isPresent();
        assertThat(blocked.get().code()).isEqualTo("TEAM_FULL");
        assertThat(blocked.get().message()).isEqualTo("Kings squad is full (8 of 8).");
    }

    @Test
    public void teamFit_amountAbovePointsLeftIsBlocked() {
        TeamState kings = new TeamState(UUID.randomUUID(), "Kings", 400, new RoleCounts(2, 2, 1));
        Optional<Violation> blocked = BidRules.teamFit(kings, Role.BATSMAN, 500, LIMITS);
        assertThat(blocked).isPresent();
        assertThat(blocked.get().code()).isEqualTo("PURSE_EXCEEDED");
        assertThat(blocked.get().message()).isEqualTo("Kings have only 400 points.");
    }

    @Test
    public void teamFit_withinEveryLimitIsAccepted() {
        TeamState kings = new TeamState(UUID.randomUUID(), "Kings", 1000, new RoleCounts(2, 2, 1));
        assertThat(BidRules.teamFit(kings, Role.BATSMAN, 500, LIMITS)).isEmpty();
    }
}
```
