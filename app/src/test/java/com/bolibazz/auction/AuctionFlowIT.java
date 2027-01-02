package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC_RND_01/02/03, AC_AUC_07/08/10, AC_RND_06 (P-38: TestNG, module 3). */
public class AuctionFlowIT extends AuctionTestSupport {

    @Test
    public void AC_RND_01_randomSetAndPlayerDrawOpensALotAtTheRightPrice() {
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
    public void AC_RND_02_onlyUnsoldSetsReopenAndAllFortyEightPlayersHaveValidSquads() {
        Organizer organizer = newOrganizer("rnd02");
        ApiClient api = organizer.api();
        UUID tid = createTournament(api, "Six Team Second Round Cup");
        UUID[] pgIds = new UUID[3];
        for (int g = 0; g < 3; g++) {
            pgIds[g] = UUID.randomUUID();
            jdbc.sql("INSERT INTO price_group (id, tournament_id, name, price) VALUES (:id, :tid, :name, :price)")
                    .param("id", pgIds[g]).param("tid", tid).param("name", "Tier " + (g + 1)).param("price", 500 + g * 100)
                    .update();
        }
        Set<UUID> approved = new HashSet<>();
        for (String role : List.of("BATSMAN", "BOWLER", "ALL_ROUNDER")) {
            for (int i = 1; i <= 16; i++) {
                UUID id = approvedPlayer(api, tid, role + " " + i, role,
                        !role.equals("BOWLER"), !role.equals("BATSMAN"));
                jdbc.sql("UPDATE applicant SET price_group_id = :pg WHERE id = :id")
                        .param("pg", pgIds[(i - 1) / 6]).param("id", id).update();
                approved.add(id);
            }
        }

        // With e02139b's auction flow, UNSOLD lots restart in the same (role, basePrice) group inside Round 1.
        Set<UUID> leftUnsoldOnce = new HashSet<>();
        Set<UUID> reopened = new HashSet<>();
        JsonNode state = start(api, tid);
        for (int draw = 0; draw < 120; draw++) {
            state = nextUntilLotOrFinished(api, tid, state);
            if ("FINISHED".equals(state.get("status").asString())) {
                break;
            }
            JsonNode lot = state.get("lot");
            assertThat(lot.isNull()).as("lot at draw %d", draw + 1).isFalse();
            UUID lotId = UUID.fromString(lot.get("lotId").asString());
            UUID playerId = UUID.fromString(lot.get("applicantId").asString());
            if (leftUnsoldOnce.size() < 2 && leftUnsoldOnce.add(playerId)) {
                state = close(api, tid, lotId, state.get("version").asInt()).get("state");
                continue;
            }
            if (leftUnsoldOnce.contains(playerId)) {
                reopened.add(playerId);
            }
            JsonNode team = firstEligibleTeam(state);
            assertThat(team).as("eligible team at draw %d (%s)", draw + 1, lot.get("role").asString()).isNotNull();
            state = bid(api, tid, lotId, UUID.fromString(team.get("teamId").asString()),
                    lot.get("nextValidBid").asInt(), state.get("version").asInt()).expect(201).json();
            state = close(api, tid, lotId, state.get("version").asInt()).get("state");
        }
        state = nextUntilLotOrFinished(api, tid, state);
        assertThat(state.get("status").asString()).isEqualTo("FINISHED");
        assertThat(reopened).hasSize(2);

        assertThat(state.get("teams")).hasSize(6).allSatisfy(team -> {
            assertThat(team.get("filled").asInt()).isEqualTo(8);
            assertThat(team.get("pointsLeft").asInt()).isGreaterThan(0);
            assertThat(team.get("roleCounts").get("BATSMAN").asInt()).isBetween(2, 4);
            assertThat(team.get("roleCounts").get("BOWLER").asInt()).isBetween(2, 4);
            assertThat(team.get("roleCounts").get("ALL_ROUNDER").asInt()).isBetween(1, 3);
        });
        List<UUID> sold = jdbc.sql("SELECT applicant_id FROM squad_member WHERE tournament_id = :tid")
                .param("tid", tid).query(UUID.class).list();
        assertThat(sold).hasSize(48).containsExactlyInAnyOrderElementsOf(approved);
    }

    @Test
    public void AC_RND_03_aPendingPlayerIsAutomaticallySoldWhenTheOtherTeamFillsItsLastPlace() {
        MiniAuction mini = setupMiniAuction("rnd03");
        ApiClient api = mini.organizer().api();
        UUID tid = mini.tid();
        JsonNode state = start(api, tid);
        // With e02139b's auction flow, an UNSOLD lot restarts inside Round 1 until an eligible team buys it.
        boolean leftUnsoldOnce = false;
        UUID unsoldApplicantId = null;
        boolean unsoldReopened = false;
        for (int draw = 0; draw < 12; draw++) {
            state = nextUntilLotOrFinished(api, tid, state);
            if ("FINISHED".equals(state.get("status").asString())) {
                break;
            }
            JsonNode lot = state.get("lot");
            UUID lotId = UUID.fromString(lot.get("lotId").asString());
            UUID applicantId = UUID.fromString(lot.get("applicantId").asString());
            if (!leftUnsoldOnce) {
                leftUnsoldOnce = true;
                unsoldApplicantId = applicantId;
                state = close(api, tid, lotId, state.get("version").asInt()).get("state");
                continue;
            }
            if (applicantId.equals(unsoldApplicantId)) {
                unsoldReopened = true;
            }
            JsonNode eligible = firstEligibleTeam(state);
            assertThat(eligible).isNotNull();
            state = bid(api, tid, lotId, UUID.fromString(eligible.get("teamId").asString()),
                    lot.get("nextValidBid").asInt(), state.get("version").asInt()).expect(201).json();
            state = close(api, tid, lotId, state.get("version").asInt()).get("state");
        }
        assertThat(unsoldReopened).isTrue();
        assertThat(nextUntilLotOrFinished(api, tid, state).get("status").asString()).isEqualTo("FINISHED");
        assertThat(state.get("teams")).hasSize(2).allSatisfy(team -> assertThat(team.get("filled").asInt()).isEqualTo(2));
    }

    private static boolean isEligible(JsonNode state, UUID teamId) {
        for (JsonNode t : state.get("teams")) {
            if (t.get("teamId").asString().equals(teamId.toString())) {
                return t.get("blockedCode").isNull();
            }
        }
        return false;
    }

    private JsonNode firstEligibleTeam(JsonNode state) {
        for (JsonNode team : state.get("teams")) {
            if (team.get("blockedCode").isNull()) {
                return team;
            }
        }
        throw new AssertionError("No eligible bidder for " + state.get("lot"));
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

        // Win one lot for team A, then advance until a lot is blocked for team A (TEAM_FULL or CATEGORY_PRICE_TAKEN).
        JsonNode teamAView = null;
        for (int i = 0; i < 6; i++) {
            UUID lotId = UUID.fromString(state.get("lot").get("lotId").asString());
            JsonNode candidateA = null;
            for (JsonNode t : state.get("teams")) {
                if (t.get("teamId").asString().equals(teamA.toString())) candidateA = t;
            }
            if (candidateA != null && !candidateA.get("blockedCode").isNull()) {
                teamAView = candidateA;
                break;
            }
            bid(api, m.tid(), lotId, teamA, state.get("lot").get("nextValidBid").asInt(), state.get("version").asInt()).expect(201);
            JsonNode afterBid = api.get("/api/v1/tournaments/" + m.tid() + "/auction").json();
            JsonNode afterClose = close(api, m.tid(), lotId, afterBid.get("version").asInt());
            state = nextUntilLotOrFinished(api, m.tid(), afterClose.get("state"));
        }

        assertThat(teamAView).isNotNull();
        String expectedCode = teamAView.get("blockedCode").asString();
        assertThat(expectedCode).isIn("TEAM_FULL", "CATEGORY_PRICE_TAKEN", "ALLOCATION_INFEASIBLE");

        // The real bid endpoint agrees: a tap on team A for this lot is blocked for the same reason.
        UUID lotId = UUID.fromString(state.get("lot").get("lotId").asString());
        ApiClient.Response blocked = bid(api, m.tid(), lotId, teamA, state.get("lot").get("nextValidBid").asInt(),
                state.get("version").asInt());
        assertThat(blocked.status()).isEqualTo(422);
        assertThat(blocked.code()).isEqualTo(expectedCode);
    }

    @Test
    public void auction404sForAnotherOrganizersTournament() {
        MiniAuction mine = setupMiniAuction("iso-a");
        MiniAuction theirs = setupMiniAuction("iso-b");
        ApiClient.Response r = mine.organizer().api().get("/api/v1/tournaments/" + theirs.tid() + "/auction");
        assertThat(r.status()).isEqualTo(404);
    }
}
