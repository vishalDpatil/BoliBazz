package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC_SCO_01/18: toss, ball-by-ball scoring, and the idempotent-retry guarantee (BR-SCO-13a). */
public class LiveScoringIT extends ScoringTestSupport {
    @Test
    public void AC_SCO_19_rejectBattingFielderAndPersistWideStumping() {
        ReadyMatch m = readyMatch("sco19");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        ApiClient api = m.organizer().api();
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        UUID striker = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 0);
        UUID partner = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 1);
        UUID bowler = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 0);
        UUID keeper = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 1);
        String body = """
                {"ballNumber":1,"control":"WIDE","dismissal":"STUMPED",
                 "bowlerSquadMemberId":"%s","strikerSquadMemberId":"%s","nonStrikerSquadMemberId":"%s",
                 "fielderSquadMemberId":"%s"}
                """;
        assertThat(api.post(base + "/balls", body.formatted(bowler, striker, partner, striker),
                "Idempotency-Key", UUID.randomUUID().toString()).expect(404).code()).isEqualTo("FIELDER_NOT_FOUND");
        api.post(base + "/balls", body.formatted(bowler, striker, partner, keeper),
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200);
        JsonNode delivery = api.get(base + "/deliveries").expect(200).json().get(0);
        assertThat(delivery.get("fielderSquadMemberId").asString()).isEqualTo(keeper.toString());
        assertThat(delivery.get("runsExtra").asInt()).isEqualTo(1);
        assertThat(delivery.get("isLegal").asBoolean()).isFalse();
    }


    @Test
    public void AC_SCO_01_tossThenBalls_accumulateTheRunningScore() {
        ReadyMatch m = readyMatch("sco01");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        ApiClient api = m.organizer().api();

        JsonNode view = toss(api, base, m.homeTeamId(), "BAT", m.version());
        assertThat(view.get("status").asString()).isEqualTo("LIVE");
        assertThat(view.get("battingTeamId").asString()).isEqualTo(m.homeTeamId().toString());

        UUID striker = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 0);
        UUID nonStriker = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 1);
        UUID bowler = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 0);

        JsonNode after1 = ball(api, base, 1, "ONE", bowler, striker, nonStriker);
        assertThat(after1.get("score").get("runs").asInt()).isEqualTo(1);
        assertThat(after1.get("score").get("legalBalls").asInt()).isEqualTo(1);

        JsonNode after2 = ball(api, base, 2, "TWO", bowler, striker, nonStriker);
        assertThat(after2.get("score").get("runs").asInt()).isEqualTo(3);
        assertThat(after2.get("score").get("legalBalls").asInt()).isEqualTo(2);
    }

    @Test
    public void AC_MAT_08_tossRequiresOneOfTheFixtureTeamsAndAKnownDecision() {
        ReadyMatch match = readyMatch("toss-validation");
        ApiClient api = match.organizer().api();
        String base = "/api/v1/tournaments/" + match.tid() + "/matches/" + match.matchId() + "/scoring";
        String version = String.valueOf(match.version());
        String otherTeam = null;
        for (JsonNode fixture : listFixtures(api, match.tid())) {
            for (String side : new String[]{"homeTeam", "awayTeam"}) {
                String id = fixture.get(side).get("teamId").asString();
                if (!id.equals(match.homeTeamId().toString()) && !id.equals(match.awayTeamId().toString())) {
                    otherTeam = id;
                }
            }
        }
        assertThat(otherTeam).isNotNull();

        assertThat(api.post(base + "/toss", "{\"wonByTeamId\":\"" + otherTeam + "\",\"decision\":\"BAT\"}",
                "If-Match", version).expect(404).code()).isEqualTo("TEAM_NOT_FOUND");
        assertThat(api.post(base + "/toss", "{\"wonByTeamId\":\"" + match.homeTeamId() + "\",\"decision\":\"SKIP\"}",
                "If-Match", version).expect(422).code()).isEqualTo("TOSS_INVALID");
        assertThat(api.get(base).expect(200).json().get("status").asString()).isEqualTo("LINEUPS_SET");
        assertThat(toss(api, base, match.awayTeamId(), "BOWL", match.version())
                .get("battingTeamId").asString()).isEqualTo(match.homeTeamId().toString());
    }

    @Test
    public void AC_SCO_18_retriedIdempotencyKey_doesNotDoubleScoreTheBall() {
        ReadyMatch m = readyMatch("sco18");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        ApiClient api = m.organizer().api();
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        UUID striker = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 0);
        UUID nonStriker = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 1);
        UUID bowler = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 0);
        String key = UUID.randomUUID().toString();
        String body = "{\"ballNumber\":1,\"control\":\"TWO\",\"bowlerSquadMemberId\":\"" + bowler
                + "\",\"strikerSquadMemberId\":\"" + striker + "\",\"nonStrikerSquadMemberId\":\"" + nonStriker + "\"}";

        api.post(base + "/balls", body, "Idempotency-Key", key).expect(200);
        JsonNode retried = api.post(base + "/balls", body, "Idempotency-Key", key).expect(200).json();
        assertThat(retried.get("score").get("runs").asInt()).isEqualTo(2);
        assertThat(retried.get("score").get("legalBalls").asInt()).isEqualTo(1);

        String changedBody = body.replace(striker.toString(), UUID.randomUUID().toString());
        assertThat(api.post(base + "/balls", changedBody, "Idempotency-Key", key).expect(422).code())
                .isEqualTo("IDEMPOTENCY_KEY_REUSED");

        api.post(base + "/suspend", "{}", "If-Match", retried.get("version").asString()).expect(200);
        JsonNode retriedAfterSuspension = api.post(base + "/balls", body, "Idempotency-Key", key).expect(200).json();
        assertThat(retriedAfterSuspension.get("status").asString()).isEqualTo("SUSPENDED");
        assertThat(api.get(base + "/deliveries").expect(200).json()).hasSize(1);
    }

    @Test
    public void staleBallNumber_isRejected() {
        ReadyMatch m = readyMatch("sco19");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        ApiClient api = m.organizer().api();
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        UUID striker = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 0);
        UUID nonStriker = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 1);
        UUID bowler = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 0);
        ball(api, base, 1, "ONE", bowler, striker, nonStriker);

        ApiClient.Response r = api.post(base + "/balls",
                "{\"ballNumber\":1,\"control\":\"ONE\",\"bowlerSquadMemberId\":\"" + bowler
                        + "\",\"strikerSquadMemberId\":\"" + striker + "\",\"nonStrikerSquadMemberId\":\"" + nonStriker + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.code()).isEqualTo("STALE_BALL_NUMBER");
    }

    @Test
    public void AC_MAT_08_fullMatch_transitionsToInnings2AndConfirmsIntoStandings() {
        ReadyMatch m = readyMatch("sco20");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        ApiClient api = m.organizer().api();
        JsonNode afterToss = toss(api, base, m.homeTeamId(), "BAT", m.version());

        UUID h0 = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 0);
        UUID h1 = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 1);
        UUID a0 = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 0);
        UUID a1 = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 1);

        // End innings 1 manually after 1 run -> flips to innings 2 with target 2.
        JsonNode afterBall1 = ball(api, base, 1, "ONE", a0, h0, h1);
        JsonNode inn2 = api.post(base + "/end-innings", "{}",
                "If-Match", String.valueOf(afterBall1.get("version").asInt())).expect(200).json();
        assertThat(inn2.get("currentInnings").asString()).isEqualTo("2");
        assertThat(inn2.get("battingTeamId").asString()).isEqualTo(m.awayTeamId().toString());
        assertThat(inn2.get("target").asInt()).isEqualTo(2);

        // Chase target 2 in innings 2 -> away team wins, submit and confirm updates standings.
        JsonNode afterChase = ball(api, base, 1, "TWO", h0, a0, a1);
        JsonNode submitted = api.post(base + "/submit", "{}", "If-Match", String.valueOf(afterChase.get("version").asInt()))
                .expect(200).json();
        assertThat(submitted.get("status").asString()).isEqualTo("AWAITING_CONFIRMATION");
        JsonNode official = api.post(base + "/confirm", "{}", "If-Match", String.valueOf(submitted.get("version").asInt()))
                .expect(200).json();
        assertThat(official.get("status").asString()).isEqualTo("OFFICIAL");

        JsonNode standings = api.get("/api/v1/tournaments/" + m.tid() + "/standings").expect(200).json();
        assertThat(standings.get(0).get("teamId").asString()).isEqualTo(m.awayTeamId().toString());
        assertThat(standings.get(0).get("points").asInt()).isEqualTo(2);
    }

    @Test
    public void AC_MAT_08_oversComplete_flipsAutomaticallyToInnings2AndSetsTarget() {
        ReadyMatch m = readyMatch("sco21");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        ApiClient api = m.organizer().api();
        toss(api, base, m.homeTeamId(), "BAT", m.version());

        UUID h0 = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 0);
        UUID h1 = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 1);
        UUID a0 = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 0);
        UUID a1 = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 1);

        // ReadyMatch configures oversPerSide = 2 (12 legal balls). Bowl 11 dots, then 1D on ball 12.
        for (int b = 1; b <= 11; b++) {
            UUID bowler = b <= 6 ? a0 : a1;
            JsonNode mid = ball(api, base, b, "DOT", bowler, h0, h1);
            assertThat(mid.get("currentInnings").asString()).isEqualTo("1");
        }
        JsonNode flipped = ball(api, base, 12, "ONE", a1, h0, h1);
        assertThat(flipped.get("currentInnings").asString()).isEqualTo("2");
        assertThat(flipped.get("battingTeamId").asString()).isEqualTo(m.awayTeamId().toString());
        assertThat(flipped.get("target").asInt()).isEqualTo(2);
        assertThat(flipped.get("score").get("runs").asInt()).isEqualTo(0);
        assertThat(flipped.get("score").get("legalBalls").asInt()).isEqualTo(0);
    }

    @Test
    public void AC_MAT_06_soloBatter_pairsOnlyAppliesToCompletedRunsButNotAwardsOrPenalties() {
        ReadyMatch m = readySoloMatch("mat06pairs");
        ApiClient api = m.organizer().api();
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        UUID striker = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 0);
        UUID nonStriker = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 1);
        UUID bowler = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 0);

        String wicket = "{\"ballNumber\":1,\"control\":\"WICKET\",\"dismissal\":\"RUN_OUT\","
                + "\"dismissedSquadMemberId\":\"" + nonStriker + "\",\"bowlerSquadMemberId\":\"" + bowler
                + "\",\"strikerSquadMemberId\":\"" + striker + "\",\"nonStrikerSquadMemberId\":\""
                + nonStriker + "\"}";
        JsonNode afterWicket = api.post(base + "/balls", wicket, "Idempotency-Key", UUID.randomUUID().toString())
                .expect(200).json();
        assertThat(afterWicket.get("score").get("wickets").asInt()).isEqualTo(1);
        assertThat(afterWicket.get("striker").asString()).isEqualTo(striker.toString());

        JsonNode afterSoloOne = scoreRuns(api, base, 2, "RUNS", 1, bowler, striker);
        assertThat(afterSoloOne.get("score").get("runs").asInt()).isZero();
        assertThat(afterSoloOne.get("striker").asString()).isEqualTo(striker.toString());

        JsonNode afterOneDay = scoreRuns(api, base, 3, "ONE", 0, bowler, striker);
        assertThat(afterOneDay.get("score").get("runs").asInt()).isEqualTo(1);
        JsonNode afterThreeRuns = scoreRuns(api, base, 4, "RUNS", 3, bowler, striker);
        assertThat(afterThreeRuns.get("score").get("runs").asInt()).isEqualTo(3);
        JsonNode afterWide = scoreRuns(api, base, 5, "WIDE", 1, bowler, striker);
        assertThat(afterWide.get("score").get("runs").asInt()).isEqualTo(4); // completed single ignored; wide penalty counts
        JsonNode afterNoBall = scoreRuns(api, base, 6, "NO_BALL", 1, bowler, striker);
        assertThat(afterNoBall.get("score").get("runs").asInt()).isEqualTo(5); // completed single ignored; no-ball penalty counts
        assertThat(afterNoBall.get("striker").asString()).isEqualTo(striker.toString());
    }

    private JsonNode scoreRuns(ApiClient api, String base, int number, String control, int runs, UUID bowler,
                              UUID striker) {
        String body = "{\"ballNumber\":" + number + ",\"control\":\"" + control + "\",\"runs\":" + runs
                + ",\"bowlerSquadMemberId\":\"" + bowler + "\",\"strikerSquadMemberId\":\"" + striker + "\"}";
        return api.post(base + "/balls", body, "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
    }

    private UUID memberOf(ApiClient api, UUID tid, UUID matchId, UUID teamId, int index) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId + "/eligible-players")
                .expect(200).json();
        return UUID.fromString(eligible.get(index).get("squadMemberId").asString());
    }
}
