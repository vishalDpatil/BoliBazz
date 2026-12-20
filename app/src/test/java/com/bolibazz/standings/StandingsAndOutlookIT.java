package com.bolibazz.standings;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.ScoringTestSupport;
import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC-STD-05/06, AC-QUA-01/02/06, E-37, E-49, E-51. */
public class StandingsAndOutlookIT extends ScoringTestSupport {

    @Test
    public void AC_STD_05_06_AC_QUA_01_detailedStandingsDrawAndOutlookLifecycle() {
        // 3-team LEAGUE_PLAYOFFS (TOP2): 3 league matches (threshold 50% -> activates at 2nd Official match).
        MiniFixtures m = setup("stdit", "LEAGUE_PLAYOFFS", 3, "SINGLE", "TOP2", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        String code = viewerCode(api, m.tid());

        JsonNode allFixtures = listFixtures(api, m.tid());
        List<JsonNode> leagueFixtures = new ArrayList<>();
        JsonNode playoffFinal = null;
        for (JsonNode f : allFixtures) {
            if ("LEAGUE".equals(f.get("stage").asString())) {
                leagueFixtures.add(f);
            } else if ("PLAYOFF".equals(f.get("stage").asString())) {
                playoffFinal = f;
            }
        }
        assertThat(leagueFixtures).hasSize(3);
        assertThat(playoffFinal).isNotNull();

        // Match 1: home wins 2-0 (both teams finish with 1 legal ball/2 runs vs 0).
        playAndConfirmMatch(api, m.tid(), leagueFixtures.get(0), true);
        // Before 2nd Official match: outlook inactive (1 of 3 < ceil(3*0.5)=2).
        JsonNode outlook1 = anonymous().get("/api/v1/viewer/" + code + "/outlook").expect(200).json();
        assertThat(outlook1.get("active").asBoolean()).isFalse();

        // Match 2: walkover via scoring endpoint -> now 2 of 3 Official -> outlook active!
        JsonNode f2 = leagueFixtures.get(1);
        UUID f2Id = UUID.fromString(f2.get("id").asString());
        UUID f2Home = UUID.fromString(f2.get("homeTeam").get("teamId").asString());
        UUID f2Away = UUID.fromString(f2.get("awayTeam").get("teamId").asString());
        int f2v = lineup(api, m.tid(), f2Id, f2Home, f2.get("version").asInt());
        f2v = lineup(api, m.tid(), f2Id, f2Away, f2v);
        api.post("/api/v1/tournaments/" + m.tid() + "/matches/" + f2Id + "/scoring/walkover",
                "{\"presentTeamId\":\"" + f2Home + "\",\"reason\":\"Team absent\"}",
                "If-Match", String.valueOf(f2v)).expect(200);
        // Trigger Official processing on scoring side if walkover used fixture endpoint: check outlook!
        JsonNode outlook2 = api.get("/api/v1/tournaments/" + m.tid() + "/outlook").expect(200).json();
        assertThat(outlook2.get("active").asBoolean()).isTrue();
        assertThat(outlook2.get("teams")).hasSize(3);

        // Detailed standings has per-match NRR details (AC-STD-06)
        JsonNode detail = anonymous().get("/api/v1/viewer/" + code + "/standings/detail").expect(200).json();
        assertThat(detail.get("rows")).hasSize(3);
        boolean hasDetails = false;
        for (JsonNode row : detail.get("rows")) {
            if (!row.get("nrrDetails").isEmpty()) {
                hasDetails = true;
            }
        }
        assertThat(hasDetails).isTrue();
    }

    @Test
    public void AC_STD_05_E51_levelTeamsBlockPlayoffFillUntilDrawRecorded() {
        // 3 teams: A beats B (10-0), C beats A (10-0), B beats C (10-0) -> all 3 teams identical (2 pts, 1 W, NRR 0)!
        // Wait: with 2 overs/2 players, we can simply give every match a walkover in a cycle A>B, B>C, C>A!
        // All 3 teams have 2 pts, 1 W, 1 L, NRR 0.00, 1-1 H2H -> level on EVERY criterion!
        MiniFixtures m = setup("draw", "LEAGUE_PLAYOFFS", 3, "SINGLE", "TOP2", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());

        List<JsonNode> league = new ArrayList<>();
        for (JsonNode f : listFixtures(api, m.tid())) {
            if ("LEAGUE".equals(f.get("stage").asString())) {
                league.add(f);
            }
        }
        // Explicit 3-cycle so each team wins 1 walkover (T0>T1, T1>T2, T2>T0) -> all 3 teams level on every criterion!
        UUID t0 = m.teamIds().get(0);
        UUID t1 = m.teamIds().get(1);
        UUID t2 = m.teamIds().get(2);
        for (JsonNode f : league) {
            UUID mid = UUID.fromString(f.get("id").asString());
            UUID home = UUID.fromString(f.get("homeTeam").get("teamId").asString());
            UUID away = UUID.fromString(f.get("awayTeam").get("teamId").asString());
            UUID winner;
            if ((home.equals(t0) && away.equals(t1)) || (home.equals(t1) && away.equals(t0))) {
                winner = t0;
            } else if ((home.equals(t1) && away.equals(t2)) || (home.equals(t2) && away.equals(t1))) {
                winner = t1;
            } else {
                winner = t2;
            }
            lineup(api, m.tid(), mid, home, f.get("version").asInt());
            JsonNode afterHome = api.get("/api/v1/tournaments/" + m.tid() + "/fixtures").expect(200).json();
            int ver = versionOf(afterHome, mid);
            lineup(api, m.tid(), mid, away, ver);
            ver = versionOf(api.get("/api/v1/tournaments/" + m.tid() + "/fixtures").expect(200).json(), mid);
            api.post("/api/v1/tournaments/" + m.tid() + "/matches/" + mid + "/scoring/walkover",
                    "{\"presentTeamId\":\"" + winner + "\",\"reason\":\"Absent\"}",
                    "If-Match", String.valueOf(ver)).expect(200);
        }

        // Playoff Final must NOT be filled yet because all 3 teams are tied at 2 pts on every criterion.
        JsonNode detailBefore = api.get("/api/v1/tournaments/" + m.tid() + "/standings/detail").expect(200).json();
        assertThat(detailBefore.get("hasUnresolvedCutoffTie").asBoolean()).isTrue();
        assertThat(detailBefore.get("unresolvedTiedGroups")).hasSize(1);
        JsonNode finalBefore = findPlayoff(listFixtures(api, m.tid()), "Final");
        assertThat(finalBefore.get("homeTeam").isNull()).isTrue();

        // Record the random draw -> playoff Final is now filled!
        JsonNode group = detailBefore.get("unresolvedTiedGroups").get(0);
        String key = group.get("tiedGroupKey").asString();
        JsonNode ids = group.get("teamIds");
        String body = "{\"tiedGroupKey\":\"" + key + "\",\"orderedTeamIds\":[\""
                + ids.get(0).asString() + "\",\"" + ids.get(1).asString() + "\",\"" + ids.get(2).asString()
                + "\"],\"reason\":\"Coin toss\"}";
        JsonNode detailAfter = api.post("/api/v1/tournaments/" + m.tid() + "/standings/draw", body).expect(200).json();
        assertThat(detailAfter.get("hasUnresolvedCutoffTie").asBoolean()).isFalse();

        JsonNode finalAfter = findPlayoff(listFixtures(api, m.tid()), "Final");
        assertThat(finalAfter.get("homeTeam").isNull()).isFalse();
        assertThat(finalAfter.get("awayTeam").isNull()).isFalse();
    }

    private void playAndConfirmMatch(ApiClient api, UUID tid, JsonNode f, boolean homeWins) {
        UUID matchId = UUID.fromString(f.get("id").asString());
        UUID home = UUID.fromString(f.get("homeTeam").get("teamId").asString());
        UUID away = UUID.fromString(f.get("awayTeam").get("teamId").asString());
        int v = lineup(api, tid, matchId, home, f.get("version").asInt());
        v = lineup(api, tid, matchId, away, v);
        String base = "/api/v1/tournaments/" + tid + "/matches/" + matchId + "/scoring";
        JsonNode afterToss = toss(api, base, home, "BAT", v);
        List<UUID> homePlayers = rosterIds(api, base, home);
        List<UUID> awayPlayers = rosterIds(api, base, away);

        // Innings 1: home scores 1 (if homeWins) or 2 (if !homeWins)
        ball(api, base, 1, homeWins ? "TWO" : "ONE", awayPlayers.get(0), homePlayers.get(0), homePlayers.get(1));
        JsonNode afterInn1 = api.post(base + "/end-innings", "{}", "If-Match",
                String.valueOf(api.get(base).expect(200).json().get("version").asInt())).expect(200).json();
        // Innings 2: away scores 1 (if homeWins -> loses) or 2 (if !homeWins -> wins)
        ball(api, base, 1, homeWins ? "ONE" : "TWO", homePlayers.get(0), awayPlayers.get(0), awayPlayers.get(1));
        JsonNode submitted = api.post(base + "/submit", "{}", "If-Match",
                String.valueOf(api.get(base).expect(200).json().get("version").asInt())).expect(200).json();
        api.post(base + "/confirm", "{}", "If-Match", String.valueOf(submitted.get("version").asInt())).expect(200);
    }

    private int lineup(ApiClient api, UUID tid, UUID matchId, UUID teamId, int version) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId
                + "/lineups/" + teamId + "/eligible-players").expect(200).json();
        List<String> ids = new ArrayList<>();
        eligible.forEach(p -> ids.add(p.get("squadMemberId").asString()));
        JsonNode res = api.post("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId,
                "{\"squadMemberIds\":[\"" + String.join("\",\"", ids) + "\"]}",
                "If-Match", String.valueOf(version)).expect(200).json();
        return res.get("match").get("version").asInt();
    }

    private List<UUID> rosterIds(ApiClient api, String base, UUID teamId) {
        JsonNode r = api.get(base + "/roster").expect(200).json();
        List<UUID> out = new ArrayList<>();
        for (JsonNode p : r) {
            if (teamId.toString().equals(p.get("teamId").asString())) {
                out.add(UUID.fromString(p.get("squadMemberId").asString()));
            }
        }
        return out;
    }

    private static int versionOf(JsonNode list, UUID matchId) {
        for (JsonNode f : list) {
            if (matchId.toString().equals(f.get("id").asString())) {
                return f.get("version").asInt();
            }
        }
        throw new AssertionError("Match not found");
    }

    private static JsonNode findPlayoff(JsonNode list, String slot) {
        for (JsonNode f : list) {
            if ("PLAYOFF".equals(f.get("stage").asString()) && slot.equals(f.get("slotLabel").asString())) {
                return f;
            }
        }
        throw new AssertionError("Playoff slot not found: " + slot);
    }
}
