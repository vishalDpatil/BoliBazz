package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import com.bolibazz.support.SseListener;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** Acceptance criteria AC-ACC-02/04/06/08/09 and AC-SCO-12 (scorer scope, registration URL scope, live ball updates). */
public class ScorerAccessAndLiveIT extends ScoringTestSupport {

    private String scoring(ReadyMatch m) {
        return "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
    }

    private UUID member(ApiClient api, ReadyMatch m, UUID team, int index) {
        return UUID.fromString(api.get("/api/v1/tournaments/" + m.tid() + "/fixtures/" + m.matchId() + "/lineups/" + team
                + "/eligible-players").expect(200).json().get(index).get("squadMemberId").asString());
    }

    private String ballBody(int n, String control, UUID bowler, UUID striker, UUID nonStriker) {
        return "{\"ballNumber\":" + n + ",\"control\":\"" + control + "\",\"bowlerSquadMemberId\":\"" + bowler
                + "\",\"strikerSquadMemberId\":\"" + striker + "\",\"nonStrikerSquadMemberId\":\"" + nonStriker + "\"}";
    }

    @Test
    public void AC_ACC_02_scorerOfOneTournament_isRefusedOnAnotherTournamentsFixture() {
        ReadyMatch diwali = readyMatch("acc02a");
        ReadyMatch sunday = readyMatch("acc02b");
        ApiClient scorer = diwali.scorerApi();
        String other = "/api/v1/scorer/matches/" + sunday.matchId() + "/scoring";

        scorer.get(other).expect(404);
        scorer.get(other + "/deliveries").expect(404);
        scorer.post(other + "/toss", "{\"wonByTeamId\":\"" + sunday.homeTeamId() + "\",\"decision\":\"BAT\"}",
                "If-Match", String.valueOf(sunday.version())).expect(404);
        scorer.post(other + "/balls", ballBody(1, "DOT", sunday.awayTeamId(), sunday.homeTeamId(), sunday.homeTeamId()),
                "Idempotency-Key", UUID.randomUUID().toString()).expect(404);
        assertThat(scorer.get("/api/v1/scorer/fixtures").expect(200).body()).doesNotContain(sunday.matchId().toString());
        // and the organizer-side API of the other tournament is closed to a scorer session
        scorer.get("/api/v1/tournaments/" + sunday.tid() + "/fixtures").expect(403);
    }

    @Test
    public void AC_ACC_04_registrationUrl_exposesOnlyTheApplicationForm() {
        ReadyMatch m = readyMatch("acc04");
        String token = registrationToken(m.organizer().api(), m.tid());

        JsonNode info = anonymous().get("/api/v1/register/" + token).expect(200).json();
        List<String> fields = new ArrayList<>();
        info.propertyNames().forEach(fields::add);
        assertThat(fields).containsExactlyInAnyOrder("tournamentName", "registrationFeeInr", "photoRequired");

        // The registration token is not a viewer code and gives no session: nothing else opens with it.
        for (String path : new String[] {"/auction", "/squads", "/fixtures", "/standings", "/leaderboards"}) {
            assertThat(anonymous().get("/api/v1/viewer/" + token + path).status()).as(path).isIn(400, 404);
        }
        anonymous().get("/api/v1/tournaments/" + m.tid() + "/auction").expect(401);
        anonymous().get("/api/v1/tournaments/" + m.tid() + "/fixtures").expect(401);
    }

    @Test
    public void AC_ACC_06_scorerCannotApproveBidOrSeePayments_andOfficialCorrectionIsOnlyAProposal() {
        ReadyMatch m = readyMatch("acc06");
        ApiClient org = m.organizer().api();
        ApiClient scorer = m.scorerApi();
        String base = scoring(m);
        String viewer = viewerCode(org, m.tid());
        String t = "/api/v1/tournaments/" + m.tid();

        // Refused: approve a correction, approve a result, record a bid, view payments.
        scorer.post(base + "/corrections/" + UUID.randomUUID() + "/decide", "{\"approve\":true}").expect(403);
        scorer.post(base + "/confirm", "{}", "If-Match", "0").expect(403);
        scorer.post(t + "/auction/lots/" + UUID.randomUUID() + "/bids",
                "{\"teamId\":\"" + m.homeTeamId() + "\",\"amount\":100}", "If-Match", "0",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(403);
        scorer.get(t + "/applicants").expect(403);

        // Make the match Official (organizer path), then the scorer proposes a correction.
        JsonNode afterToss = toss(org, base, m.homeTeamId(), "BAT", m.version());
        UUID h0 = member(org, m, m.homeTeamId(), 0);
        UUID h1 = member(org, m, m.homeTeamId(), 1);
        UUID a0 = member(org, m, m.awayTeamId(), 0);
        UUID a1 = member(org, m, m.awayTeamId(), 1);
        JsonNode b1 = ball(org, base, 1, "ONE", a0, h0, h1);
        JsonNode inn2 = org.post(base + "/end-innings", "{}", "If-Match", b1.get("version").asString()).expect(200).json();
        JsonNode chase = ball(org, base, 1, "TWO", h0, a0, a1);
        JsonNode submitted = org.post(base + "/submit", "{}", "If-Match", chase.get("version").asString()).expect(200).json();
        JsonNode official = org.post(base + "/confirm", "{}", "If-Match", submitted.get("version").asString()).expect(200).json();
        assertThat(official.get("status").asString()).isEqualTo("OFFICIAL");
        assertThat(inn2.get("currentInnings").asString()).isEqualTo("2");

        JsonNode deliveries = org.get(base + "/deliveries").expect(200).json();
        UUID deliveryId = UUID.fromString(deliveries.get(0).get("id").asString());
        String scorerBase = "/api/v1/scorer/matches/" + m.matchId() + "/scoring";
        JsonNode proposal = scorer.post(scorerBase + "/corrections",
                "{\"deliveryId\":\"" + deliveryId + "\",\"proposedChange\":{\"control\":\"TWO\"},\"reason\":\"Wrong run count\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
        assertThat(proposal.get("status").asString()).isEqualTo("PENDING");

        // Nothing changed: still Official, same score, until the organizer approves.
        JsonNode view = anonymous().get("/api/v1/viewer/" + viewer + "/matches/" + m.matchId() + "/scoring").expect(200).json();
        assertThat(view.get("status").asString()).isEqualTo("OFFICIAL");
        assertThat(view.get("score").get("runs").asInt()).isEqualTo(official.get("score").get("runs").asInt());
        assertThat(afterToss.get("status").asString()).isEqualTo("LIVE");
        assertThat(org.get(base + "/deliveries").expect(200).json().get(0).get("runsBatter").asInt()).isEqualTo(1);

        org.post(base + "/corrections/" + proposal.get("id").asString() + "/decide", "{\"approve\":true}").expect(200);
    }

    @Test
    public void AC_ACC_08_secondDeviceOfSameScorerLogin_seesSameMatchAndCannotDoubleScoreABall() {
        ReadyMatch m = readyMatch("acc08");
        ApiClient org = m.organizer().api();
        String base = scoring(m);
        toss(org, base, m.homeTeamId(), "BAT", m.version());
        UUID h0 = member(org, m, m.homeTeamId(), 0);
        UUID h1 = member(org, m, m.homeTeamId(), 1);
        UUID a0 = member(org, m, m.awayTeamId(), 0);

        // Same scorer login on two phones: reset to a known password, then sign in twice.
        String tid = "/api/v1/tournaments/" + m.tid();
        String temp = org.post(tid + "/access/scorer/reset-password", null).expect(200).json().get("temporaryPassword").asString();
        String user = org.get(tid + "/access").json().get("scorer").get("username").asString();
        String pw = "pw-" + UUID.randomUUID();
        ApiClient phone1 = anonymous();
        phone1.post("/api/v1/auth/scorer/login", "{\"username\":\"" + user + "\",\"password\":\"" + temp + "\"}").expect(200);
        phone1.post("/api/v1/auth/change-password", "{\"currentPassword\":\"" + temp + "\",\"newPassword\":\"" + pw + "\"}").expect(204);
        ApiClient phone2 = anonymous();
        phone2.post("/api/v1/auth/scorer/login", "{\"username\":\"" + user + "\",\"password\":\"" + pw + "\"}").expect(200);

        String sBase = "/api/v1/scorer/matches/" + m.matchId() + "/scoring";
        ball(phone1, sBase, 1, "ONE", a0, h0, h1);
        assertThat(phone2.get(sBase).expect(200).json().get("score").get("legalBalls").asInt()).isEqualTo(1);
        ApiClient.Response dup = phone2.post(sBase + "/balls", ballBody(2, "ONE", a0, h0, h1),
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(dup.status()).isEqualTo(409);
        assertThat(dup.code()).isEqualTo("SCORED_ON_ANOTHER_DEVICE");
        assertThat(dup.body()).contains("This match is being scored on another device.");
        assertThat(phone1.get(sBase).expect(200).json().get("score").get("runs").asInt()).isEqualTo(1);
        ball(phone1, sBase, 2, "DOT", a0, h0, h1); // the first phone carries on

        // Explicit takeover transfers the device lock to phone2 and blocks phone1.
        phone2.post(sBase + "/takeover", null).expect(200);
        ball(phone2, sBase, 3, "DOT", a0, h0, h1);
        ApiClient.Response phone1AfterTakeover = phone1.post(sBase + "/balls", ballBody(4, "ONE", a0, h0, h1),
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(phone1AfterTakeover.status()).isEqualTo(409);
        assertThat(phone1AfterTakeover.code()).isEqualTo("SCORED_ON_ANOTHER_DEVICE");
    }

    @Test
    public void AC_ACC_09_organizerCanStartAndScoreAnotherMatchWhileScorerHasOneLive() {
        ReadyMatch a = readyMatch("acc09");
        ApiClient org = a.organizer().api();
        String aBase = "/api/v1/scorer/matches/" + a.matchId() + "/scoring";
        a.scorerApi().post(aBase + "/toss", "{\"wonByTeamId\":\"" + a.homeTeamId() + "\",\"decision\":\"BAT\"}",
                "If-Match", String.valueOf(a.version())).expect(200);
        assertThat(org.get(scoring(a)).expect(200).json().get("status").asString()).isEqualTo("LIVE");

        // Match B: lock lineups for both teams, then the organizer tosses and scores it.
        JsonNode fixtures = listFixtures(org, a.tid());
        JsonNode b = null;
        for (JsonNode f : fixtures) {
            if (!f.get("id").asString().equals(a.matchId().toString())) {
                b = f;
                break;
            }
        }
        UUID bId = UUID.fromString(b.get("id").asString());
        UUID home = UUID.fromString(b.get("homeTeam").get("teamId").asString());
        UUID away = UUID.fromString(b.get("awayTeam").get("teamId").asString());
        int version = b.get("version").asInt();
        for (UUID team : new UUID[] {home, away}) {
            String lineupPath = "/api/v1/tournaments/" + a.tid() + "/fixtures/" + bId + "/lineups/" + team;
            List<String> ids = new ArrayList<>();
            org.get(lineupPath + "/eligible-players").expect(200).json().forEach(p -> ids.add(p.get("squadMemberId").asString()));
            version = org.post(lineupPath, "{\"squadMemberIds\":[\"" + String.join("\",\"", ids) + "\"]}",
                    "If-Match", String.valueOf(version)).expect(200).json().get("match").get("version").asInt();
        }
        String bBase = "/api/v1/tournaments/" + a.tid() + "/matches/" + bId + "/scoring";
        assertThat(toss(org, bBase, home, "BAT", version).get("status").asString()).isEqualTo("LIVE");
        List<UUID> bat = new ArrayList<>();
        List<UUID> bowl = new ArrayList<>();
        org.get("/api/v1/tournaments/" + a.tid() + "/fixtures/" + bId + "/lineups/" + home + "/eligible-players").json()
                .forEach(p -> bat.add(UUID.fromString(p.get("squadMemberId").asString())));
        org.get("/api/v1/tournaments/" + a.tid() + "/fixtures/" + bId + "/lineups/" + away + "/eligible-players").json()
                .forEach(p -> bowl.add(UUID.fromString(p.get("squadMemberId").asString())));
        String bScorerBase = "/api/v1/scorer/matches/" + bId + "/scoring";
        assertThat(a.scorerApi().post(bScorerBase + "/balls", ballBody(1, "ONE", bowl.get(0), bat.get(0), bat.get(1)),
                "Idempotency-Key", UUID.randomUUID().toString()).expect(409).code())
                .isEqualTo("SCORER_MATCH_IN_PROGRESS");
        assertThat(a.scorerApi().post(bScorerBase + "/takeover", null).expect(409).code())
                .isEqualTo("SCORER_MATCH_IN_PROGRESS");
        JsonNode scored = ball(org, bBase, 1, "ONE", bowl.get(0), bat.get(0), bat.get(1));
        assertThat(scored.get("score").get("runs").asInt()).isEqualTo(1);
        assertThat(org.get(bBase + "/deliveries").expect(200).json().get(0).get("enteredBy").asString()).isEqualTo("ORGANIZER");
    }

    @Test
    public void AC_ACC_09_scorerStartingMatchBWhileMatchAIsLive_isBlockedUntilAIsSuspended() {
        ReadyMatch a = readyMatch("acc09b");
        ApiClient org = a.organizer().api();
        String aBase = "/api/v1/scorer/matches/" + a.matchId() + "/scoring";
        JsonNode tossed = a.scorerApi().post(aBase + "/toss", "{\"wonByTeamId\":\"" + a.homeTeamId() + "\",\"decision\":\"BAT\"}",
                "If-Match", String.valueOf(a.version())).expect(200).json();

        JsonNode b = null;
        for (JsonNode f : listFixtures(org, a.tid())) {
            if (!f.get("id").asString().equals(a.matchId().toString())) {
                b = f;
                break;
            }
        }
        UUID bId = UUID.fromString(b.get("id").asString());
        UUID home = UUID.fromString(b.get("homeTeam").get("teamId").asString());
        UUID away = UUID.fromString(b.get("awayTeam").get("teamId").asString());
        int version = b.get("version").asInt();
        for (UUID team : new UUID[] {home, away}) {
            String lineupPath = "/api/v1/tournaments/" + a.tid() + "/fixtures/" + bId + "/lineups/" + team;
            List<String> ids = new ArrayList<>();
            org.get(lineupPath + "/eligible-players").expect(200).json().forEach(p -> ids.add(p.get("squadMemberId").asString()));
            version = org.post(lineupPath, "{\"squadMemberIds\":[\"" + String.join("\",\"", ids) + "\"]}",
                    "If-Match", String.valueOf(version)).expect(200).json().get("match").get("version").asInt();
        }
        String bScorer = "/api/v1/scorer/matches/" + bId + "/scoring";
        String bToss = "{\"wonByTeamId\":\"" + home + "\",\"decision\":\"BAT\"}";
        ApiClient.Response blocked = a.scorerApi().post(bScorer + "/toss", bToss, "If-Match", String.valueOf(version));
        assertThat(blocked.status()).isEqualTo(409);
        assertThat(blocked.body()).contains("Finish or suspend ").contains(" first.");

        a.scorerApi().post(aBase + "/suspend", "{}", "If-Match", String.valueOf(tossed.get("version").asInt())).expect(200);
        a.scorerApi().post(bScorer + "/toss", bToss, "If-Match", String.valueOf(version)).expect(200);
    }

    @Test
    public void AC_ACC_09_concurrentScorerTossesClaimOnlyOneMatch() throws Exception {
        ReadyMatch first = readyMatch("acc09parallel");
        ApiClient organizer = first.organizer().api();
        JsonNode second = listFixtures(organizer, first.tid()).get(1);
        UUID secondId = UUID.fromString(second.get("id").asString());
        UUID home = UUID.fromString(second.get("homeTeam").get("teamId").asString());
        UUID away = UUID.fromString(second.get("awayTeam").get("teamId").asString());
        JsonNode homeLineup = submitFullLineup(organizer, first.tid(), secondId, home, second.get("version").asInt());
        JsonNode awayLineup = submitFullLineup(organizer, first.tid(), secondId, away,
                homeLineup.get("match").get("version").asInt());
        int secondVersion = awayLineup.get("match").get("version").asInt();

        CountDownLatch ready = new CountDownLatch(2);
        try (var requests = Executors.newFixedThreadPool(2)) {
            var firstToss = requests.submit(() -> concurrentScorerToss(first.scorerApi(), first.matchId(),
                    first.homeTeamId(), first.version(), ready));
            var secondToss = requests.submit(() -> concurrentScorerToss(first.scorerApi(), secondId, home,
                    secondVersion, ready));
            List<ApiClient.Response> results = List.of(firstToss.get(10, TimeUnit.SECONDS),
                    secondToss.get(10, TimeUnit.SECONDS));
            assertThat(results).extracting(ApiClient.Response::status).containsExactlyInAnyOrder(200, 409);
            assertThat(results).filteredOn(response -> response.status() == 409)
                    .extracting(ApiClient.Response::code).containsExactly("SCORER_MATCH_IN_PROGRESS");
        }
    }

    private ApiClient.Response concurrentScorerToss(ApiClient scorer, UUID matchId, UUID home, int version,
                                                   CountDownLatch ready) throws InterruptedException {
        ready.countDown();
        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        return scorer.post("/api/v1/scorer/matches/" + matchId + "/scoring/toss",
                "{\"wonByTeamId\":\"" + home + "\",\"decision\":\"BAT\"}", "If-Match", String.valueOf(version));
    }

    @Test
    public void AC_SCO_12_recordedBall_reachesViewersWithin3Seconds() throws Exception {
        ReadyMatch m = readyMatch("sco12");
        String viewer = viewerCode(m.organizer().api(), m.tid());
        ApiClient org = m.organizer().api();
        String base = scoring(m);
        toss(org, base, m.homeTeamId(), "BAT", m.version());
        UUID h0 = member(org, m, m.homeTeamId(), 0);
        UUID h1 = member(org, m, m.homeTeamId(), 1);
        UUID a0 = member(org, m, m.awayTeamId(), 0);

        try (SseListener feed = new SseListener("http://localhost:" + env.getProperty("local.server.port")
                + "/api/v1/viewer/" + viewer + "/stream")) {
            ball(m.scorerApi(), "/api/v1/scorer/matches/" + m.matchId() + "/scoring", 1, "TWO", a0, h0, h1);
            long ms = feed.awaitMillis("BALL_RECORDED", 3000);
            assertThat(ms).as("BALL_RECORDED event reached the viewer stream").isNotNegative().isLessThanOrEqualTo(3000);
        }
        JsonNode pub = anonymous().get("/api/v1/viewer/" + viewer + "/matches/" + m.matchId() + "/scoring").expect(200).json();
        assertThat(pub.get("score").get("runs").asInt()).isEqualTo(2);
        assertThat(pub.get("score").get("legalBalls").asInt()).isEqualTo(1);
    }
}
