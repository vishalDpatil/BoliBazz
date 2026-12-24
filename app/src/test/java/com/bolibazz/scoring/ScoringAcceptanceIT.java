package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC_SCO_11, AC_SCO_14, AC_SCO_15, AC_INT_01 (reduced overs), AC_MAT_04, AC_INT_07, AC_WDR_06. */
public class ScoringAcceptanceIT extends ScoringTestSupport {

    private UUID member(ApiClient api, ReadyMatch m, UUID teamId, int i) {
        return UUID.fromString(api.get("/api/v1/tournaments/" + m.tid() + "/fixtures/" + m.matchId() + "/lineups/" + teamId
                + "/eligible-players").expect(200).json().get(i).get("squadMemberId").asString());
    }

    private String body(int n, String control, UUID bowler, UUID striker, UUID non) {
        return "{\"ballNumber\":" + n + ",\"control\":\"" + control + "\",\"bowlerSquadMemberId\":\"" + bowler
                + "\",\"strikerSquadMemberId\":\"" + striker + "\",\"nonStrikerSquadMemberId\":\"" + non + "\"}";
    }

    @Test
    public void AC_SCO_11_scorerRetriesSameOneDAfterNetworkDrop_ballIsRecordedOnce() {
        ReadyMatch m = readyMatch("sco11");
        ApiClient org = m.organizer().api();
        toss(org, "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring", m.homeTeamId(), "BAT", m.version());
        UUID h0 = member(org, m, m.homeTeamId(), 0);
        UUID h1 = member(org, m, m.homeTeamId(), 1);
        UUID a0 = member(org, m, m.awayTeamId(), 0);
        String base = "/api/v1/scorer/matches/" + m.matchId() + "/scoring";
        String key = UUID.randomUUID().toString();
        String ball1 = body(1, "ONE", a0, h0, h1);

        m.scorerApi().post(base + "/balls", ball1, "Idempotency-Key", key).expect(200); // response lost
        JsonNode retried = m.scorerApi().post(base + "/balls", ball1, "Idempotency-Key", key).expect(200).json();

        assertThat(retried.get("score").get("runs").asInt()).isEqualTo(1);
        assertThat(retried.get("score").get("legalBalls").asInt()).isEqualTo(1);
        assertThat(m.scorerApi().get(base + "/deliveries").expect(200).json().size()).isEqualTo(1);
        // The next ball is number 2, proving the retry didn't consume a slot.
        m.scorerApi().post(base + "/balls", body(2, "DOT", a0, h0, h1), "Idempotency-Key", UUID.randomUUID().toString()).expect(200);
    }

    @Test
    public void AC_SCO_14_seventhBallStartsOverTwo_withADifferentBowler_andBattersChangeEnds() {
        ReadyMatch m = readyMatch("sco14");
        ApiClient api = m.organizer().api();
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        UUID h0 = member(api, m, m.homeTeamId(), 0);
        UUID h1 = member(api, m, m.homeTeamId(), 1);
        UUID a0 = member(api, m, m.awayTeamId(), 0);
        UUID a1 = member(api, m, m.awayTeamId(), 1);
        JsonNode view = null;
        for (int b = 1; b <= 6; b++) {
            view = ball(api, base, b, "DOT", a0, h0, h1);
        }
        // The server derives the new ends: h1 now faces, whatever the client sends next.
        assertThat(view.get("striker").asString()).isEqualTo(h1.toString());
        assertThat(view.get("nonStriker").asString()).isEqualTo(h0.toString());

        ApiClient.Response same = api.post(base + "/balls", body(7, "DOT", a0, h1, h0),
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(same.status()).isEqualTo(422);
        assertThat(same.code()).isEqualTo("BOWLER_CONSECUTIVE_OVERS");
        assertThat(same.body()).contains("The same bowler can't bowl two overs in a row");

        ball(api, base, 7, "DOT", a1, h0, h1); // client sends the old ends; the server still puts h1 on strike
        JsonNode last = api.get(base + "/deliveries").expect(200).json();
        JsonNode seventh = last.get(last.size() - 1);
        assertThat(seventh.get("overNumber").asInt()).isEqualTo(2);
        assertThat(seventh.get("ballInOver").asInt()).isEqualTo(1);
    }

    @Test
    public void AC_SCO_15_completedRunOnNonZoneBall_creditsStrikerCountsBallAndChangesEnds() {
        ReadyMatch m = readyMatch("sco15");
        ApiClient api = m.organizer().api();
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        UUID h0 = member(api, m, m.homeTeamId(), 0);
        UUID h1 = member(api, m, m.homeTeamId(), 1);
        UUID a0 = member(api, m, m.awayTeamId(), 0);

        JsonNode view = api.post(base + "/balls", "{\"ballNumber\":1,\"control\":\"RUNS\",\"runs\":1,\"bowlerSquadMemberId\":\""
                + a0 + "\",\"strikerSquadMemberId\":\"" + h0 + "\",\"nonStrikerSquadMemberId\":\"" + h1 + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
        assertThat(view.get("score").get("runs").asInt()).isEqualTo(1);
        assertThat(view.get("score").get("legalBalls").asInt()).isEqualTo(1);
        assertThat(view.get("striker").asString()).isEqualTo(h1.toString());
        JsonNode d = api.get(base + "/deliveries").expect(200).json().get(0);
        assertThat(d.get("runsBatter").asInt()).isEqualTo(1);
        assertThat(d.get("isLegal").asBoolean()).isTrue();

        // No-ball with one completed run: team 2, batter 1, ball doesn't count.
        view = api.post(base + "/balls", "{\"ballNumber\":2,\"control\":\"NO_BALL\",\"runs\":1,\"bowlerSquadMemberId\":\""
                + a0 + "\",\"strikerSquadMemberId\":\"" + h1 + "\",\"nonStrikerSquadMemberId\":\"" + h0 + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
        assertThat(view.get("score").get("runs").asInt()).isEqualTo(3);
        assertThat(view.get("score").get("legalBalls").asInt()).isEqualTo(1);

        ApiClient.Response none = api.post(base + "/balls", body(3, "RUNS", a0, h0, h1),
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(none.status()).isEqualTo(422);
        assertThat(none.body()).contains("Enter the number of runs the batters completed");
    }

    @Test
    public void AC_SCO_01_unknownControl_isRefusedWithAPlainEnglish422() {
        ReadyMatch m = readyMatch("sco01");
        ApiClient api = m.organizer().api();
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        ApiClient.Response r = api.post(base + "/balls", body(1, "FOUR", member(api, m, m.awayTeamId(), 0),
                member(api, m, m.homeTeamId(), 0), member(api, m, m.homeTeamId(), 1)),
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.body()).contains("Choose a valid ball outcome.");
    }

    @Test
    public void AC_INT_01_organizerReducesOversBeforeToss_matchUsesReducedOvers() {
        ReadyMatch m = readyMatch("int01");
        ApiClient api = m.organizer().api();
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        int full = api.get(base).expect(200).json().get("oversLimit").asInt();
        assertThat(full).isGreaterThan(1);

        ApiClient.Response tooMany = api.post(base + "/overs", "{\"overs\":" + (full + 1) + "}", "If-Match", String.valueOf(m.version()));
        assertThat(tooMany.status()).isEqualTo(422);
        assertThat(tooMany.body()).contains("Choose between 1 and " + full + " overs per side.");
        // Scorer endpoint enforces the same 1..full validation before the toss.
        ApiClient.Response scorerTooMany = m.scorerApi().post("/api/v1/scorer/matches/" + m.matchId() + "/scoring/overs",
                "{\"overs\":" + (full + 1) + "}", "If-Match", String.valueOf(m.version()));
        assertThat(scorerTooMany.status()).isEqualTo(422);
        assertThat(scorerTooMany.body()).contains("Choose between 1 and " + full + " overs per side.");

        JsonNode reduced = api.post(base + "/overs", "{\"overs\":1}", "If-Match", String.valueOf(m.version())).expect(200).json();
        assertThat(reduced.get("oversLimit").asInt()).isEqualTo(1);
        JsonNode afterToss = toss(api, base, m.homeTeamId(), "BAT", reduced.get("version").asInt());
        ApiClient.Response late = api.post(base + "/overs", "{\"overs\":1}", "If-Match", String.valueOf(afterToss.get("version").asInt()));
        assertThat(late.status()).isEqualTo(422);
        assertThat(late.body()).contains("Overs can only be reduced before the toss.");

        UUID h0 = member(api, m, m.homeTeamId(), 0);
        UUID h1 = member(api, m, m.homeTeamId(), 1);
        UUID a0 = member(api, m, m.awayTeamId(), 0);
        JsonNode view = null;
        for (int b = 1; b <= 6; b++) {
            view = ball(api, base, b, "DOT", a0, h0, h1);
        }
        // One reduced over ends innings 1 (the full quota would not).
        assertThat(view.get("currentInnings").asString()).isEqualTo("2");
    }

    @Test
    public void innings2AllOutBlocksFurtherBallsAndSupportsNoBallBoundary() {
        ReadyMatch m = readyMatch("allout2");
        ApiClient api = m.organizer().api();
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        toss(api, base, m.homeTeamId(), "BAT", m.version());

        UUID h0 = member(api, m, m.homeTeamId(), 0);
        UUID h1 = member(api, m, m.homeTeamId(), 1);
        UUID a0 = member(api, m, m.awayTeamId(), 0);
        UUID a1 = member(api, m, m.awayTeamId(), 1);

        // Innings 1: No-ball + 6 (1 extra + 6 batter runs = 7), then end innings 1.
        JsonNode nbSix = api.post(base + "/balls",
                "{\"ballNumber\":1,\"control\":\"NO_BALL\",\"runs\":6,\"bowlerSquadMemberId\":\"" + a0
                        + "\",\"strikerSquadMemberId\":\"" + h0 + "\",\"nonStrikerSquadMemberId\":\"" + h1 + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
        assertThat(nbSix.get("score").get("runs").asInt()).isEqualTo(7);
        assertThat(nbSix.get("freeHitPending").asBoolean()).isTrue();
        api.post(base + "/end-innings", "{}", "If-Match", nbSix.get("version").asString()).expect(200);

        // Innings 2: dismiss lineupSize - 1 batters -> all out.
        int lineupSize = 0;
        for (JsonNode entry : api.get(base + "/roster").expect(200).json()) {
            if (m.awayTeamId().toString().equals(entry.get("teamId").asString())) {
                lineupSize++;
            }
        }
        for (int w = 0; w < lineupSize - 1; w++) {
            UUID striker = member(api, m, m.awayTeamId(), w);
            UUID nonStriker = member(api, m, m.awayTeamId(), w + 1);
            // Bowl a wide first so freeHitPending (if any) isn't active, or use RUN_OUT; here ball 1 is not free hit.
            api.post(base + "/balls",
                    "{\"ballNumber\":" + (w + 1) + ",\"control\":\"WICKET\",\"dismissal\":\"BOWLED\","
                            + "\"dismissedSquadMemberId\":\"" + striker + "\","
                            + "\"bowlerSquadMemberId\":\"" + h0 + "\","
                            + "\"strikerSquadMemberId\":\"" + striker + "\","
                            + "\"nonStrikerSquadMemberId\":\"" + nonStriker + "\"}",
                    "Idempotency-Key", UUID.randomUUID().toString()).expect(200);
        }

        // Next ball in innings 2 must be blocked with 409 INNINGS_COMPLETE.
        ApiClient.Response extra = api.post(base + "/balls",
                "{\"ballNumber\":" + lineupSize + ",\"control\":\"DOT\",\"bowlerSquadMemberId\":\"" + h0
                        + "\",\"strikerSquadMemberId\":\"" + a1 + "\",\"nonStrikerSquadMemberId\":\"" + a0 + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(extra.status()).isEqualTo(409);
        assertThat(extra.code()).isEqualTo("INNINGS_COMPLETE");
    }

    @Test
    public void midOverBowlerChangeIsBlockedWith422() {
        ReadyMatch m = readyMatch("midover");
        ApiClient api = m.organizer().api();
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        toss(api, base, m.homeTeamId(), "BAT", m.version());

        UUID h0 = member(api, m, m.homeTeamId(), 0);
        UUID h1 = member(api, m, m.homeTeamId(), 1);
        UUID a0 = member(api, m, m.awayTeamId(), 0);
        UUID a1 = member(api, m, m.awayTeamId(), 1);

        ball(api, base, 1, "DOT", a0, h0, h1);
        ApiClient.Response r = api.post(base + "/balls", body(2, "DOT", a1, h0, h1),
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.code()).isEqualTo("BOWLER_MID_OVER_CHANGE");
    }

    @Test
    public void AC_MAT_05_bowlingPatternEnforcedOnBowlerSelection_specialPermissionOverrides() {
        MiniFixtures fx = setup("mat05", "LEAGUE", 3, "SINGLE", "TOP4", 3, 3);
        ApiClient api = fx.organizer().api();
        regenerate(api, fx.tid());
        JsonNode match = listFixtures(api, fx.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID home = UUID.fromString(match.get("homeTeam").get("teamId").asString());
        UUID away = UUID.fromString(match.get("awayTeam").get("teamId").asString());
        JsonNode afterHome = submitFullLineup(api, fx.tid(), matchId, home, match.get("version").asInt());
        JsonNode afterAway = submitFullLineup(api, fx.tid(), matchId, away, afterHome.get("match").get("version").asInt());
        int ver = afterAway.get("match").get("version").asInt();
        ReadyMatch m = new ReadyMatch(fx.organizer(), null, fx.tid(), matchId, home, away, ver);
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        toss(api, base, m.homeTeamId(), "BAT", m.version());

        UUID h0 = member(api, m, m.homeTeamId(), 0);
        UUID h1 = member(api, m, m.homeTeamId(), 1);
        UUID a0 = member(api, m, m.awayTeamId(), 0);
        UUID a1 = member(api, m, m.awayTeamId(), 1);

        // Over 1 bowled by a0 (6 dots).
        for (int b = 1; b <= 6; b++) {
            ball(api, base, b, "DOT", a0, h0, h1);
        }
        // Over 2 bowled by a1 (6 dots).
        for (int b = 7; b <= 12; b++) {
            ball(api, base, b, "DOT", a1, h0, h1);
        }
        // Over 3: reusing a0 under FRESH_EVERY_OVER without special permission is blocked (422 BOWLER_OVER_LIMIT_REACHED).
        ApiClient.Response blocked = api.post(base + "/balls", body(13, "DOT", a0, h0, h1),
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(blocked.status()).isEqualTo(422);
        assertThat(blocked.code()).isEqualTo("BOWLER_OVER_LIMIT_REACHED");

        // With specialBowlerPermission=true, reusing a0 (non-consecutive) succeeds.
        String overrideBody = "{\"ballNumber\":13,\"control\":\"DOT\",\"bowlerSquadMemberId\":\"" + a0
                + "\",\"strikerSquadMemberId\":\"" + h0 + "\",\"nonStrikerSquadMemberId\":\"" + h1
                + "\",\"specialBowlerPermission\":true}";
        api.post(base + "/balls", overrideBody, "Idempotency-Key", UUID.randomUUID().toString()).expect(200);
    }

    @Test
    public void AC_MAT_04_playerAuctionedAsBatsman_canBeSelectedToBowl() {
        ReadyMatch m = readyMatch("mat04");
        ApiClient api = m.organizer().api();
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        JsonNode eligible = api.get("/api/v1/tournaments/" + m.tid() + "/fixtures/" + m.matchId() + "/lineups/"
                + m.awayTeamId() + "/eligible-players").expect(200).json();
        assertThat(eligible.get(0).get("role").asString()).isEqualTo("BATSMAN");
        UUID batsman = UUID.fromString(eligible.get(0).get("squadMemberId").asString());
        JsonNode view = ball(api, base, 1, "DOT", batsman, member(api, m, m.homeTeamId(), 0), member(api, m, m.homeTeamId(), 1));
        assertThat(view.get("bowler").asString()).isEqualTo(batsman.toString());
    }

    @Test
    public void AC_INT_07_walkoverIsUnavailableOnceTheTossIsRecorded() {
        ReadyMatch m = readyMatch("int07");
        ApiClient api = m.organizer().api();
        JsonNode afterToss = toss(api, "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring",
                m.homeTeamId(), "BAT", m.version());
        ApiClient.Response r = api.post("/api/v1/tournaments/" + m.tid() + "/fixtures/" + m.matchId() + "/walkover",
                "{\"presentTeamId\":\"" + m.homeTeamId() + "\",\"reason\":\"late\"}",
                "If-Match", String.valueOf(afterToss.get("version").asInt()));
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.code()).isEqualTo("WALKOVER_NOT_ALLOWED");
    }

    @Test
    public void AC_WDR_06_withdrawnPlayersFiguresRemain_andReplacementIsOfferedForUnlockedFixtures() {
        ReadyMatch m = readyMatch("wdr06");
        ApiClient api = m.organizer().api();
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        UUID arjun = member(api, m, m.homeTeamId(), 0);
        UUID other = member(api, m, m.homeTeamId(), 1);
        UUID bowler = member(api, m, m.awayTeamId(), 0);
        ball(api, base, 1, "TWO", bowler, arjun, other);
        ball(api, base, 2, "TWO", bowler, arjun, other);

        api.post("/api/v1/tournaments/" + m.tid() + "/squads/members/" + arjun + "/withdraw", "{\"reason\":\"Injured\"}").expect(200);

        JsonNode view = anonymous().get("/api/v1/viewer/" + viewerCode(api, m.tid()) + "/matches/" + m.matchId() + "/scoring")
                .expect(200).json();
        JsonNode line = null;
        for (JsonNode b : view.get("battingCard")) {
            if (b.get("squadMemberId").asString().equals(arjun.toString())) {
                line = b;
            }
        }
        assertThat(line).isNotNull();
        assertThat(line.get("runs").asInt()).isEqualTo(4);

        UUID kiranApplicant = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO applicant (id, tournament_id, name, phone, declared_batting, declared_bowling,
                    submitted_by, status, payment_verified_at)
                VALUES (:id, :tid, 'Kiran', '9000000000', true, true, 'SELF', 'PAYMENT_VERIFIED', now())""")
                .param("id", kiranApplicant).param("tid", m.tid()).update();
        JsonNode replaced = api.post("/api/v1/tournaments/" + m.tid() + "/squads/members/" + arjun + "/replace",
                "{\"applicantId\":\"" + kiranApplicant + "\",\"role\":\"ALL_ROUNDER\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
        assertThat(replaced.toString()).contains("REPLACEMENT");

        // A fixture of the same team whose lineup isn't locked yet: Arjun is gone, the replacement is pickable.
        JsonNode fixtures = listFixtures(api, m.tid());
        boolean checked = false;
        for (JsonNode f : fixtures) {
            String id = f.get("id").asString();
            if (id.equals(m.matchId().toString()) || f.get("homeTeam").isNull() || f.get("awayTeam").isNull()) {
                continue;
            }
            String home = f.get("homeTeam").get("teamId").asString();
            String away = f.get("awayTeam").get("teamId").asString();
            UUID mine = m.homeTeamId();
            if (!home.equals(mine.toString()) && !away.equals(mine.toString())) {
                continue;
            }
            String list = api.get("/api/v1/tournaments/" + m.tid() + "/fixtures/" + id + "/lineups/" + mine
                    + "/eligible-players").expect(200).json().toString();
            assertThat(list).contains("Kiran").doesNotContain(arjun.toString());
            checked = true;
            break;
        }
        assertThat(checked).isTrue();
    }
}
