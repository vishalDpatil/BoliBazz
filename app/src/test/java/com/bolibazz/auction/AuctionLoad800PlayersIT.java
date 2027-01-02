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
        // Seed 10 price groups so each (role, basePrice) has <= 32 players across 32 teams (C-78).
        UUID[] pgIds = new UUID[10];
        for (int g = 0; g < 10; g++) {
            pgIds[g] = UUID.randomUUID();
            jdbc.sql("INSERT INTO price_group (id, tournament_id, name, price) VALUES (:id, :tid, :name, :price)")
                    .param("id", pgIds[g])
                    .param("tid", tid)
                    .param("name", "Tier " + (g + 1))
                    .param("price", 300 + g * 100)
                    .update();
        }
        long seedStart = System.nanoTime();
        for (int i = 0; i < TOTAL_PLAYERS; i++) {
            String role = i < 320 ? "BATSMAN" : (i < 640 ? "BOWLER" : "ALL_ROUNDER");
            int roleIdx = i < 320 ? i : (i < 640 ? i - 320 : i - 640);
            UUID pgId = pgIds[roleIdx / 32];
            boolean bat = !"BOWLER".equals(role);
            boolean bowl = !"BATSMAN".equals(role);
            jdbc.sql("""
                    INSERT INTO applicant (
                        id, tournament_id, name, phone, declared_batting, declared_bowling,
                        submitted_by, status, payment_verified_at, payment_verified_by,
                        approved_role, price_group_id, approved_at, approved_by
                    ) VALUES (
                        :id, :tid, :name, '9000000000', :bat, :bowl,
                        'SELF', 'APPROVED', now(), :by,
                        :role, :pgId, now(), :by
                    )""")
                    .param("id", UUID.randomUUID())
                    .param("tid", tid)
                    .param("name", "Player " + i)
                    .param("bat", bat)
                    .param("bowl", bowl)
                    .param("by", org.id())
                    .param("role", role)
                    .param("pgId", pgId)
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
                List<UUID> eligible = new ArrayList<>();
                for (JsonNode t : state.get("teams")) {
                    if (t.get("blockedCode").isNull()) {
                        eligible.add(UUID.fromString(t.get("teamId").asString()));
                    }
                }
                assertThat(eligible.size()).isGreaterThanOrEqualTo(2);
                UUID teamA = eligible.get(0);
                UUID teamB = eligible.get(1);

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
