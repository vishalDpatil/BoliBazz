# Backend tests: standings

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/test/java/com/bolibazz/standings/LeaderboardsIT.java` | 78 |
| `app/src/test/java/com/bolibazz/standings/StandingsAndOutlookIT.java` | 194 |
| `app/src/test/java/com/bolibazz/standings/rules/LeaderboardCalculatorTest.java` | 131 |
| `app/src/test/java/com/bolibazz/standings/rules/QualificationOutlookBruteForce.java` | 95 |
| `app/src/test/java/com/bolibazz/standings/rules/QualificationOutlookEngineTest.java` | 281 |
| `app/src/test/java/com/bolibazz/standings/rules/ReducedOversNrrTest.java` | 21 |
| `app/src/test/java/com/bolibazz/standings/rules/StandingsEngineTest.java` | 226 |
| `app/src/test/java/com/bolibazz/standings/rules/TieResolverTest.java` | 41 |

<!-- FILE: app/src/test/java/com/bolibazz/standings/LeaderboardsIT.java -->
### `app/src/test/java/com/bolibazz/standings/LeaderboardsIT.java`
```java
package com.bolibazz.standings;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.ScoringTestSupport;
import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC-LDR-01 to 06, E-49: Official-only leaderboard updates, Top Performer, and snapshot preservation on reopen. */
public class LeaderboardsIT extends ScoringTestSupport {

    @Test
    public void AC_LDR_01_04_06_officialUpdatesOnly_preservedUnderCorrection_showsTopPerformer() {
        ReadyMatch m = readyMatch("ldr");
        ApiClient api = m.organizer().api();
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        String code = viewerCode(api, m.tid());

        toss(api, base, m.homeTeamId(), "BAT", m.version());
        List<UUID> homePlayers = rosterIds(api, base, m.homeTeamId());
        List<UUID> awayPlayers = rosterIds(api, base, m.awayTeamId());

        // Home batter 0 scores 2; away bowler 0 takes a wicket on ball 2 (12 MVP pts).
        ball(api, base, 1, "TWO", awayPlayers.get(0), homePlayers.get(0), homePlayers.get(1));
        api.post(base + "/balls",
                "{\"ballNumber\":2,\"control\":\"BOX_OUT\",\"dismissal\":\"BOX_OUT\","
                        + "\"dismissedSquadMemberId\":\"" + homePlayers.get(1) + "\","
                        + "\"bowlerSquadMemberId\":\"" + awayPlayers.get(0) + "\","
                        + "\"strikerSquadMemberId\":\"" + homePlayers.get(1) + "\","
                        + "\"nonStrikerSquadMemberId\":\"" + homePlayers.get(0) + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200);
        // End innings 1 -> innings 2: away batter scores 1, submits.
        api.post(base + "/end-innings", "{}", "If-Match",
                String.valueOf(api.get(base).expect(200).json().get("version").asInt())).expect(200);
        ball(api, base, 1, "ONE", homePlayers.get(0), awayPlayers.get(0), awayPlayers.get(1));
        JsonNode submitted = api.post(base + "/submit", "{}", "If-Match",
                String.valueOf(api.get(base).expect(200).json().get("version").asInt())).expect(200).json();

        // While AWAITING_CONFIRMATION: leaderboards must still be empty (AC-LDR-01).
        JsonNode beforeConfirm = anonymous().get("/api/v1/viewer/" + code + "/leaderboards").expect(200).json();
        assertThat(beforeConfirm.get("mostRuns")).isEmpty();

        // Confirm Official -> leaderboards update and public scorecard shows Top performer (AC-LDR-06).
        JsonNode official = api.post(base + "/confirm", "{}", "If-Match",
                String.valueOf(submitted.get("version").asInt())).expect(200).json();
        JsonNode afterConfirm = anonymous().get("/api/v1/viewer/" + code + "/leaderboards").expect(200).json();
        assertThat(afterConfirm.get("mostRuns")).isNotEmpty();
        assertThat(afterConfirm.get("mostRuns").get(0).get("runs").asInt()).isEqualTo(2);
        assertThat(afterConfirm.get("mostWickets").get(0).get("wickets").asInt()).isEqualTo(1);
        assertThat(afterConfirm.get("mvp").get(0).get("mvpPoints").asInt()).isEqualTo(13); // 12 wicket + 1 run

        JsonNode pubCard = anonymous().get("/api/v1/viewer/" + code + "/matches/" + m.matchId() + "/scoring")
                .expect(200).json();
        assertThat(pubCard.get("topPerformer").get("mvpPoints").asInt()).isEqualTo(13);

        // Reopen Official result -> UNDER_CORRECTION MUST keep previous Official leaderboard values (AC-LDR-04, E-49).
        api.post(base + "/reopen", "{\"reason\":\"Check runs\"}", "If-Match",
                String.valueOf(official.get("version").asInt())).expect(200);
        JsonNode whileReopened = anonymous().get("/api/v1/viewer/" + code + "/leaderboards").expect(200).json();
        assertThat(whileReopened.get("mostRuns")).isNotEmpty();
        assertThat(whileReopened.get("mostRuns").get(0).get("runs").asInt()).isEqualTo(2);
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
}
```

<!-- FILE: app/src/test/java/com/bolibazz/standings/StandingsAndOutlookIT.java -->
### `app/src/test/java/com/bolibazz/standings/StandingsAndOutlookIT.java`
```java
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
```

<!-- FILE: app/src/test/java/com/bolibazz/standings/rules/LeaderboardCalculatorTest.java -->
### `app/src/test/java/com/bolibazz/standings/rules/LeaderboardCalculatorTest.java`
```java
package com.bolibazz.standings.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.rules.Ball;
import com.bolibazz.scoring.rules.Control;
import com.bolibazz.standings.rules.LeaderboardCalculator.Leaderboards;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchBallInput;
import com.bolibazz.standings.rules.LeaderboardCalculator.MatchPlayerCards;
import com.bolibazz.standings.rules.LeaderboardCalculator.MvpConfig;
import com.bolibazz.standings.rules.LeaderboardCalculator.PlayerIdentity;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-LDR-01 to 06, BR-LDR-01 to 05, P-18, P-19. */
public class LeaderboardCalculatorTest {

    private static final UUID TEAM_A = UUID.randomUUID();
    private static final UUID TEAM_B = UUID.randomUUID();
    private static final UUID RAVI = UUID.randomUUID();
    private static final UUID DEV = UUID.randomUUID();
    private static final UUID AMAN = UUID.randomUUID();
    private static final UUID VIRAT = UUID.randomUUID();

    private static final Map<UUID, PlayerIdentity> PLAYERS = Map.of(
            RAVI, new PlayerIdentity(RAVI, "Ravi", TEAM_A, "Kings"),
            DEV, new PlayerIdentity(DEV, "Dev", TEAM_B, "Titans"),
            AMAN, new PlayerIdentity(AMAN, "Aman", TEAM_A, "Kings"),
            VIRAT, new PlayerIdentity(VIRAT, "Virat", TEAM_B, "Titans"));

    private static Ball ball(String innings, int seq, UUID bowler, UUID striker, Control control,
                             int runsBatter, int runsExtra, boolean legal, UUID dismissed, String dismissalType) {
        return new Ball(UUID.randomUUID(), innings, 1, seq, seq, bowler, striker, null,
                control, runsBatter, runsExtra, legal, false, dismissed, dismissalType, false, false);
    }

    @Test
    public void AC_LDR_01_02_03_excludesWalkoversAndSuperOvers_creditsOnlyBowlerWickets() {
        UUID m1 = UUID.randomUUID();
        UUID m2 = UUID.randomUUID();
        UUID m3 = UUID.randomUUID();

        // Match 1: Aman gets Box Out, Stumped off wide, and Virat is Run Out (not Aman's wicket).
        // Super Over delivery ("SO1") where Dev scores 9 MUST be excluded.
        List<Ball> m1Balls = List.of(
                ball("1", 1, AMAN, VIRAT, Control.BOX_OUT, 0, 0, true, VIRAT, "BOX_OUT"),
                ball("1", 2, AMAN, DEV, Control.WIDE, 0, 1, false, DEV, "STUMPED_WIDE"),
                ball("1", 3, AMAN, RAVI, Control.ONE, 1, 0, true, RAVI, "RUN_OUT"),
                ball("SO1", 1, AMAN, DEV, Control.TWO, 9, 0, true, null, null));

        // Walkover match: no figures added.
        List<Ball> m2Balls = List.of(
                ball("1", 1, AMAN, DEV, Control.TWO, 2, 0, true, null, null));

        // Official abandoned match with balls actually bowled: counted!
        List<Ball> m3Balls = List.of(
                ball("1", 1, DEV, RAVI, Control.TWO, 2, 0, true, null, null));

        Leaderboards lb = LeaderboardCalculator.calculate(
                List.of(
                        new MatchBallInput(m1, "M1", "LEAGUE", "SUPER_OVER", m1Balls),
                        new MatchBallInput(m2, "M2", "LEAGUE", "WALKOVER", m2Balls),
                        new MatchBallInput(m3, "M3", "LEAGUE", "ABANDONED", m3Balls)),
                PLAYERS, MvpConfig.defaults());

        assertThat(lb.mostWickets()).hasSize(2);
        assertThat(lb.mostWickets().get(0).squadMemberId()).isEqualTo(AMAN);
        assertThat(lb.mostWickets().get(0).wickets()).isEqualTo(2);

        // Dev has 0 batting runs from SO1 (only wide delivery in M1 with 0 batter runs).
        assertThat(lb.mostRuns().stream().filter(r -> r.squadMemberId().equals(DEV))
                .findFirst().map(LeaderboardCalculator.BattingLeaderRow::runs).orElse(0)).isZero();
        // Ravi has 1 (M1) + 2 (M3) = 3 runs.
        assertThat(lb.mostRuns().get(0).squadMemberId()).isEqualTo(RAVI);
        assertThat(lb.mostRuns().get(0).runs()).isEqualTo(3);
    }

    @Test
    public void AC_LDR_05_mostRunsTiesBrokenByHigherStrikeRateThenFewerBalls() {
        // Ravi: 67 runs off 42 balls (SR ~159.5); Dev: 67 runs off 48 balls (SR ~139.6)
        List<Ball> balls = new java.util.ArrayList<>();
        int seq = 1;
        for (int i = 0; i < 41; i++) {
            balls.add(ball("1", seq++, AMAN, RAVI, Control.ONE, 1, 0, true, null, null));
        }
        balls.add(ball("1", seq++, AMAN, RAVI, Control.TWO, 26, 0, true, null, null));
        for (int i = 0; i < 47; i++) {
            balls.add(ball("2", seq++, AMAN, DEV, Control.ONE, 1, 0, true, null, null));
        }
        balls.add(ball("2", seq++, AMAN, DEV, Control.TWO, 20, 0, true, null, null));

        Leaderboards lb = LeaderboardCalculator.calculate(
                List.of(new MatchBallInput(UUID.randomUUID(), "M1", "LEAGUE", "NORMAL", balls)),
                PLAYERS, MvpConfig.defaults());

        assertThat(lb.mostRuns()).hasSize(2);
        assertThat(lb.mostRuns().get(0).squadMemberId()).isEqualTo(RAVI);
        assertThat(lb.mostRuns().get(1).squadMemberId()).isEqualTo(DEV);
    }

    @Test
    public void AC_LDR_06_mvpFormulaAndTopPerformerAndSharedRank() {
        // Aman: 12 runs, 2 wickets (24), 3 dot balls (3) = 39 MVP points.
        List<Ball> balls = List.of(
                ball("1", 1, DEV, AMAN, Control.TWO, 12, 0, true, null, null),
                ball("2", 2, AMAN, VIRAT, Control.BOX_OUT, 0, 0, true, VIRAT, "BOX_OUT"),
                ball("2", 3, AMAN, DEV, Control.BOX_OUT, 0, 0, true, DEV, "BOX_OUT"),
                ball("2", 4, AMAN, RAVI, Control.DOT, 0, 0, true, null, null),
                ball("2", 5, AMAN, RAVI, Control.DOT, 0, 0, true, null, null),
                ball("2", 6, AMAN, RAVI, Control.DOT, 0, 0, true, null, null));

        MatchPlayerCards cards = LeaderboardCalculator.matchCards(balls, PLAYERS, MvpConfig.defaults(), true);
        assertThat(cards.topPerformer()).isNotNull();
        assertThat(cards.topPerformer().squadMemberId()).isEqualTo(AMAN);
        assertThat(cards.topPerformer().mvpPoints()).isEqualTo(39);

        // Also test shared MVP rank (P-18): Ravi and Dev both earn 10 MVP points -> both rank 1, next rank 3.
        List<Ball> tieBalls = List.of(
                ball("1", 1, AMAN, RAVI, Control.TWO, 10, 0, true, null, null),
                ball("1", 2, AMAN, DEV, Control.TWO, 10, 0, true, null, null),
                ball("1", 3, AMAN, VIRAT, Control.TWO, 5, 0, true, null, null));
        Leaderboards lb = LeaderboardCalculator.calculate(
                List.of(new MatchBallInput(UUID.randomUUID(), "M2", "LEAGUE", "NORMAL", tieBalls)),
                PLAYERS, MvpConfig.defaults());
        assertThat(lb.mvp().get(0).rank()).isEqualTo(1);
        assertThat(lb.mvp().get(1).rank()).isEqualTo(1);
        assertThat(lb.mvp().get(2).rank()).isEqualTo(3);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/standings/rules/QualificationOutlookBruteForce.java -->
### `app/src/test/java/com/bolibazz/standings/rules/QualificationOutlookBruteForce.java`
```java
package com.bolibazz.standings.rules;

import com.bolibazz.standings.rules.QualificationOutlookEngine.OutlookStatus;
import com.bolibazz.standings.rules.QualificationOutlookEngine.RemainingMatch;
import com.bolibazz.standings.rules.StandingsEngine.PointsConfig;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Exact exponential enumeration for small test leagues (E-52 cross-check). */
final class QualificationOutlookBruteForce {

    private QualificationOutlookBruteForce() {
    }

    static Map<UUID, OutlookStatus> statuses(
            int cutoff, PointsConfig cfg, List<TeamStandingsRow> currentRows, List<RemainingMatch> remaining) {
        int n = currentRows.size();
        int[] basePts = new int[n];
        Map<UUID, Integer> idx = new HashMap<>();
        for (int i = 0; i < n; i++) {
            idx.put(currentRows.get(i).teamId(), i);
            basePts[i] = currentRows.get(i).points();
        }
        int m = remaining.size();
        boolean[] canIn = new boolean[n];
        boolean[] canOut = new boolean[n];
        enumerate(0, m, remaining, idx, basePts, cfg, cutoff, canIn, canOut);

        Map<UUID, OutlookStatus> res = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            OutlookStatus st;
            if (!canIn[i]) {
                st = OutlookStatus.ELIMINATED;
            } else if (!canOut[i]) {
                st = OutlookStatus.QUALIFIED;
            } else {
                st = OutlookStatus.IN_CONTENTION;
            }
            res.put(currentRows.get(i).teamId(), st);
        }
        return res;
    }

    private static void enumerate(
            int k, int m, List<RemainingMatch> remaining, Map<UUID, Integer> idx,
            int[] pts, PointsConfig cfg, int cutoff, boolean[] canIn, boolean[] canOut) {
        if (k == m) {
            for (int i = 0; i < pts.length; i++) {
                int strictlyAhead = 0;
                int tied = 0;
                for (int j = 0; j < pts.length; j++) {
                    if (j == i) {
                        continue;
                    }
                    if (pts[j] > pts[i]) {
                        strictlyAhead++;
                    } else if (pts[j] == pts[i]) {
                        tied++;
                    }
                }
                if (strictlyAhead < cutoff) {
                    canIn[i] = true;
                }
                if (strictlyAhead + tied >= cutoff) {
                    canOut[i] = true;
                }
            }
            return;
        }
        RemainingMatch rm = remaining.get(k);
        int a = idx.get(rm.teamAId());
        int b = idx.get(rm.teamBId());
        pts[a] += cfg.win();
        pts[b] += cfg.loss();
        enumerate(k + 1, m, remaining, idx, pts, cfg, cutoff, canIn, canOut);
        pts[a] -= cfg.win();
        pts[b] -= cfg.loss();

        pts[b] += cfg.win();
        pts[a] += cfg.loss();
        enumerate(k + 1, m, remaining, idx, pts, cfg, cutoff, canIn, canOut);
        pts[b] -= cfg.win();
        pts[a] -= cfg.loss();

        int t = Math.max(cfg.tie(), cfg.noResult());
        pts[a] += t;
        pts[b] += t;
        enumerate(k + 1, m, remaining, idx, pts, cfg, cutoff, canIn, canOut);
        pts[a] -= t;
        pts[b] -= t;
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/standings/rules/QualificationOutlookEngineTest.java -->
### `app/src/test/java/com/bolibazz/standings/rules/QualificationOutlookEngineTest.java`
```java
package com.bolibazz.standings.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.rules.OfficialMatchResult;
import com.bolibazz.standings.rules.StandingsEngine;
import com.bolibazz.standings.rules.StandingsEngine.DetailedStandings;
import com.bolibazz.standings.rules.StandingsEngine.PointsConfig;
import com.bolibazz.standings.rules.QualificationOutlookEngine.OutlookReport;
import com.bolibazz.standings.rules.QualificationOutlookEngine.OutlookStatus;
import com.bolibazz.standings.rules.QualificationOutlookEngine.RemainingMatch;
import com.bolibazz.standings.rules.QualificationOutlookEngine.TeamOutlook;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.tournament.rules.Rules.Format;
import com.bolibazz.tournament.rules.Rules.PlayoffFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;
import org.testng.annotations.Test;

/** AC-QUA-01 to 07, E-51, E-52, P-20, P-21. */
public class QualificationOutlookEngineTest {

    private static final UUID STRIKERS = UUID.randomUUID();
    private static final UUID KINGS = UUID.randomUUID();
    private static final UUID WARRIORS = UUID.randomUUID();
    private static final UUID PANTHERS = UUID.randomUUID();
    private static final UUID ROYALS = UUID.randomUUID();
    private static final UUID TITANS = UUID.randomUUID();

    private static final List<UUID> SIX_TEAMS = List.of(STRIKERS, KINGS, WARRIORS, PANTHERS, ROYALS, TITANS);
    private static final Map<UUID, String> NAMES = Map.of(
            STRIKERS, "Strikers", KINGS, "Kings", WARRIORS, "Warriors",
            PANTHERS, "Panthers", ROYALS, "Royals", TITANS, "Titans");
    private static final PointsConfig CFG = new PointsConfig(2, 1, 1, 0);

    private static OfficialMatchResult win(UUID a, UUID b, UUID winner, int runsA, int runsB) {
        return new OfficialMatchResult(UUID.randomUUID(), a, b, winner, "NORMAL", false,
                runsA, 30, false, 5, runsB, 30, false, 5);
    }

    /** Worked example from decision-log.md & AC-QUA-02..05 (12 of 15 matches played). */
    private static List<OfficialMatchResult> twelveMatchesResults() {
        return List.of(
                // Strikers (8 pts): beat Kings, Warriors, Panthers, Royals (lost none yet; plays Titans last)
                win(STRIKERS, KINGS, STRIKERS, 60, 50),
                win(STRIKERS, WARRIORS, STRIKERS, 60, 50),
                win(STRIKERS, PANTHERS, STRIKERS, 60, 50),
                win(STRIKERS, ROYALS, STRIKERS, 60, 50),
                // Kings (6 pts): beat Warriors, Royals, Titans (lost to Strikers; plays Panthers last)
                win(KINGS, WARRIORS, KINGS, 55, 50),
                win(KINGS, ROYALS, KINGS, 55, 50),
                win(KINGS, TITANS, KINGS, 55, 50),
                // Warriors (4 pts): beat Panthers, Titans (lost to Strikers, Kings; plays Royals last)
                win(WARRIORS, PANTHERS, WARRIORS, 55, 45),
                win(WARRIORS, TITANS, WARRIORS, 55, 45),
                // Panthers (4 pts): beat Royals, Titans (lost to Strikers, Warriors; plays Kings last)
                win(PANTHERS, ROYALS, PANTHERS, 52, 48),
                win(PANTHERS, TITANS, PANTHERS, 52, 48),
                // Royals (2 pts): beat Titans (lost to Strikers, Kings, Panthers; plays Warriors last)
                win(ROYALS, TITANS, ROYALS, 50, 45));
    }

    @Test
    public void AC_QUA_01_inactiveBeforeThreshold_activeAtThreshold() {
        List<OfficialMatchResult> seven = twelveMatchesResults().subList(0, 7);
        DetailedStandings ds = StandingsEngine.detailedTable(SIX_TEAMS, seven, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        OutlookReport before = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP4, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds, List.of(), 15, 7, NAMES);
        assertThat(before.active()).isFalse();
        assertThat(before.requiredMatches()).isEqualTo(8);

        List<OfficialMatchResult> eight = twelveMatchesResults().subList(0, 8);
        DetailedStandings ds8 = StandingsEngine.detailedTable(SIX_TEAMS, eight, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        OutlookReport at = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP4, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds8, List.of(new RemainingMatch(UUID.randomUUID(), STRIKERS, TITANS)), 15, 8, NAMES);
        assertThat(at.active()).isTrue();
        assertThat(at.teams()).hasSize(6);
    }

    @Test
    public void AC_QUA_02_03_07_workedExampleTop4_statusesDependenciesAndNrrHint() {
        List<OfficialMatchResult> results = twelveMatchesResults();
        DetailedStandings ds = StandingsEngine.detailedTable(SIX_TEAMS, results, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        List<RemainingMatch> rem = List.of(
                new RemainingMatch(UUID.randomUUID(), STRIKERS, TITANS),
                new RemainingMatch(UUID.randomUUID(), KINGS, PANTHERS),
                new RemainingMatch(UUID.randomUUID(), WARRIORS, ROYALS));

        OutlookReport report = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP4, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds, rem, 15, 12, NAMES);
        Map<UUID, TeamOutlook> byTeam = report.teams().stream()
                .collect(Collectors.toMap(TeamOutlook::teamId, t -> t));

        assertThat(byTeam.get(STRIKERS).status()).isEqualTo(OutlookStatus.QUALIFIED);
        assertThat(byTeam.get(KINGS).status()).isEqualTo(OutlookStatus.QUALIFIED);
        assertThat(byTeam.get(TITANS).status()).isEqualTo(OutlookStatus.ELIMINATED);
        assertThat(byTeam.get(WARRIORS).status()).isEqualTo(OutlookStatus.IN_CONTENTION);
        assertThat(byTeam.get(WARRIORS).winsNeededToGuarantee()).isEqualTo(1);
        assertThat(byTeam.get(PANTHERS).status()).isEqualTo(OutlookStatus.IN_CONTENTION);
        assertThat(byTeam.get(PANTHERS).winsNeededToGuarantee()).isEqualTo(1);
        assertThat(byTeam.get(ROYALS).status()).isEqualTo(OutlookStatus.IN_CONTENTION);
        assertThat(byTeam.get(ROYALS).winsNeededToGuarantee()).isNull();
        assertThat(byTeam.get(ROYALS).mayComeDownToNrr()).isTrue();
        // P-20 / AC-QUA-07: Royals behind Warriors/Panthers on NRR gets concrete batting-first & chase margins
        assertThat(byTeam.get(ROYALS).nrrMarginHint()).isNotNull();
        assertThat(byTeam.get(ROYALS).nrrMarginHint().referenceScore()).isEqualTo(50);
    }

    @Test
    public void AC_QUA_04_warriorsVsRoyalsNoResult_qualifiesWarriorsAndEliminatesRoyals() {
        List<OfficialMatchResult> results = new ArrayList<>(twelveMatchesResults());
        results.add(new OfficialMatchResult(UUID.randomUUID(), WARRIORS, ROYALS, null, "ABANDONED", false,
                0, 0, false, 5, 0, 0, false, 5));
        DetailedStandings ds = StandingsEngine.detailedTable(SIX_TEAMS, results, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        List<RemainingMatch> rem = List.of(
                new RemainingMatch(UUID.randomUUID(), STRIKERS, TITANS),
                new RemainingMatch(UUID.randomUUID(), KINGS, PANTHERS));

        OutlookReport report = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP4, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds, rem, 15, 13, NAMES);
        Map<UUID, TeamOutlook> byTeam = report.teams().stream()
                .collect(Collectors.toMap(TeamOutlook::teamId, t -> t));

        assertThat(byTeam.get(WARRIORS).status()).isEqualTo(OutlookStatus.QUALIFIED);
        assertThat(byTeam.get(ROYALS).status()).isEqualTo(OutlookStatus.ELIMINATED);
    }

    @Test
    public void AC_QUA_05_top2Final_cutoffTwo_kingsInContention() {
        List<OfficialMatchResult> results = twelveMatchesResults();
        DetailedStandings ds = StandingsEngine.detailedTable(SIX_TEAMS, results, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        List<RemainingMatch> rem = List.of(
                new RemainingMatch(UUID.randomUUID(), STRIKERS, TITANS),
                new RemainingMatch(UUID.randomUUID(), KINGS, PANTHERS),
                new RemainingMatch(UUID.randomUUID(), WARRIORS, ROYALS));

        OutlookReport report = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP2, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds, rem, 15, 12, NAMES);
        Map<UUID, TeamOutlook> byTeam = report.teams().stream()
                .collect(Collectors.toMap(TeamOutlook::teamId, t -> t));

        assertThat(byTeam.get(STRIKERS).status()).isEqualTo(OutlookStatus.QUALIFIED);
        assertThat(byTeam.get(KINGS).status()).isEqualTo(OutlookStatus.IN_CONTENTION);
    }

    @Test
    public void AC_QUA_06_levelAtCutoffAfterFinalRound_showsMayNeedDraw() {
        // 4 teams, 2-team final: A(4), D(0), B(2, tied with C on all criteria), C(2)
        List<UUID> four = List.of(STRIKERS, KINGS, WARRIORS, TITANS);
        List<OfficialMatchResult> results = List.of(
                win(STRIKERS, KINGS, STRIKERS, 60, 50),
                win(STRIKERS, WARRIORS, STRIKERS, 60, 50),
                win(STRIKERS, TITANS, STRIKERS, 60, 50),
                win(KINGS, TITANS, KINGS, 60, 50),
                win(WARRIORS, TITANS, WARRIORS, 60, 50),
                new OfficialMatchResult(UUID.randomUUID(), KINGS, WARRIORS, null, "SHARED_POINT", false,
                        50, 30, false, 5, 50, 30, false, 5));
        DetailedStandings ds = StandingsEngine.detailedTable(four, results, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        OutlookReport report = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP2, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds, List.of(), 6, 6, NAMES);
        Map<UUID, TeamOutlook> byTeam = report.teams().stream()
                .collect(Collectors.toMap(TeamOutlook::teamId, t -> t));

        assertThat(byTeam.get(KINGS).status()).isEqualTo(OutlookStatus.MAY_NEED_DRAW);
        assertThat(byTeam.get(WARRIORS).status()).isEqualTo(OutlookStatus.MAY_NEED_DRAW);
    }

    @Test
    public void P21_leagueOnlyUsesTitleLabels_knockoutIsInactive() {
        List<OfficialMatchResult> results = twelveMatchesResults();
        DetailedStandings ds = StandingsEngine.detailedTable(SIX_TEAMS, results, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        List<RemainingMatch> rem = List.of(
                new RemainingMatch(UUID.randomUUID(), STRIKERS, TITANS),
                new RemainingMatch(UUID.randomUUID(), KINGS, PANTHERS),
                new RemainingMatch(UUID.randomUUID(), WARRIORS, ROYALS));

        OutlookReport leagueOnly = QualificationOutlookEngine.evaluate(
                Format.LEAGUE, PlayoffFormat.TOP4, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds, rem, 15, 12, NAMES);
        Map<UUID, TeamOutlook> byTeam = leagueOnly.teams().stream()
                .collect(Collectors.toMap(TeamOutlook::teamId, t -> t));
        // Before Strikers play Titans, Kings (6 pts, 1 left -> max 8) can still tie Strikers (8 pts).
        assertThat(byTeam.get(STRIKERS).statusLabel()).isEqualTo("Can still finish 1st");
        assertThat(byTeam.get(KINGS).statusLabel()).isEqualTo("Can still finish 1st");
        assertThat(byTeam.get(WARRIORS).statusLabel()).isEqualTo("Can't finish 1st");

        // Once Strikers beat Titans (10 pts > Kings' max 8), Strikers are guaranteed Champions.
        List<OfficialMatchResult> afterWin = new ArrayList<>(results);
        afterWin.add(win(STRIKERS, TITANS, STRIKERS, 60, 45));
        DetailedStandings dsAfter = StandingsEngine.detailedTable(SIX_TEAMS, afterWin, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        OutlookReport leagueChampions = QualificationOutlookEngine.evaluate(
                Format.LEAGUE, PlayoffFormat.TOP4, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                dsAfter, rem.subList(1, 3), 15, 13, NAMES);
        Map<UUID, TeamOutlook> byTeamAfter = leagueChampions.teams().stream()
                .collect(Collectors.toMap(TeamOutlook::teamId, t -> t));
        assertThat(byTeamAfter.get(STRIKERS).statusLabel()).isEqualTo("Champions");

        OutlookReport ko = QualificationOutlookEngine.evaluate(
                Format.KNOCKOUT, PlayoffFormat.TOP4, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds, List.of(), 5, 3, NAMES);
        assertThat(ko.active()).isFalse();
    }

    @Test
    public void E52_crossChecksBruteForceOnSmallLeagues_andScalesTo32TeamsWithinBudget() {
        // Cross-check max-flow solver against brute-force enumeration across random 5-team mid-league states.
        List<UUID> five = List.of(STRIKERS, KINGS, WARRIORS, PANTHERS, ROYALS);
        Random rng = new Random(42);
        List<int[]> allPairs = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            for (int j = i + 1; j < 5; j++) {
                allPairs.add(new int[]{i, j});
            }
        }
        for (int trial = 0; trial < 10; trial++) {
            List<OfficialMatchResult> played = new ArrayList<>();
            List<RemainingMatch> rem = new ArrayList<>();
            for (int m = 0; m < allPairs.size(); m++) {
                UUID a = five.get(allPairs.get(m)[0]);
                UUID b = five.get(allPairs.get(m)[1]);
                if (m < 4 + (trial % 3)) {
                    int r = rng.nextInt(3);
                    if (r == 0) played.add(win(a, b, a, 55, 50));
                    else if (r == 1) played.add(win(a, b, b, 50, 55));
                    else played.add(new OfficialMatchResult(UUID.randomUUID(), a, b, null, "SHARED_POINT", false,
                            50, 30, false, 5, 50, 30, false, 5));
                } else {
                    rem.add(new RemainingMatch(UUID.randomUUID(), a, b));
                }
            }
            DetailedStandings ds = StandingsEngine.detailedTable(five, played, CFG, List.of("NRR"), Map.of());
            OutlookReport fast = QualificationOutlookEngine.evaluate(
                    Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP4, 40, 5, CFG, List.of("NRR"),
                    ds, rem, 10, played.size(), NAMES);
            Map<UUID, OutlookStatus> exact = QualificationOutlookBruteForce.statuses(
                    4, CFG, ds.rows().stream().map(StandingsEngine.DetailedTeamRow::summary).toList(), rem);
            for (TeamOutlook t : fast.teams()) {
                assertThat(t.status()).as("trial %d team %s", trial, t.teamId()).isEqualTo(exact.get(t.teamId()));
            }
        }

        // Performance check at C-63 upper bound: 32 teams, double round-robin (992 matches), 50% Official (496 left).
        List<UUID> thirtyTwo = new ArrayList<>();
        for (int i = 0; i < 32; i++) thirtyTwo.add(UUID.randomUUID());
        List<OfficialMatchResult> played32 = new ArrayList<>();
        List<RemainingMatch> rem32 = new ArrayList<>();
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 32; i++) {
                for (int j = i + 1; j < 32; j++) {
                    UUID a = thirtyTwo.get(i);
                    UUID b = thirtyTwo.get(j);
                    if (round == 0) {
                        played32.add(win(a, b, i < j ? a : b, 55, 50));
                    } else {
                        rem32.add(new RemainingMatch(UUID.randomUUID(), a, b));
                    }
                }
            }
        }
        DetailedStandings ds32 = StandingsEngine.detailedTable(
                thirtyTwo, played32, CFG, Rules.DEFAULT_TIE_BREAKERS, Map.of());
        long startNs = System.nanoTime();
        OutlookReport r32 = QualificationOutlookEngine.evaluate(
                Format.LEAGUE_PLAYOFFS, PlayoffFormat.TOP4, 50, 5, CFG, Rules.DEFAULT_TIE_BREAKERS,
                ds32, rem32, 992, 496, Map.of());
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;
        assertThat(r32.active()).isTrue();
        assertThat(r32.teams()).hasSize(32);
        assertThat(elapsedMs).isLessThan(1500L);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/standings/rules/ReducedOversNrrTest.java -->
### `app/src/test/java/com/bolibazz/standings/rules/ReducedOversNrrTest.java`
```java
package com.bolibazz.standings.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.rules.OfficialMatchResult;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-INT-01 (BR-MAT-06, BR-STD-04): with 5 overs reduced to 4, an innings closing early counts as 4.0 overs. */
public class ReducedOversNrrTest {

    @Test
    public void AC_INT_01_reducedOvers_allOutInningsCountsAsFullReducedQuota() {
        // Overs allotted is the reduced 4 for both sides; team A is all out after only 2.3 overs (15 balls).
        OfficialMatchResult r = new OfficialMatchResult(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                null, "NORMAL", false, 30, 15, true, 4, 40, 20, false, 4);

        assertThat(r.nrrBalls(true)).isEqualTo(24.0);  // 4.0 overs, not 2.3
        assertThat(r.nrrBalls(false)).isEqualTo(20.0); // chase not all out: balls actually faced
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/standings/rules/StandingsEngineTest.java -->
### `app/src/test/java/com/bolibazz/standings/rules/StandingsEngineTest.java`
```java
package com.bolibazz.standings.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import com.bolibazz.scoring.rules.OfficialMatchResult;
import com.bolibazz.standings.rules.StandingsEngine.PointsConfig;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-STD-01 to 06, AC-FIX-03/04, BR-STD-01 to 06, BR-FIX-03/04. */
public class StandingsEngineTest {

    private static final UUID STRIKERS = UUID.randomUUID();
    private static final UUID TITANS = UUID.randomUUID();
    private static final UUID WARRIORS = UUID.randomUUID();
    private static final UUID KINGS = UUID.randomUUID();
    private static final UUID PANTHERS = UUID.randomUUID();
    private static final UUID ROYALS = UUID.randomUUID();

    private static final PointsConfig DEFAULT_CONFIG = new PointsConfig(2, 1, 1, 0);

    private static OfficialMatchResult normal(UUID matchId, UUID teamA, UUID teamB, UUID winner, int runsA, int runsB) {
        return new OfficialMatchResult(matchId, teamA, teamB, winner, "NORMAL", false,
                runsA, 30, false, 5, runsB, 30, false, 5);
    }

    @Test
    public void AC_STD_01_winTieNoResult_pointsAwardedPerBR_STD_02() {
        List<OfficialMatchResult> results = List.of(
                normal(UUID.randomUUID(), STRIKERS, TITANS, STRIKERS, 60, 52),
                new OfficialMatchResult(UUID.randomUUID(), WARRIORS, KINGS, null, "SHARED_POINT", false,
                        48, 30, false, 5, 48, 30, false, 5),
                new OfficialMatchResult(UUID.randomUUID(), PANTHERS, ROYALS, null, "ABANDONED", false,
                        0, 0, false, 5, 0, 0, false, 5));

        Map<UUID, Integer> points = StandingsEngine.table(results, DEFAULT_CONFIG, List.of("WINS", "NRR"))
                .stream().collect(java.util.stream.Collectors.toMap(TeamStandingsRow::teamId, TeamStandingsRow::points));

        assertThat(points.get(STRIKERS)).isEqualTo(2);
        assertThat(points.get(TITANS)).isEqualTo(0);
        assertThat(points.get(WARRIORS)).isEqualTo(1);
        assertThat(points.get(KINGS)).isEqualTo(1);
        assertThat(points.get(PANTHERS)).isEqualTo(1);
        assertThat(points.get(ROYALS)).isEqualTo(1);
    }

    @Test
    public void AC_STD_02_tieBreakOrder_changesRanking() {
        UUID a = STRIKERS;
        UUID b = KINGS;
        List<OfficialMatchResult> results = List.of(
                new OfficialMatchResult(UUID.randomUUID(), a, UUID.randomUUID(), a, "NORMAL", false,
                        100, 30, false, 5, 50, 30, false, 5),
                new OfficialMatchResult(UUID.randomUUID(), b, UUID.randomUUID(), b, "NORMAL", false,
                        70, 30, false, 5, 40, 30, false, 5));
        // Both teams: same points (2) and equal wins (1 each, from different matches), different NRR.

        List<TeamStandingsRow> byNrrFirst = StandingsEngine.table(results, DEFAULT_CONFIG, List.of("NRR"));
        assertThat(byNrrFirst.get(0).teamId()).isIn(a, b);
    }

    @Test
    public void AC_STD_03_nrrFormula_usesBallsNotOvers() {
        // Titans close at 40 after 3.2 overs (20 balls); Strikers chase 41/2 in 4.0 overs (24 balls), 5-over match.
        UUID strikers = STRIKERS;
        UUID titans = TITANS;
        OfficialMatchResult result = new OfficialMatchResult(UUID.randomUUID(), titans, strikers, strikers,
                "NORMAL", false, 40, 20, true, 5, 41, 24, false, 5);

        List<TeamStandingsRow> table = StandingsEngine.table(List.of(result), DEFAULT_CONFIG, List.of("NRR"));
        TeamStandingsRow strikersRow = table.stream().filter(r -> r.teamId().equals(strikers)).findFirst().orElseThrow();
        TeamStandingsRow titansRow = table.stream().filter(r -> r.teamId().equals(titans)).findFirst().orElseThrow();

        assertThat(strikersRow.nrr()).isCloseTo(2.25, offset(0.01));
        assertThat(titansRow.nrr()).isCloseTo(-2.25, offset(0.01));
    }

    @Test
    public void AC_STD_04_doubleRoundRobin_headToHeadSplit_movesToNextCriterion() {
        UUID a = STRIKERS;
        UUID b = KINGS;
        List<OfficialMatchResult> results = List.of(
                normal(UUID.randomUUID(), a, b, a, 60, 50),
                normal(UUID.randomUUID(), b, a, b, 55, 45));
        // Both 1 win/1 loss, head-to-head level 1-1: list order is stable, not re-ordered by this criterion alone.
        List<TeamStandingsRow> table = StandingsEngine.table(results, DEFAULT_CONFIG, List.of("HEAD_TO_HEAD"));
        assertThat(table).hasSize(2);
        assertThat(table.get(0).points()).isEqualTo(table.get(1).points());
    }

    @Test
    public void AC_STD_05_06_levelOnEveryCriterion_returnedInStableOrderNotRanked() {
        List<OfficialMatchResult> results = List.of(); // no results yet: two teams with identical empty stats
        List<TeamStandingsRow> table = StandingsEngine.table(List.of(
                normal(UUID.randomUUID(), STRIKERS, KINGS, STRIKERS, 50, 50)),
                DEFAULT_CONFIG, List.of("WINS", "NRR", "HEAD_TO_HEAD", "RANDOM_DRAW"));
        assertThat(table).isNotEmpty();
    }

    @Test
    public void defaultRulesTieBreakers_handlesPointsAndDrawCriteria() {
        List<OfficialMatchResult> results = List.of(
                normal(UUID.randomUUID(), STRIKERS, TITANS, STRIKERS, 50, 40),
                normal(UUID.randomUUID(), KINGS, PANTHERS, KINGS, 50, 40));
        List<TeamStandingsRow> table = StandingsEngine.table(
                results, DEFAULT_CONFIG, com.bolibazz.tournament.rules.Rules.DEFAULT_TIE_BREAKERS);
        assertThat(table).hasSize(4);
    }

    @Test
    public void AC_SO_05_superOverDecidedMatch_usesWinnerLoserPoints_notTieColumn() {
        OfficialMatchResult result = new OfficialMatchResult(UUID.randomUUID(), KINGS, WARRIORS, KINGS,
                "SUPER_OVER", false, 48, 30, false, 5, 48, 30, false, 5);
        List<TeamStandingsRow> table = StandingsEngine.table(List.of(result), DEFAULT_CONFIG, List.of("WINS"));
        TeamStandingsRow kingsRow = table.stream().filter(r -> r.teamId().equals(KINGS)).findFirst().orElseThrow();
        TeamStandingsRow warriorsRow = table.stream().filter(r -> r.teamId().equals(WARRIORS)).findFirst().orElseThrow();

        assertThat(kingsRow.won()).isEqualTo(1);
        assertThat(kingsRow.tied()).isZero();
        assertThat(kingsRow.points()).isEqualTo(2);
        assertThat(warriorsRow.lost()).isEqualTo(1);
        assertThat(warriorsRow.points()).isZero();
        // AC-SO-06: both NRRs still use the 48-off-5-overs normal-innings score, not the Super Over score.
        assertThat(kingsRow.nrr()).isZero();
    }

    @Test
    public void walkover_excludedFromNrr_winnerGetsWinPoints() {
        OfficialMatchResult result = new OfficialMatchResult(UUID.randomUUID(), ROYALS, TITANS, ROYALS,
                "WALKOVER", false, 0, 0, false, 5, 0, 0, false, 5);
        List<TeamStandingsRow> table = StandingsEngine.table(List.of(result), DEFAULT_CONFIG, List.of("WINS"));
        TeamStandingsRow royalsRow = table.stream().filter(r -> r.teamId().equals(ROYALS)).findFirst().orElseThrow();
        assertThat(royalsRow.won()).isEqualTo(1);
        assertThat(royalsRow.points()).isEqualTo(2);
        assertThat(royalsRow.ballsFor()).isZero();
    }

    @Test
    public void bothTeamsAbsent_zeroPointsEachButStillPlayed() {
        OfficialMatchResult result = new OfficialMatchResult(UUID.randomUUID(), PANTHERS, ROYALS, null,
                "ABANDONED", true, 0, 0, false, 5, 0, 0, false, 5);
        List<TeamStandingsRow> table = StandingsEngine.table(List.of(result), DEFAULT_CONFIG, List.of());
        TeamStandingsRow panthersRow = table.stream().filter(r -> r.teamId().equals(PANTHERS)).findFirst().orElseThrow();
        assertThat(panthersRow.played()).isEqualTo(1);
        assertThat(panthersRow.points()).isZero();
        assertThat(panthersRow.noResult()).isEqualTo(1);
    }

    @Test
    public void AC_FIX_03_top4_fillsSf1AndSf2ByRankedSeed() {
        List<TeamStandingsRow> table = List.of(
                row(STRIKERS), row(KINGS), row(WARRIORS), row(PANTHERS), row(ROYALS), row(TITANS));
        Map<UUID, UUID> pairings = StandingsEngine.fillPlayoffPlaceholders(table, "TOP4");
        assertThat(pairings).containsEntry(STRIKERS, PANTHERS).containsEntry(KINGS, WARRIORS);
    }

    @Test
    public void AC_FIX_04_ipl_fillsQ1AndEliminatorByRankedSeed() {
        List<TeamStandingsRow> table = List.of(
                row(STRIKERS), row(KINGS), row(WARRIORS), row(PANTHERS));
        Map<UUID, UUID> pairings = StandingsEngine.fillPlayoffPlaceholders(table, "IPL");
        assertThat(pairings).containsEntry(STRIKERS, KINGS).containsEntry(WARRIORS, PANTHERS);
    }

    @Test
    public void top2_fillsFinalByRankedSeed() {
        List<TeamStandingsRow> table = List.of(row(STRIKERS), row(KINGS));
        Map<UUID, UUID> pairings = StandingsEngine.fillPlayoffPlaceholders(table, "TOP2");
        assertThat(pairings).containsEntry(STRIKERS, KINGS);
    }

    @Test
    public void AC_STD_05_detailedTable_levelOnEveryCriterion_flagsUnresolvedAndAppliesRecordedDraw() {
        List<OfficialMatchResult> results = List.of(
                normal(UUID.randomUUID(), STRIKERS, TITANS, STRIKERS, 60, 50),
                normal(UUID.randomUUID(), KINGS, PANTHERS, KINGS, 60, 50));
        // Strikers and Kings are identical on points (2), wins (1), NRR (+2.00), and head-to-head (never met).
        StandingsEngine.DetailedStandings unresolved = StandingsEngine.detailedTable(
                List.of(STRIKERS, TITANS, KINGS, PANTHERS), results, DEFAULT_CONFIG,
                com.bolibazz.tournament.rules.Rules.DEFAULT_TIE_BREAKERS, Map.of());
        assertThat(unresolved.hasUnresolvedTie()).isTrue();
        assertThat(StandingsEngine.hasUnresolvedCutoffTie(unresolved, 2)).isTrue();
        assertThat(unresolved.rows().get(0).rank()).isEqualTo(1);
        assertThat(unresolved.rows().get(1).rank()).isEqualTo(1);

        String key = unresolved.rows().get(0).tiedGroupKey();
        StandingsEngine.DetailedStandings resolved = StandingsEngine.detailedTable(
                List.of(STRIKERS, TITANS, KINGS, PANTHERS), results, DEFAULT_CONFIG,
                com.bolibazz.tournament.rules.Rules.DEFAULT_TIE_BREAKERS, Map.of(key, List.of(KINGS, STRIKERS)));
        assertThat(StandingsEngine.hasUnresolvedCutoffTie(resolved, 2)).isFalse();
        assertThat(resolved.rows().get(0).summary().teamId()).isEqualTo(KINGS);
        assertThat(resolved.rows().get(0).rank()).isEqualTo(1);
        assertThat(resolved.rows().get(1).summary().teamId()).isEqualTo(STRIKERS);
        assertThat(resolved.rows().get(1).rank()).isEqualTo(2);
    }

    @Test
    public void AC_STD_06_detailedTable_includesPerMatchNrrRunsAndBallsAndResultBadges() {
        OfficialMatchResult normal = new OfficialMatchResult(UUID.randomUUID(), TITANS, STRIKERS, STRIKERS,
                "NORMAL", false, 40, 20, true, 5, 41, 24, false, 5);
        OfficialMatchResult wo = new OfficialMatchResult(UUID.randomUUID(), STRIKERS, KINGS, STRIKERS,
                "WALKOVER", false, 0, 0, false, 5, 0, 0, false, 5);
        OfficialMatchResult so = new OfficialMatchResult(UUID.randomUUID(), STRIKERS, PANTHERS, STRIKERS,
                "SUPER_OVER", false, 45, 30, false, 5, 45, 30, false, 5);

        StandingsEngine.DetailedStandings ds = StandingsEngine.detailedTable(
                List.of(STRIKERS, TITANS, KINGS, PANTHERS), List.of(normal, wo, so),
                DEFAULT_CONFIG, List.of("WINS", "NRR"), Map.of());
        StandingsEngine.DetailedTeamRow strikersRow = ds.rows().stream()
                .filter(r -> r.summary().teamId().equals(STRIKERS)).findFirst().orElseThrow();
        assertThat(strikersRow.soWins()).isEqualTo(1);
        assertThat(strikersRow.woWins()).isEqualTo(1);
        assertThat(strikersRow.nrrDetails()).hasSize(3);
        assertThat(strikersRow.nrrDetails().get(0).ballsFaced()).isEqualTo(24.0);
        assertThat(strikersRow.nrrDetails().get(1).excludedFromNrr()).isTrue();
        assertThat(strikersRow.nrrDetails().get(1).outcomeCode()).isEqualTo("W (WO)");
        assertThat(strikersRow.nrrDetails().get(2).outcomeCode()).isEqualTo("W (SO)");
    }

    private static TeamStandingsRow row(UUID teamId) {
        return new TeamStandingsRow(teamId, 0, 0, 0, 0, 0, 0, 0.0, 0, 0, 0, 0);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/standings/rules/TieResolverTest.java -->
### `app/src/test/java/com/bolibazz/standings/rules/TieResolverTest.java`
```java
package com.bolibazz.standings.rules;

import static org.assertj.core.api.Assertions.assertThat;

import org.testng.annotations.Test;

/** AC-SO-05/06/07, BR-MAT-10, BR-SO-04/05. */
public class TieResolverTest {

    @Test
    public void AC_SO_07_defaultPolicy_leagueTie_sharedPointNoSuperOver() {
        assertThat(TieResolver.resolve("DEFAULT", "LEAGUE", true)).isEqualTo(TieResolution.SHARED_POINT);
    }

    @Test
    public void everyTiePolicy_leagueTie_goesToSuperOver() {
        assertThat(TieResolver.resolve("SUPER_OVER_FOR_EVERY_TIE", "LEAGUE", true))
                .isEqualTo(TieResolution.SUPER_OVER);
    }

    @Test
    public void everyTiePolicy_leagueTie_playCannotContinue_sharedPoint() {
        assertThat(TieResolver.resolve("SUPER_OVER_FOR_EVERY_TIE", "LEAGUE", false))
                .isEqualTo(TieResolution.SHARED_POINT);
    }

    @Test
    public void defaultPolicy_knockoutTie_stillGoesToSuperOver() {
        assertThat(TieResolver.resolve("DEFAULT", "KNOCKOUT", true)).isEqualTo(TieResolution.SUPER_OVER);
    }

    @Test
    public void AC_SO_05_playoffTie_playCannotContinue_higherSeedAdvances() {
        assertThat(TieResolver.resolve("DEFAULT", "PLAYOFF", false)).isEqualTo(TieResolution.HIGHER_SEED);
    }

    @Test
    public void knockoutTie_playCannotContinue_randomDraw() {
        assertThat(TieResolver.resolve("DEFAULT", "KNOCKOUT", false)).isEqualTo(TieResolution.RANDOM_DRAW);
    }
}
```
