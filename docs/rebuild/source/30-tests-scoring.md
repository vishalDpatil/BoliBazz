# Backend tests: scoring

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/test/java/com/bolibazz/scoring/CorrectionAcceptanceIT.java` | 274 |
| `app/src/test/java/com/bolibazz/scoring/CorrectionIT.java` | 158 |
| `app/src/test/java/com/bolibazz/scoring/LiveScoringIT.java` | 139 |
| `app/src/test/java/com/bolibazz/scoring/PublicScoringPrivacyIT.java` | 36 |
| `app/src/test/java/com/bolibazz/scoring/ReopenOfficialResultIT.java` | 123 |
| `app/src/test/java/com/bolibazz/scoring/RepeatBowlerConfirmationIT.java` | 118 |
| `app/src/test/java/com/bolibazz/scoring/ScorerAccessAndLiveIT.java` | 247 |
| `app/src/test/java/com/bolibazz/scoring/ScoringAcceptanceIT.java` | 240 |
| `app/src/test/java/com/bolibazz/scoring/ScoringIsolationIT.java` | 30 |
| `app/src/test/java/com/bolibazz/scoring/ScoringTestSupport.java` | 74 |
| `app/src/test/java/com/bolibazz/scoring/SuperOverIT.java` | 128 |
| `app/src/test/java/com/bolibazz/scoring/SuspendResumeIT.java` | 74 |
| `app/src/test/java/com/bolibazz/scoring/rules/BowlerEligibilityTest.java` | 61 |
| `app/src/test/java/com/bolibazz/scoring/rules/CorrectionImpactTest.java` | 170 |
| `app/src/test/java/com/bolibazz/scoring/rules/DeliveryOutcomeTest.java` | 133 |
| `app/src/test/java/com/bolibazz/scoring/rules/InningsCompletionTest.java` | 87 |
| `app/src/test/java/com/bolibazz/scoring/rules/MatchResultCalculatorTest.java` | 73 |
| `app/src/test/java/com/bolibazz/scoring/rules/OverHistoryTest.java` | 38 |
| `app/src/test/java/com/bolibazz/scoring/rules/RunCountingTest.java` | 29 |
| `app/src/test/java/com/bolibazz/scoring/rules/ScoringAcceptanceRulesTest.java` | 52 |
| `app/src/test/java/com/bolibazz/scoring/rules/SuperOverEligibilityTest.java` | 46 |

<!-- FILE: app/src/test/java/com/bolibazz/scoring/CorrectionAcceptanceIT.java -->
### `app/src/test/java/com/bolibazz/scoring/CorrectionAcceptanceIT.java`
```java
package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** AC-COR-04/05/09/11, AC-FIX-05, AC-INT-04, AC-SET-05: submit/return/confirm, corrections on Official results, locks. */
public class CorrectionAcceptanceIT extends ScoringTestSupport {

    @Test
    public void AC_COR_04_submittedScorecard_awaitsConfirmation_standingsUnchanged() {
        ReadyMatch m = readyMatch("cor04");
        String code = viewerCode(m.organizer().api(), m.tid());
        String base = playToSubmit(m);

        assertThat(statusMessage(code, m)).isEqualTo("Awaiting organizer confirmation");
        assertThat(viewerStandings(code)).isEmpty();

        confirm(m.organizer().api(), base);
        assertThat(viewerStandings(code)).hasSize(2);
    }

    @Test
    public void AC_COR_09_returnedScorecard_showsReturned_standingsUnchanged_scorerCanCorrectAndResubmit() {
        ReadyMatch m = readyMatch("cor09");
        ApiClient api = m.organizer().api();
        String code = viewerCode(api, m.tid());
        String base = playToSubmit(m);

        api.post(base + "/return", "{\"reason\":\"Check ball 1\"}", "If-Match", version(api, base)).expect(200);
        assertThat(statusMessage(code, m)).isEqualTo("Returned for correction");
        assertThat(viewerStandings(code)).isEmpty();

        String scorerBase = "/api/v1/scorer/matches/" + m.matchId() + "/scoring";
        UUID ball1 = UUID.fromString(api.get(base + "/deliveries").expect(200).json().get(0).get("id").asString());
        UUID corr = UUID.fromString(m.scorerApi().post(scorerBase + "/corrections",
                "{\"deliveryId\":\"" + ball1 + "\",\"proposedChange\":{\"control\":\"TWO\"},\"reason\":\"Was a four\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json().get("id").asString());
        api.post(base + "/corrections/" + corr + "/decide", "{\"approve\":true,\"approveVoid\":null}").expect(200);

        m.scorerApi().post(scorerBase + "/submit", "{}", "If-Match", version(api, base)).expect(200);
        assertThat(statusMessage(code, m)).isEqualTo("Awaiting organizer confirmation");
    }

    @Test
    public void AC_COR_11_officialResult_scorerCorrectionChangesNothingUntilApproved() {
        ReadyMatch m = readyMatch("cor11");
        ApiClient api = m.organizer().api();
        String code = viewerCode(api, m.tid());
        String base = playToSubmit(m);
        confirm(api, base);
        UUID home = m.homeTeamId();
        UUID away = m.awayTeamId();
        assertThat(rowOf(viewerStandings(code), home).get("won").asInt()).isEqualTo(1);

        // Innings 2's only ball (a dot) is corrected to a four: the chasing team would now win.
        UUID inn2Ball = UUID.fromString(api.get(base + "/deliveries").expect(200).json().get(1).get("id").asString());
        UUID corr = UUID.fromString(m.scorerApi().post("/api/v1/scorer/matches/" + m.matchId() + "/scoring/corrections",
                "{\"deliveryId\":\"" + inn2Ball + "\",\"proposedChange\":{\"control\":\"TWO\"},\"reason\":\"Was a four\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json().get("id").asString());

        assertThat(statusMessage(code, m)).isEqualTo("Under correction");
        assertThat(rowOf(viewerStandings(code), home).get("won").asInt()).isEqualTo(1);
        assertThat(rowOf(viewerStandings(code), away).get("won").asInt()).isZero();

        api.post(base + "/corrections/" + corr + "/decide", "{\"approve\":true,\"approveVoid\":null}").expect(200);
        assertThat(rowOf(viewerStandings(code), away).get("won").asInt()).isEqualTo(1);
        assertThat(rowOf(viewerStandings(code), home).get("won").asInt()).isZero();
    }

    @Test
    public void AC_COR_05_correctionAfterPlayoffFill_tableAndNrrUpdate() {
        MiniFixtures m = setup("cor05", "LEAGUE_PLAYOFFS", 3, "SINGLE", "TOP2", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        String code = viewerCode(api, m.tid());
        List<JsonNode> league = new ArrayList<>();
        listFixtures(api, m.tid()).forEach(f -> {
            if ("LEAGUE".equals(f.get("stage").asString())) {
                league.add(f);
            }
        });
        String[][] runs = {{"TWO", "DOT"}, {"ONE", "DOT"}, {"TWO", "DOT"}};
        UUID secondMatch = null;
        for (int i = 0; i < 3; i++) {
            playLeagueMatch(api, m.tid(), league.get(i), runs[i][0], runs[i][1], true);
        }
        secondMatch = UUID.fromString(league.get(1).get("id").asString());
        JsonNode finalBefore = playoff(api, m.tid(), "Final");
        assertThat(finalBefore.get("homeTeam").isNull()).isFalse();
        String tableBefore = viewerStandings(code).toString();

        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + secondMatch + "/scoring";
        UUID inn1Ball = UUID.fromString(api.get(base + "/deliveries").expect(200).json().get(0).get("id").asString());
        UUID corr = UUID.fromString(api.post(base + "/corrections",
                "{\"deliveryId\":\"" + inn1Ball + "\",\"proposedChange\":{\"control\":\"TWO\"},\"reason\":\"Missed run\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json().get("id").asString());
        api.post(base + "/corrections/" + corr + "/decide", "{\"approve\":true,\"approveVoid\":null}").expect(200);

        assertThat(viewerStandings(code).toString()).isNotEqualTo(tableBefore);
        // NOT IMPLEMENTED (reported): pre-start refill of the playoff slot, and the note
        // "Qualification fixed when playoffs began".
    }

    @Test
    public void AC_FIX_05_oneLeagueResultAwaitingConfirmation_playoffFixturesNotFilled() {
        MiniFixtures m = setup("fix05", "LEAGUE_PLAYOFFS", 3, "SINGLE", "TOP2", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        List<JsonNode> league = new ArrayList<>();
        listFixtures(api, m.tid()).forEach(f -> {
            if ("LEAGUE".equals(f.get("stage").asString())) {
                league.add(f);
            }
        });
        playLeagueMatch(api, m.tid(), league.get(0), "TWO", "DOT", true);
        playLeagueMatch(api, m.tid(), league.get(1), "ONE", "DOT", true);
        playLeagueMatch(api, m.tid(), league.get(2), "TWO", "DOT", false); // submitted, not confirmed

        JsonNode fin = playoff(api, m.tid(), "Final");
        assertThat(fin.get("homeTeam").isNull()).isTrue();
        assertThat(fin.get("awayTeam").isNull()).isTrue();
        assertThat(fin.get("homePlaceholder").asString()).isEqualTo("1st place");
        assertThat(fin.get("awayPlaceholder").asString()).isEqualTo("2nd place");
        // NOT IMPLEMENTED (reported): an explicit "waiting for a league result" reason on the playoff fixture.
    }

    @Test
    public void AC_INT_04_abandonedSemiFinal_isRecordedOfficialAbandoned() {
        MiniFixtures m = setup("int04", "KNOCKOUT", 4, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode sf = matchByStage(listFixtures(api, m.tid()), "KNOCKOUT", 0);
        UUID id = UUID.fromString(sf.get("id").asString());

        JsonNode view = api.post("/api/v1/tournaments/" + m.tid() + "/matches/" + id + "/scoring/abandon",
                "{\"reason\":\"Rain\"}", "If-Match", String.valueOf(sf.get("version").asInt())).expect(200).json();
        assertThat(view.get("status").asString()).isEqualTo("OFFICIAL");
        // NOT IMPLEMENTED (reported): the higher seed advancing to the final after an abandoned semi-final.
    }

    @Test
    public void AC_SET_05_pointsAndTieBreakers_editableUntilFirstLeagueResultOfficial_thenBlockedWithReason() {
        MiniFixtures m = setup("set05", "LEAGUE", 3, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        String rulesPath = "/api/v1/tournaments/" + m.tid() + "/rules";
        saveRules(api, rulesPath, 3, false).expect(200);

        regenerate(api, m.tid());
        playLeagueMatch(api, m.tid(), listFixtures(api, m.tid()).get(0), "TWO", "DOT", true);

        ApiClient.Response points = saveRules(api, rulesPath, 4, false);
        assertThat(points.status()).isEqualTo(422);
        assertThat(points.code()).isEqualTo("FIELD_LOCKED");
        assertThat(points.body()).contains("the first league result became Official");
        ApiClient.Response order = saveRules(api, rulesPath, 3, true);
        assertThat(order.status()).isEqualTo(422);
        assertThat(order.code()).isEqualTo("FIELD_LOCKED");
    }

    // ---------------------------------------------------------------- helpers

    private ApiClient.Response saveRules(ApiClient api, String path, int pointsWin, boolean reverseTieBreakers) {
        JsonNode view = api.get(path).expect(200).json();
        ObjectNode rules = (ObjectNode) JsonMapper.builder().build().readTree(view.get("rules").toString());
        rules.put("pointsWin", pointsWin);
        if (reverseTieBreakers) {
            // Points stay first and the draw last (V-rules); swap the two criteria after Points.
            ArrayNode tb = (ArrayNode) rules.get("tieBreakers");
            JsonNode second = tb.get(1);
            tb.set(1, tb.get(2));
            tb.set(2, second);
        }
        return api.put(path, rules.toString(), "If-Match", view.get("version").asString());
    }

    /** Toss, one ball each innings (home bats, home wins 1-0), scorer submits. Returns the organizer scoring base path. */
    private String playToSubmit(ReadyMatch m) {
        ApiClient api = m.organizer().api();
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        List<UUID> home = roster(api, base, m.homeTeamId());
        List<UUID> away = roster(api, base, m.awayTeamId());
        ball(api, base, 1, "ONE", away.get(0), home.get(0), home.get(1));
        api.post(base + "/end-innings", "{}", "If-Match", version(api, base)).expect(200);
        ball(api, base, 1, "DOT", home.get(0), away.get(0), away.get(1));
        m.scorerApi().post("/api/v1/scorer/matches/" + m.matchId() + "/scoring/submit", "{}",
                "If-Match", version(api, base)).expect(200);
        return base;
    }

    /** Lineups, toss (home bats), one ball per innings, submit; confirm unless {@code confirm} is false. */
    private void playLeagueMatch(ApiClient api, UUID tid, JsonNode f, String c1, String c2, boolean confirm) {
        UUID matchId = UUID.fromString(f.get("id").asString());
        UUID home = UUID.fromString(f.get("homeTeam").get("teamId").asString());
        UUID away = UUID.fromString(f.get("awayTeam").get("teamId").asString());
        int v = lineup(api, tid, matchId, home, f.get("version").asInt());
        v = lineup(api, tid, matchId, away, v);
        String base = "/api/v1/tournaments/" + tid + "/matches/" + matchId + "/scoring";
        toss(api, base, home, "BAT", v);
        List<UUID> h = roster(api, base, home);
        List<UUID> a = roster(api, base, away);
        ball(api, base, 1, c1, a.get(0), h.get(0), h.get(1));
        api.post(base + "/end-innings", "{}", "If-Match", version(api, base)).expect(200);
        ball(api, base, 1, c2, h.get(0), a.get(0), a.get(1));
        api.post(base + "/submit", "{}", "If-Match", version(api, base)).expect(200);
        if (confirm) {
            confirm(api, base);
        }
    }

    private void confirm(ApiClient api, String base) {
        api.post(base + "/confirm", "{}", "If-Match", version(api, base)).expect(200);
    }

    private String version(ApiClient api, String base) {
        return String.valueOf(api.get(base).expect(200).json().get("version").asInt());
    }

    private String statusMessage(String code, ReadyMatch m) {
        return anonymous().get("/api/v1/viewer/" + code + "/matches/" + m.matchId() + "/scoring").expect(200).json()
                .get("statusMessage").asString();
    }

    private JsonNode viewerStandings(String code) {
        return anonymous().get("/api/v1/viewer/" + code + "/standings").expect(200).json();
    }

    private JsonNode rowOf(JsonNode standings, UUID teamId) {
        for (JsonNode r : standings) {
            if (teamId.toString().equals(r.get("teamId").asString())) {
                return r;
            }
        }
        throw new AssertionError("Team not in standings: " + teamId);
    }

    private JsonNode playoff(ApiClient api, UUID tid, String slot) {
        for (JsonNode f : listFixtures(api, tid)) {
            if ("PLAYOFF".equals(f.get("stage").asString()) && slot.equals(f.get("slotLabel").asString())) {
                return f;
            }
        }
        throw new AssertionError("Playoff slot not found: " + slot);
    }

    private int lineup(ApiClient api, UUID tid, UUID matchId, UUID teamId, int version) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId
                + "/eligible-players").expect(200).json();
        List<String> ids = new ArrayList<>();
        eligible.forEach(p -> ids.add(p.get("squadMemberId").asString()));
        return api.post("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId,
                "{\"squadMemberIds\":[\"" + String.join("\",\"", ids) + "\"]}", "If-Match", String.valueOf(version))
                .expect(200).json().get("match").get("version").asInt();
    }

    private List<UUID> roster(ApiClient api, String base, UUID teamId) {
        List<UUID> out = new ArrayList<>();
        for (JsonNode p : api.get(base + "/roster").expect(200).json()) {
            if (teamId.toString().equals(p.get("teamId").asString())) {
                out.add(UUID.fromString(p.get("squadMemberId").asString()));
            }
        }
        return out;
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/CorrectionIT.java -->
### `app/src/test/java/com/bolibazz/scoring/CorrectionIT.java`
```java
package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** BR-COR-01..05: proposing and deciding a ball correction, applied through the same rules as live scoring. */
public class CorrectionIT extends ScoringTestSupport {

    @Test
    public void AC_COR_01_noDownstreamCorrection_isAppliedImmediatelyOnApproval() {
        ReadyMatch m = readyMatch("cor01");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        ApiClient api = m.organizer().api();
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        UUID striker = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 0);
        UUID nonStriker = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 1);
        UUID bowler = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 0);
        ball(api, base, 1, "ONE", bowler, striker, nonStriker);

        JsonNode deliveries = api.get(base + "/deliveries").expect(200).json();
        UUID deliveryId = UUID.fromString(deliveries.get(0).get("id").asString());

        JsonNode proposed = api.post(base + "/corrections",
                "{\"deliveryId\":\"" + deliveryId + "\",\"proposedChange\":{\"control\":\"TWO\"},"
                        + "\"reason\":\"Scorer mis-keyed the run count\"}",
                "Idempotency-Key", UUID.randomUUID().toString())
                .expect(200).json();
        assertThat(proposed.get("status").asString()).isEqualTo("PENDING");
        UUID correctionId = UUID.fromString(proposed.get("id").asString());

        JsonNode decided = api.post(base + "/corrections/" + correctionId + "/decide",
                "{\"approve\":true,\"approveVoid\":null}").expect(200).json();
        assertThat(decided.get("status").asString()).isEqualTo("APPROVED");
        assertThat(decided.get("classification").asString()).isEqualTo("NO_DOWNSTREAM_EFFECT");

        JsonNode view = api.get(base).expect(200).json();
        assertThat(view.get("score").get("runs").asInt()).isEqualTo(2);
    }

    @Test
    public void AC_COR_02_secondProposalWhileOnePending_isRejected() {
        ReadyMatch m = readyMatch("cor02");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        ApiClient api = m.organizer().api();
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        UUID striker = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 0);
        UUID nonStriker = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 1);
        UUID bowler = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 0);
        ball(api, base, 1, "ONE", bowler, striker, nonStriker);
        JsonNode deliveries = api.get(base + "/deliveries").expect(200).json();
        UUID deliveryId = UUID.fromString(deliveries.get(0).get("id").asString());
        String proposeBody = "{\"deliveryId\":\"" + deliveryId + "\",\"proposedChange\":{\"control\":\"TWO\"},"
                + "\"reason\":\"first proposal\"}";
        api.post(base + "/corrections", proposeBody, "Idempotency-Key", UUID.randomUUID().toString()).expect(200);

        ApiClient.Response second = api.post(base + "/corrections",
                "{\"deliveryId\":\"" + deliveryId + "\",\"proposedChange\":{\"control\":\"FOUR\"},\"reason\":\"second one\"}",
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(second.status()).isEqualTo(409);
        assertThat(second.code()).isEqualTo("CORRECTION_ALREADY_PENDING");
    }

    @Test
    public void AC_COR_12_voidApprovalRequired_declinedLeavesUnchanged_approvedVoidsLaterBalls() {
        ReadyMatch m = readyMatch("cor12");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        ApiClient api = m.organizer().api();
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        UUID striker = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 0);
        UUID nonStriker = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 1);
        UUID bowler = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 0);
        ball(api, base, 1, "DOT", bowler, striker, nonStriker);
        ball(api, base, 2, "ONE", bowler, striker, nonStriker);

        UUID ball1Id = UUID.fromString(api.get(base + "/deliveries").expect(200).json().get(0).get("id").asString());
        String proposeBody = "{\"deliveryId\":\"" + ball1Id + "\",\"proposedChange\":{\"control\":\"BOX_OUT\","
                + "\"dismissal\":\"BOX_OUT\",\"dismissedSquadMemberId\":\"" + striker + "\"},"
                + "\"reason\":\"Missed box out on ball 1\"}";
        UUID corr1 = UUID.fromString(api.post(base + "/corrections", proposeBody,
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json().get("id").asString());

        ApiClient.Response prompt = api.post(base + "/corrections/" + corr1 + "/decide", "{\"approve\":true}");
        assertThat(prompt.status()).isEqualTo(422);
        assertThat(prompt.code()).isEqualTo("VOID_APPROVAL_REQUIRED");

        JsonNode declined = api.post(base + "/corrections/" + corr1 + "/decide",
                "{\"approve\":true,\"approveVoid\":false}").expect(200).json();
        assertThat(declined.get("status").asString()).isEqualTo("REJECTED");
        assertThat(api.get(base).expect(200).json().get("score").get("runs").asInt()).isEqualTo(1);

        UUID corr2 = UUID.fromString(api.post(base + "/corrections", proposeBody,
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json().get("id").asString());
        JsonNode approved = api.post(base + "/corrections/" + corr2 + "/decide",
                "{\"approve\":true,\"approveVoid\":true}").expect(200).json();
        assertThat(approved.get("status").asString()).isEqualTo("APPROVED");
        assertThat(approved.get("classification").asString()).isEqualTo("LATER_BALLS_NOW_INVALID");
        assertThat(api.get(base + "/deliveries").expect(200).json().get(1).get("voided").asBoolean()).isTrue();
        assertThat(api.get(base).expect(200).json().get("score").get("runs").asInt()).isZero();
    }

    @Test
    public void AC_COR_14_innings1RestoredSuspendsInnings2_closeInnings1ResumesFromNextBall() {
        ReadyMatch m = readyMatch("cor14");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        ApiClient api = m.organizer().api();
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        UUID h0 = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 0);
        UUID h1 = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 1);
        UUID a0 = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 0);
        UUID a1 = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 1);

        // 2-player lineup closes at 1 wicket -> wicket on ball 1 flips automatically to innings 2.
        JsonNode flipped = api.post(base + "/balls", "{\"ballNumber\":1,\"control\":\"BOX_OUT\",\"dismissal\":\"BOX_OUT\","
                        + "\"dismissedSquadMemberId\":\"" + h0 + "\",\"bowlerSquadMemberId\":\"" + a0
                        + "\",\"strikerSquadMemberId\":\"" + h0 + "\",\"nonStrikerSquadMemberId\":\"" + h1 + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
        assertThat(flipped.get("currentInnings").asString()).isEqualTo("2");

        // Record 1 ball in innings 2 before discovering innings 1's wicket was a mistake.
        ball(api, base, 1, "TWO", h0, a0, a1);
        UUID inn1BallId = UUID.fromString(api.get(base + "/deliveries").expect(200).json().get(0).get("id").asString());
        UUID corrId = UUID.fromString(api.post(base + "/corrections",
                "{\"deliveryId\":\"" + inn1BallId + "\",\"proposedChange\":{\"control\":\"DOT\"},\"reason\":\"No-ball/not-out\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json().get("id").asString());

        JsonNode decided = api.post(base + "/corrections/" + corrId + "/decide",
                "{\"approve\":true,\"approveVoid\":null}").expect(200).json();
        assertThat(decided.get("classification").asString()).isEqualTo("INNINGS_RESTORED");

        JsonNode suspendedView = api.get(base).expect(200).json();
        assertThat(suspendedView.get("status").asString()).isEqualTo("INNINGS2_SUSPENDED");
        assertThat(suspendedView.get("currentInnings").asString()).isEqualTo("1");

        // Finish restored innings 1, then close innings 1 -> resumes innings 2 with existing ball preserved.
        JsonNode afterRestoredBall = ball(api, base, 2, "ONE", a0, h0, h1);
        JsonNode resumed = api.post(base + "/close-innings-1", "{}",
                "If-Match", String.valueOf(afterRestoredBall.get("version").asInt())).expect(200).json();
        assertThat(resumed.get("status").asString()).isEqualTo("LIVE");
        assertThat(resumed.get("currentInnings").asString()).isEqualTo("2");
        assertThat(resumed.get("score").get("runs").asInt()).isEqualTo(2);
        assertThat(resumed.get("score").get("legalBalls").asInt()).isEqualTo(1);
        assertThat(resumed.get("target").asInt()).isEqualTo(2);

        JsonNode afterInn2Ball2 = ball(api, base, 2, "ONE", h0, a0, a1);
        assertThat(afterInn2Ball2.get("score").get("runs").asInt()).isEqualTo(3);
        assertThat(afterInn2Ball2.get("score").get("legalBalls").asInt()).isEqualTo(2);
    }

    private UUID memberOf(ApiClient api, UUID tid, UUID matchId, UUID teamId, int index) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId + "/eligible-players")
                .expect(200).json();
        return UUID.fromString(eligible.get(index).get("squadMemberId").asString());
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/LiveScoringIT.java -->
### `app/src/test/java/com/bolibazz/scoring/LiveScoringIT.java`
```java
package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC_SCO_01/18: toss, ball-by-ball scoring, and the idempotent-retry guarantee (BR-SCO-13a). */
public class LiveScoringIT extends ScoringTestSupport {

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

    private UUID memberOf(ApiClient api, UUID tid, UUID matchId, UUID teamId, int index) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId + "/eligible-players")
                .expect(200).json();
        return UUID.fromString(eligible.get(index).get("squadMemberId").asString());
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/PublicScoringPrivacyIT.java -->
### `app/src/test/java/com/bolibazz/scoring/PublicScoringPrivacyIT.java`
```java
package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.UUID;
import org.testng.annotations.Test;

/** AGENTS rule 3: viewer scoring is an explicit allow-list - version and pendingCorrection detail never leak. */
public class PublicScoringPrivacyIT extends ScoringTestSupport {

    @Test
    public void AC_SCO_17_publicScoringView_omitsVersionAndPendingCorrectionDetail() {
        ReadyMatch m = readyMatch("pub10");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        ApiClient api = m.organizer().api();
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        String code = viewerCode(api, m.tid());

        ApiClient.Response r = anonymous().get("/api/v1/viewer/" + code + "/matches/" + m.matchId() + "/scoring");
        r.expect(200);
        assertThat(r.body()).contains("\"status\":\"LIVE\"");
        assertThat(r.body()).doesNotContain("\"version\"");
        assertThat(r.body()).doesNotContain("pendingCorrection");
    }

    @Test
    public void AC_SCO_17b_anotherTournamentsViewerCode_cannotReachThisMatch() {
        ReadyMatch mine = readyMatch("pub11a");
        ReadyMatch other = readyMatch("pub11b");
        String otherCode = viewerCode(other.organizer().api(), other.tid());

        ApiClient.Response r = anonymous().get("/api/v1/viewer/" + otherCode + "/matches/" + mine.matchId() + "/scoring");
        assertThat(r.status()).isEqualTo(404);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/ReopenOfficialResultIT.java -->
### `app/src/test/java/com/bolibazz/scoring/ReopenOfficialResultIT.java`
```java
package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.FixtureTestSupport;
import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC-COR-06/07, BR-COR-06/07: reopen an Official knockout result, replace winner, and enforce bracket protection. */
public class ReopenOfficialResultIT extends FixtureTestSupport {

    @Test
    public void AC_COR_06_07_reopenKnockoutResult_replacesWinnerUntilFinalStarts() {
        MiniFixtures m = setup("rop01", "KNOCKOUT", 4, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode all = listFixtures(api, m.tid());
        JsonNode sf1 = all.get(0);
        JsonNode sf2 = all.get(1);
        JsonNode finalMatch = all.get(2);

        UUID sf1Id = UUID.fromString(sf1.get("id").asString());
        UUID sf1Home = UUID.fromString(sf1.get("homeTeam").get("teamId").asString());
        UUID sf1Away = UUID.fromString(sf1.get("awayTeam").get("teamId").asString());

        JsonNode sf1Official = finishMatchWithWinner(api, m.tid(), sf1Id, sf1Home, sf1Away, sf1.get("version").asInt());
        assertThat(sf1Official.get("status").asString()).isEqualTo("OFFICIAL");

        // Final now has sf1Home in homeTeam.
        JsonNode finalAfterSf1 = findMatch(api, m.tid(), UUID.fromString(finalMatch.get("id").asString()));
        assertThat(finalAfterSf1.get("homeTeam").get("teamId").asString()).isEqualTo(sf1Home.toString());

        // Reopen SF1 -> viewer sees "Under correction", then replace winner with sf1Away.
        String sf1Base = "/api/v1/tournaments/" + m.tid() + "/matches/" + sf1Id + "/scoring";
        JsonNode reopened = api.post(sf1Base + "/reopen", "{\"reason\":\"Wrong score\"}",
                "If-Match", sf1Official.get("version").asString()).expect(200).json();
        assertThat(reopened.get("status").asString()).isEqualTo("UNDER_CORRECTION");

        String code = viewerCode(api, m.tid());
        JsonNode pub = anonymous().get("/api/v1/viewer/" + code + "/matches/" + sf1Id + "/scoring").expect(200).json();
        assertThat(pub.get("statusMessage").asString()).isEqualTo("Under correction");

        JsonNode replaced = api.post(sf1Base + "/reopen/winner", "{\"newWinnerTeamId\":\"" + sf1Away + "\"}",
                "If-Match", reopened.get("version").asString()).expect(200).json();
        assertThat(replaced.get("status").asString()).isEqualTo("OFFICIAL");

        JsonNode finalAfterReplace = findMatch(api, m.tid(), UUID.fromString(finalMatch.get("id").asString()));
        assertThat(finalAfterReplace.get("homeTeam").get("teamId").asString()).isEqualTo(sf1Away.toString());

        // Finish SF2 so Final can be lined up & started, then confirm BR-COR-07 blocks a second winner change.
        UUID sf2Id = UUID.fromString(sf2.get("id").asString());
        UUID sf2Home = UUID.fromString(sf2.get("homeTeam").get("teamId").asString());
        UUID sf2Away = UUID.fromString(sf2.get("awayTeam").get("teamId").asString());
        finishMatchWithWinner(api, m.tid(), sf2Id, sf2Home, sf2Away, sf2.get("version").asInt());

        JsonNode finalReady = findMatch(api, m.tid(), UUID.fromString(finalMatch.get("id").asString()));
        UUID finalId = UUID.fromString(finalReady.get("id").asString());
        JsonNode afterF1 = submitFullLineup(api, m.tid(), finalId, sf1Away, finalReady.get("version").asInt());
        JsonNode afterF2 = submitFullLineup(api, m.tid(), finalId, sf2Home, afterF1.get("match").get("version").asInt());
        api.post("/api/v1/tournaments/" + m.tid() + "/matches/" + finalId + "/scoring/toss",
                "{\"wonByTeamId\":\"" + sf1Away + "\",\"decision\":\"BAT\"}",
                "If-Match", afterF2.get("match").get("version").asString()).expect(200);

        JsonNode reopenedAgain = api.post(sf1Base + "/reopen", "{\"reason\":\"Late review\"}",
                "If-Match", replaced.get("version").asString()).expect(200).json();
        ApiClient.Response locked = api.post(sf1Base + "/reopen/winner", "{\"newWinnerTeamId\":\"" + sf1Home + "\"}",
                "If-Match", reopenedAgain.get("version").asString());
        assertThat(locked.status()).isEqualTo(409);
        assertThat(locked.code()).isEqualTo("BRACKET_LOCKED");
    }

    private JsonNode finishMatchWithWinner(ApiClient api, UUID tid, UUID matchId, UUID winner, UUID loser, int version) {
        JsonNode afterW = submitFullLineup(api, tid, matchId, winner, version);
        JsonNode afterL = submitFullLineup(api, tid, matchId, loser, afterW.get("match").get("version").asInt());
        String base = "/api/v1/tournaments/" + tid + "/matches/" + matchId + "/scoring";
        JsonNode afterToss = api.post(base + "/toss", "{\"wonByTeamId\":\"" + winner + "\",\"decision\":\"BAT\"}",
                "If-Match", afterL.get("match").get("version").asString()).expect(200).json();

        List<UUID> winPlayers = eligibleIds(api, tid, matchId, winner);
        List<UUID> losePlayers = eligibleIds(api, tid, matchId, loser);
        JsonNode b1 = api.post(base + "/balls", "{\"ballNumber\":1,\"control\":\"TWO\",\"bowlerSquadMemberId\":\""
                        + losePlayers.get(0) + "\",\"strikerSquadMemberId\":\"" + winPlayers.get(0)
                        + "\",\"nonStrikerSquadMemberId\":\"" + winPlayers.get(1) + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
        JsonNode inn2 = api.post(base + "/end-innings", "{}", "If-Match", b1.get("version").asString()).expect(200).json();
        JsonNode b2 = api.post(base + "/balls", "{\"ballNumber\":1,\"control\":\"DOT\",\"bowlerSquadMemberId\":\""
                        + winPlayers.get(0) + "\",\"strikerSquadMemberId\":\"" + losePlayers.get(0)
                        + "\",\"nonStrikerSquadMemberId\":\"" + losePlayers.get(1) + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
        JsonNode inn2Done = api.post(base + "/end-innings", "{}", "If-Match", b2.get("version").asString()).expect(200).json();
        JsonNode submitted = api.post(base + "/submit", "{}", "If-Match", inn2Done.get("version").asString()).expect(200).json();
        return api.post(base + "/confirm", "{}", "If-Match", submitted.get("version").asString()).expect(200).json();
    }

    private JsonNode findMatch(ApiClient api, UUID tid, UUID matchId) {
        JsonNode list = listFixtures(api, tid);
        for (JsonNode n : list) {
            if (matchId.toString().equals(n.get("id").asString())) {
                return n;
            }
        }
        throw new AssertionError("Match not found: " + matchId);
    }

    private JsonNode submitFullLineup(ApiClient api, UUID tid, UUID matchId, UUID teamId, int version) {
        List<String> ids = eligibleIds(api, tid, matchId, teamId).stream().map(UUID::toString).toList();
        return api.post("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId,
                "{\"squadMemberIds\":[\"" + String.join("\",\"", ids) + "\"]}",
                "If-Match", String.valueOf(version)).expect(200).json();
    }

    private List<UUID> eligibleIds(ApiClient api, UUID tid, UUID matchId, UUID teamId) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId + "/eligible-players")
                .expect(200).json();
        List<UUID> out = new ArrayList<>();
        eligible.forEach(p -> out.add(UUID.fromString(p.get("squadMemberId").asString())));
        return out;
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/RepeatBowlerConfirmationIT.java -->
### `app/src/test/java/com/bolibazz/scoring/RepeatBowlerConfirmationIT.java`
```java
package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.FixtureTestSupport;
import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC-MAT-03a / BR-MAT-05a / BR-WDR-07 / C-69: live repeat-bowler confirmation gate and decline-to-walkover. */
public class RepeatBowlerConfirmationIT extends FixtureTestSupport {

    private record ShortMatch(ApiClient api, UUID tid, UUID matchId, UUID home, UUID away, int version,
                              List<UUID> homePlayers, List<UUID> awayPlayers) {
    }

    private ShortMatch setupShortHandedMatch(String prefix) {
        MiniFixtures m = setup(prefix, "LEAGUE", 3, "SINGLE", "TOP4", 3, 3);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID home = UUID.fromString(match.get("homeTeam").get("teamId").asString());
        UUID away = UUID.fromString(match.get("awayTeam").get("teamId").asString());

        // Withdraw 1 player from away's 3-player squad -> 2 players left for 3 overs (triggers C-69 repeat bowler).
        JsonNode awayEligibleBefore = api.get("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId
                + "/lineups/" + away + "/eligible-players").expect(200).json();
        String withdrawnMemberId = awayEligibleBefore.get(2).get("squadMemberId").asString();
        api.post("/api/v1/tournaments/" + m.tid() + "/squads/members/" + withdrawnMemberId + "/withdraw",
                "{\"reason\":\"Injured\"}").expect(200);

        List<UUID> homePlayers = eligibleIds(api, m.tid(), matchId, home);
        List<UUID> awayPlayers = eligibleIds(api, m.tid(), matchId, away);
        assertThat(awayPlayers).hasSize(2);

        JsonNode afterHome = submitLineup(api, m.tid(), matchId, home, homePlayers, match.get("version").asInt());
        JsonNode afterAway = submitLineup(api, m.tid(), matchId, away, awayPlayers, afterHome.get("match").get("version").asInt());
        return new ShortMatch(api, m.tid(), matchId, home, away, afterAway.get("match").get("version").asInt(),
                homePlayers, awayPlayers);
    }

    @Test
    public void AC_MAT_03a_lastOverOfShortHandedTeam_blockedUntilConfirmed_thenAllowed() {
        ShortMatch m = setupShortHandedMatch("rbc1");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        m.api().post(base + "/toss", "{\"wonByTeamId\":\"" + m.home() + "\",\"decision\":\"BAT\"}",
                "If-Match", String.valueOf(m.version())).expect(200);

        UUID h0 = m.homePlayers().get(0);
        UUID h1 = m.homePlayers().get(1);
        UUID a0 = m.awayPlayers().get(0);
        UUID a1 = m.awayPlayers().get(1);

        // Overs 1 and 2 (balls 1..12) don't need repeat-bowler confirmation yet.
        JsonNode latest = null;
        for (int b = 1; b <= 12; b++) {
            UUID bowler = b <= 6 ? a0 : a1;
            latest = m.api().post(base + "/balls", ballBody(b, "DOT", bowler, h0, h1),
                    "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
        }
        assertThat(latest.get("repeatBowlerConfirmationNeeded").asBoolean()).isTrue();

        // Over 3 (repeat over) is blocked until confirmed.
        ApiClient.Response blocked = m.api().post(base + "/balls", ballBody(13, "DOT", a0, h0, h1),
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(blocked.status()).isEqualTo(422);
        assertThat(blocked.code()).isEqualTo("REPEAT_BOWLER_CONFIRMATION_REQUIRED");

        JsonNode confirmed = m.api().post(base + "/repeat-bowler-confirmation",
                "{\"overNumber\":3,\"confirmed\":true}",
                "If-Match", String.valueOf(latest.get("version").asInt())).expect(200).json();
        assertThat(confirmed.get("repeatBowlerConfirmationNeeded").asBoolean()).isFalse();

        m.api().post(base + "/balls", ballBody(13, "ONE", a0, h0, h1),
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200);
    }

    @Test
    public void AC_MAT_03a_decliningRepeatBowler_recordsWalkoverForBattingSide() {
        ShortMatch m = setupShortHandedMatch("rbc2");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        JsonNode afterToss = m.api().post(base + "/toss", "{\"wonByTeamId\":\"" + m.home() + "\",\"decision\":\"BAT\"}",
                "If-Match", String.valueOf(m.version())).expect(200).json();

        JsonNode walkedOver = m.api().post(base + "/repeat-bowler-confirmation",
                "{\"overNumber\":3,\"confirmed\":false}",
                "If-Match", String.valueOf(afterToss.get("version").asInt())).expect(200).json();
        assertThat(walkedOver.get("status").asString()).isEqualTo("WALKOVER");

        JsonNode standings = m.api().get("/api/v1/tournaments/" + m.tid() + "/standings").expect(200).json();
        assertThat(standings.get(0).get("teamId").asString()).isEqualTo(m.home().toString());
        assertThat(standings.get(0).get("points").asInt()).isEqualTo(2);
    }

    private List<UUID> eligibleIds(ApiClient api, UUID tid, UUID matchId, UUID teamId) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId + "/eligible-players")
                .expect(200).json();
        List<UUID> out = new ArrayList<>();
        eligible.forEach(p -> out.add(UUID.fromString(p.get("squadMemberId").asString())));
        return out;
    }

    private JsonNode submitLineup(ApiClient api, UUID tid, UUID matchId, UUID teamId, List<UUID> ids, int version) {
        String quoted = ids.stream().map(UUID::toString).collect(java.util.stream.Collectors.joining("\",\""));
        return api.post("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId,
                "{\"squadMemberIds\":[\"" + quoted + "\"]}", "If-Match", String.valueOf(version)).expect(200).json();
    }

    private static String ballBody(int ballNumber, String control, UUID bowler, UUID striker, UUID nonStriker) {
        return "{\"ballNumber\":" + ballNumber + ",\"control\":\"" + control + "\","
                + "\"bowlerSquadMemberId\":\"" + bowler + "\",\"strikerSquadMemberId\":\"" + striker + "\","
                + "\"nonStrikerSquadMemberId\":\"" + nonStriker + "\"}";
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/ScorerAccessAndLiveIT.java -->
### `app/src/test/java/com/bolibazz/scoring/ScorerAccessAndLiveIT.java`
```java
package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import com.bolibazz.support.SseListener;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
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
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/ScoringAcceptanceIT.java -->
### `app/src/test/java/com/bolibazz/scoring/ScoringAcceptanceIT.java`
```java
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
        // Only the organizer can reduce overs: the scorer has no such endpoint.
        assertThat(m.scorerApi().post("/api/v1/scorer/matches/" + m.matchId() + "/scoring/overs", "{\"overs\":1}",
                "If-Match", String.valueOf(m.version())).status()).isNotEqualTo(200);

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
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/ScoringIsolationIT.java -->
### `app/src/test/java/com/bolibazz/scoring/ScoringIsolationIT.java`
```java
package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import org.testng.annotations.Test;

/** BR-ACC-02: another organizer's or another tournament's scorer can never reach this match - 404, never 403. */
public class ScoringIsolationIT extends ScoringTestSupport {

    @Test
    public void AC_SCO_02_anotherOrganizersMatch_returns404NotForbidden() {
        ReadyMatch mine = readyMatch("iso01a");
        ReadyMatch other = readyMatch("iso01b");
        String otherBase = "/api/v1/tournaments/" + other.tid() + "/matches/" + other.matchId() + "/scoring";

        ApiClient.Response r = mine.organizer().api().get(otherBase);
        assertThat(r.status()).isEqualTo(404);
    }

    @Test
    public void AC_SCO_03_scorerScopedToOwnTournament_getsNotFoundForAnotherMatch() {
        ReadyMatch mine = readyMatch("iso02a");
        ReadyMatch other = readyMatch("iso02b");
        String otherBase = "/api/v1/scorer/matches/" + other.matchId() + "/scoring";

        ApiClient.Response r = mine.scorerApi().get(otherBase);
        assertThat(r.status()).isEqualTo(404);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/ScoringTestSupport.java -->
### `app/src/test/java/com/bolibazz/scoring/ScoringTestSupport.java`
```java
package com.bolibazz.scoring;

import com.bolibazz.fixtures.FixtureTestSupport;
import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

/**
 * A tournament with a lineups-locked match, ready to score (LLD §B.7). Reuses module 4's {@link FixtureTestSupport}
 * for teams/squad/lineup setup, then adds a scorer login so scorer-side ITs don't repeat that wiring.
 */
public abstract class ScoringTestSupport extends FixtureTestSupport {

    protected record ReadyMatch(Organizer organizer, ApiClient scorerApi, UUID tid, UUID matchId, UUID homeTeamId,
                                UUID awayTeamId, int version) {
    }

    /** Teams, a finished auction, locked lineups and an active scorer session, ready for {@code POST .../toss}. */
    protected ReadyMatch readyMatch(String prefix) {
        MiniFixtures m = setup(prefix, "LEAGUE", 3, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID home = UUID.fromString(match.get("homeTeam").get("teamId").asString());
        UUID away = UUID.fromString(match.get("awayTeam").get("teamId").asString());

        JsonNode afterHome = submitFullLineup(api, m.tid(), matchId, home, match.get("version").asInt());
        JsonNode afterAway = submitFullLineup(api, m.tid(), matchId, away, afterHome.get("match").get("version").asInt());
        int version = afterAway.get("match").get("version").asInt();

        ApiClient.Response created = api.post("/api/v1/tournaments/" + m.tid() + "/access/scorer",
                "{\"username\":\"sc-" + UUID.randomUUID().toString().substring(0, 8) + "\"}").expect(201);
        String username = created.json().get("username").asString();
        String temp = created.json().get("temporaryPassword").asString();
        ApiClient scorerApi = anonymous();
        scorerApi.post("/api/v1/auth/scorer/login", "{\"username\":\"" + username + "\",\"password\":\"" + temp + "\"}").expect(200);
        scorerApi.post("/api/v1/auth/change-password",
                "{\"currentPassword\":\"" + temp + "\",\"newPassword\":\"pw-" + UUID.randomUUID() + "\"}").expect(204);

        return new ReadyMatch(m.organizer(), scorerApi, m.tid(), matchId, home, away, version);
    }

    /** Records the toss (organizer path) and returns the resulting {@code MatchScoringView}. */
    protected JsonNode toss(ApiClient api, String base, UUID winnerTeamId, String decision, int version) {
        return api.post(base + "/toss", "{\"wonByTeamId\":\"" + winnerTeamId + "\",\"decision\":\"" + decision + "\"}",
                "If-Match", String.valueOf(version)).expect(200).json();
    }

    /** Submits one ball with the given control, no runs/dismissal, against the organizer or scorer base path. */
    protected JsonNode ball(ApiClient api, String base, int ballNumber, String control, UUID bowler, UUID striker, UUID nonStriker) {
        return api.post(base + "/balls", "{\"ballNumber\":" + ballNumber + ",\"control\":\"" + control + "\","
                        + "\"bowlerSquadMemberId\":\"" + bowler + "\",\"strikerSquadMemberId\":\"" + striker + "\","
                        + "\"nonStrikerSquadMemberId\":\"" + nonStriker + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
    }

    private JsonNode submitFullLineup(ApiClient api, UUID tid, UUID matchId, UUID teamId, int version) {
        List<String> ids = eligibleIds(api, tid, matchId, teamId);
        return api.post("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId,
                "{\"squadMemberIds\":[\"" + String.join("\",\"", ids) + "\"]}", "If-Match", String.valueOf(version))
                .expect(200).json();
    }

    private List<String> eligibleIds(ApiClient api, UUID tid, UUID matchId, UUID teamId) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId + "/eligible-players")
                .expect(200).json();
        List<String> ids = new ArrayList<>();
        eligible.forEach(p -> ids.add(p.get("squadMemberId").asString()));
        return ids;
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/SuperOverIT.java -->
### `app/src/test/java/com/bolibazz/scoring/SuperOverIT.java`
```java
package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.FixtureTestSupport;
import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** AC-SO-01 to 06 / BR-SO-01 to 05: tied match routes to Super Over, chained tie, eligibility block, and standings. */
public class SuperOverIT extends FixtureTestSupport {

    @Test
    public void AC_SO_01_to_06_chainedSuperOvers_enforceEligibilityAndUpdateStandings() throws Exception {
        MiniFixtures m = setup("so01", "LEAGUE", 3, "SINGLE", "TOP4", 3, 3);
        ApiClient api = m.organizer().api();
        JsonNode rulesView = api.get("/api/v1/tournaments/" + m.tid() + "/rules").expect(200).json();
        ObjectNode rules = (ObjectNode) JsonMapper.builder().build().readTree(rulesView.get("rules").toString());
        rules.put("tiePolicy", "SUPER_OVER_ALWAYS");
        api.put("/api/v1/tournaments/" + m.tid() + "/rules", rules.toString(),
                "If-Match", rulesView.get("version").asString()).expect(200);

        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID home = UUID.fromString(match.get("homeTeam").get("teamId").asString());
        UUID away = UUID.fromString(match.get("awayTeam").get("teamId").asString());

        List<UUID> homePlayers = eligibleIds(api, m.tid(), matchId, home);
        List<UUID> awayPlayers = eligibleIds(api, m.tid(), matchId, away);
        JsonNode afterHome = submitLineup(api, m.tid(), matchId, home, homePlayers, match.get("version").asInt());
        JsonNode afterAway = submitLineup(api, m.tid(), matchId, away, awayPlayers, afterHome.get("match").get("version").asInt());

        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + matchId + "/scoring";
        JsonNode afterToss = api.post(base + "/toss", "{\"wonByTeamId\":\"" + home + "\",\"decision\":\"BAT\"}",
                "If-Match", afterAway.get("match").get("version").asString()).expect(200).json();

        // Tie normal match at 1-1 -> automatically enters SUPER_OVER with currentInnings = null.
        JsonNode b1 = ball(api, base, 1, "ONE", awayPlayers.get(0), homePlayers.get(0), homePlayers.get(1));
        JsonNode inn2 = api.post(base + "/end-innings", "{}", "If-Match", b1.get("version").asString()).expect(200).json();
        JsonNode b2 = ball(api, base, 1, "ONE", homePlayers.get(0), awayPlayers.get(0), awayPlayers.get(1));
        JsonNode tied = api.post(base + "/end-innings", "{}", "If-Match", b2.get("version").asString()).expect(200).json();
        assertThat(tied.get("status").asString()).isEqualTo("SUPER_OVER");
        assertThat(tied.get("currentInnings").isNull()).isTrue();

        // Round 1 nomination: away (batted second) bats first in SO1.
        String startR1 = startBody(awayPlayers, homePlayers.get(0), homePlayers, awayPlayers.get(0));
        JsonNode so1 = api.post(base + "/super-over/start", startR1,
                "If-Match", tied.get("version").asString()).expect(200).json();
        assertThat(so1.get("currentInnings").asString()).isEqualTo("SO1");
        assertThat(so1.get("battingTeamId").asString()).isEqualTo(away.toString());

        // Bowl 6 dots in SO1 -> auto-flips to SO1B with home batting and target 1.
        JsonNode afterSo1 = null;
        for (int i = 1; i <= 6; i++) {
            afterSo1 = ball(api, base, i, "DOT", homePlayers.get(0), awayPlayers.get(0), awayPlayers.get(1));
        }
        assertThat(afterSo1.get("currentInnings").asString()).isEqualTo("SO1B");
        assertThat(afterSo1.get("battingTeamId").asString()).isEqualTo(home.toString());
        assertThat(afterSo1.get("target").asInt()).isEqualTo(1);

        // Tied again -> returns to SUPER_OVER waiting for round 2 nominations.
        JsonNode tiedAgain = api.post(base + "/super-over/outcome",
                "{\"roundNumber\":1,\"tiedAgain\":true}",
                "If-Match", afterSo1.get("version").asString()).expect(200).json();
        assertThat(tiedAgain.get("status").asString()).isEqualTo("SUPER_OVER");
        assertThat(tiedAgain.get("currentInnings").isNull()).isTrue();

        // Reusing round 1's bowler is blocked (BR-SO-03).
        ApiClient.Response repeatBowler = api.post(base + "/super-over/start", startR1,
                "If-Match", tiedAgain.get("version").asString());
        assertThat(repeatBowler.status()).isEqualTo(422);
        assertThat(repeatBowler.code()).isEqualTo("SUPER_OVER_PLAYER_INELIGIBLE");

        // Round 2 with new bowlers succeeds and awards win to away.
        String startR2 = startBody(awayPlayers, homePlayers.get(1), homePlayers, awayPlayers.get(1));
        JsonNode so2 = api.post(base + "/super-over/start", startR2,
                "If-Match", tiedAgain.get("version").asString()).expect(200).json();
        assertThat(so2.get("currentInnings").asString()).isEqualTo("SO2");

        JsonNode awaiting = api.post(base + "/super-over/outcome",
                "{\"roundNumber\":2,\"winnerTeamId\":\"" + away + "\",\"tiedAgain\":false}",
                "If-Match", so2.get("version").asString()).expect(200).json();
        assertThat(awaiting.get("status").asString()).isEqualTo("AWAITING_CONFIRMATION");

        JsonNode official = api.post(base + "/confirm", "{}",
                "If-Match", awaiting.get("version").asString()).expect(200).json();
        assertThat(official.get("status").asString()).isEqualTo("OFFICIAL");

        JsonNode standings = api.get("/api/v1/tournaments/" + m.tid() + "/standings").expect(200).json();
        assertThat(standings.get(0).get("teamId").asString()).isEqualTo(away.toString());
        assertThat(standings.get(0).get("won").asInt()).isEqualTo(1);
        assertThat(standings.get(0).get("tied").asInt()).isZero();
        assertThat(standings.get(0).get("points").asInt()).isEqualTo(2);
    }

    private static String startBody(List<UUID> teamABatters, UUID teamABowler, List<UUID> teamBBatters, UUID teamBBowler) {
        return "{\"teamABatters\":[\"" + teamABatters.get(0) + "\",\"" + teamABatters.get(1) + "\",\"" + teamABatters.get(2)
                + "\"],\"teamABowler\":\"" + teamABowler + "\",\"teamBBatters\":[\"" + teamBBatters.get(0) + "\",\""
                + teamBBatters.get(1) + "\",\"" + teamBBatters.get(2) + "\"],\"teamBBowler\":\"" + teamBBowler + "\"}";
    }

    private JsonNode ball(ApiClient api, String base, int ballNumber, String control, UUID bowler, UUID striker, UUID nonStriker) {
        return api.post(base + "/balls", "{\"ballNumber\":" + ballNumber + ",\"control\":\"" + control + "\","
                        + "\"bowlerSquadMemberId\":\"" + bowler + "\",\"strikerSquadMemberId\":\"" + striker + "\","
                        + "\"nonStrikerSquadMemberId\":\"" + nonStriker + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
    }

    private List<UUID> eligibleIds(ApiClient api, UUID tid, UUID matchId, UUID teamId) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId + "/eligible-players")
                .expect(200).json();
        List<UUID> out = new ArrayList<>();
        eligible.forEach(p -> out.add(UUID.fromString(p.get("squadMemberId").asString())));
        return out;
    }

    private JsonNode submitLineup(ApiClient api, UUID tid, UUID matchId, UUID teamId, List<UUID> ids, int version) {
        String quoted = ids.stream().map(UUID::toString).collect(java.util.stream.Collectors.joining("\",\""));
        return api.post("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId,
                "{\"squadMemberIds\":[\"" + quoted + "\"]}", "If-Match", String.valueOf(version)).expect(200).json();
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/SuspendResumeIT.java -->
### `app/src/test/java/com/bolibazz/scoring/SuspendResumeIT.java`
```java
package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC-INT-02/03, BR-INT-02/03: suspend/resume preserving state and free hit; abandonment -> immediate Official. */
public class SuspendResumeIT extends ScoringTestSupport {

    @Test
    public void AC_INT_02_suspendPreservesStateAndFreeHit_resumeContinuesFromSameBall() {
        ReadyMatch m = readyMatch("sus02");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        ApiClient api = m.organizer().api();
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        UUID h0 = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 0);
        UUID h1 = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 1);
        UUID a0 = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 0);

        JsonNode afterNb = ball(api, base, 1, "NO_BALL", a0, h0, h1);
        assertThat(afterNb.get("freeHitPending").asBoolean()).isTrue();

        JsonNode suspended = api.post(base + "/suspend", "{\"reason\":\"Rain\"}",
                "If-Match", String.valueOf(afterNb.get("version").asInt())).expect(200).json();
        assertThat(suspended.get("status").asString()).isEqualTo("SUSPENDED");
        assertThat(suspended.get("freeHitPending").asBoolean()).isTrue();

        String code = viewerCode(api, m.tid());
        JsonNode publicSuspended = anonymous().get("/api/v1/viewer/" + code + "/matches/" + m.matchId() + "/scoring")
                .expect(200).json();
        assertThat(publicSuspended.get("statusMessage").asString()).isEqualTo("Suspended");

        JsonNode resumed = api.post(base + "/resume", "{}",
                "If-Match", String.valueOf(suspended.get("version").asInt())).expect(200).json();
        assertThat(resumed.get("status").asString()).isEqualTo("LIVE");
        assertThat(resumed.get("freeHitPending").asBoolean()).isTrue();

        // Next ball continues from ballNumber 2 and clears the free hit on a legal ball.
        JsonNode afterFreeHit = ball(api, base, 2, "ONE", a0, h0, h1);
        assertThat(afterFreeHit.get("score").get("runs").asInt()).isEqualTo(2);
        assertThat(afterFreeHit.get("freeHitPending").asBoolean()).isFalse();
    }

    @Test
    public void AC_INT_03_abandon_isOfficialImmediatelyWithOnePointEachExcludedFromNrr() {
        ReadyMatch m = readyMatch("abd03");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        ApiClient api = m.organizer().api();
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        UUID h0 = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 0);
        UUID h1 = memberOf(api, m.tid(), m.matchId(), m.homeTeamId(), 1);
        UUID a0 = memberOf(api, m.tid(), m.matchId(), m.awayTeamId(), 0);
        JsonNode afterBall = ball(api, base, 1, "TWO", a0, h0, h1);

        JsonNode abandoned = api.post(base + "/abandon", "{\"reason\":\"Waterlogged\"}",
                "If-Match", String.valueOf(afterBall.get("version").asInt())).expect(200).json();
        assertThat(abandoned.get("status").asString()).isEqualTo("OFFICIAL");

        JsonNode standings = api.get("/api/v1/tournaments/" + m.tid() + "/standings").expect(200).json();
        assertThat(standings).hasSize(2);
        assertThat(standings.get(0).get("points").asInt()).isEqualTo(1);
        assertThat(standings.get(0).get("noResult").asInt()).isEqualTo(1);
        assertThat(standings.get(0).get("nrr").asDouble()).isZero();
    }

    private UUID memberOf(ApiClient api, UUID tid, UUID matchId, UUID teamId, int index) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId + "/eligible-players")
                .expect(200).json();
        return UUID.fromString(eligible.get(index).get("squadMemberId").asString());
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/rules/BowlerEligibilityTest.java -->
### `app/src/test/java/com/bolibazz/scoring/rules/BowlerEligibilityTest.java`
```java
package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-MAT-02, AC-MAT-03a, BR-MAT-02/04/05a, C-69. */
public class BowlerEligibilityTest {

    private static final UUID RAVI = UUID.randomUUID();
    private static final UUID AMAN = UUID.randomUUID();
    private static final UUID TEAM_A = UUID.randomUUID();
    private static final UUID TEAM_B = UUID.randomUUID();

    private static Ball ball(int over, UUID bowler) {
        return new Ball(UUID.randomUUID(), "1", over, 1, over, bowler, UUID.randomUUID(), UUID.randomUUID(),
                Control.DOT, 0, 0, true, false, null, null, false, false);
    }

    @Test
    public void AC_MAT_02_raviAmanRaviDev_isAccepted() {
        List<Ball> history = List.of(ball(1, RAVI), ball(2, AMAN));
        assertThat(BowlerEligibility.canBowl(RAVI, history)).isTrue();
    }

    @Test
    public void BR_MAT_04_raviRavi_isBlocked() {
        List<Ball> history = List.of(ball(1, RAVI));
        assertThat(BowlerEligibility.canBowl(RAVI, history)).isFalse();
    }

    @Test
    public void BR_MAT_04_firstOver_anyBowlerAccepted() {
        assertThat(BowlerEligibility.canBowl(RAVI, List.of())).isTrue();
    }

    @Test
    public void AC_MAT_03a_lastOverOfPattern_forFlaggedTeam_needsConfirmation() {
        List<Integer> pattern = List.of(2, 1, 1);
        assertThat(BowlerEligibility.repeatBowlerOverNeedsConfirmation(TEAM_A, TEAM_A, 3, pattern)).isTrue();
    }

    @Test
    public void notTheFlaggedTeam_neverNeedsConfirmation() {
        List<Integer> pattern = List.of(2, 1, 1);
        assertThat(BowlerEligibility.repeatBowlerOverNeedsConfirmation(TEAM_A, TEAM_B, 3, pattern)).isFalse();
    }

    @Test
    public void earlierOvers_ofTheFlaggedTeam_dontNeedConfirmation() {
        List<Integer> pattern = List.of(2, 1, 1);
        assertThat(BowlerEligibility.repeatBowlerOverNeedsConfirmation(TEAM_A, TEAM_A, 2, pattern)).isFalse();
    }

    @Test
    public void noTeamFlagged_neverNeedsConfirmation() {
        assertThat(BowlerEligibility.repeatBowlerOverNeedsConfirmation(null, TEAM_A, 3, List.of(2, 1, 1))).isFalse();
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/rules/CorrectionImpactTest.java -->
### `app/src/test/java/com/bolibazz/scoring/rules/CorrectionImpactTest.java`
```java
package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.rules.CorrectionImpact.Classification;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-COR-03/08/10, AC_COR_12/13/14 (C-70/C-71 classification scenarios, not yet in 05-acceptance-criteria.md). */
public class CorrectionImpactTest {

    private static final UUID BOWLER_A = UUID.randomUUID();
    private static final UUID BOWLER_B = UUID.randomUUID();
    private static final UUID STRIKER = UUID.randomUUID();
    private static final UUID NON_STRIKER = UUID.randomUUID();

    private static Ball legal(int seq, UUID bowler, Control control, int runsBatter, UUID dismissed, String dismissalType) {
        int over = ((seq - 1) / 6) + 1;
        int ballInOver = ((seq - 1) % 6) + 1;
        return new Ball(UUID.randomUUID(), "1", over, ballInOver, seq, bowler, STRIKER, NON_STRIKER, control,
                runsBatter, 0, true, false, dismissed, dismissalType, false, false);
    }

    private static Ball wide(int seq, UUID bowler, int runs, UUID dismissed, String dismissalType) {
        return new Ball(UUID.randomUUID(), "1", (seq / 10) + 1, 0, seq, bowler, STRIKER, NON_STRIKER, Control.WIDE,
                0, 1 + runs, false, false, dismissed, dismissalType, false, false);
    }

    /** A correction to {@code original}: same id/position, different outcome - as CorrectionImpact expects. */
    private static Ball corrected(Ball original, UUID bowler, Control control, int runsBatter, UUID dismissed, String dismissalType) {
        return new Ball(original.id(), original.innings(), original.overNumber(), original.ballInOver(),
                original.sequence(), bowler, original.strikerId(), original.nonStrikerId(), control, runsBatter, 0,
                true, false, dismissed, dismissalType, false, false);
    }

    @Test
    public void AC_COR_03_runsOnlyChange_noDownstreamEffect() {
        List<Ball> original = new ArrayList<>();
        for (int s = 1; s <= 20; s++) {
            original.add(legal(s, (((s - 1) / 6) % 2 == 0) ? BOWLER_A : BOWLER_B, Control.DOT, 0, null, null));
        }
        Ball toCorrect = original.get(9);
        Ball corrected = new Ball(toCorrect.id(), toCorrect.innings(), toCorrect.overNumber(), toCorrect.ballInOver(),
                toCorrect.sequence(), toCorrect.bowlerId(), toCorrect.strikerId(), toCorrect.nonStrikerId(),
                Control.TWO, 2, 0, true, false, null, null, false, false);

        Classification result = CorrectionImpact.classify(original, corrected, 5, null, 2, false);
        assertThat(result).isEqualTo(Classification.NO_DOWNSTREAM_EFFECT);
    }

    @Test
    public void AC_COR_08_wideRunOut_correctedCompletedRuns_noDownstreamEffect() {
        UUID sameer = NON_STRIKER;
        Ball originalWide = wide(1, BOWLER_A, 1, sameer, "RUN_OUT");
        List<Ball> original = List.of(originalWide);
        Ball fixed = new Ball(originalWide.id(), originalWide.innings(), originalWide.overNumber(),
                originalWide.ballInOver(), originalWide.sequence(), BOWLER_A, STRIKER, NON_STRIKER, Control.WIDE,
                0, 1, false, false, sameer, "RUN_OUT", false, false);

        Classification result = CorrectionImpact.classify(original, fixed, 5, null, 2, false);
        assertThat(result).isEqualTo(Classification.NO_DOWNSTREAM_EFFECT);
    }

    @Test
    public void AC_COR_10_removingAMistypedFinalWicket_restoresTheInnings() {
        // Six-a-side, default last-batter rule: closes at 5 wickets. Originally ends at 4.5 overs (ball 29)
        // on a mistyped 5th wicket; correcting that ball to not-out shows only 4 down, so the innings wasn't
        // really over and the last ball (4.6) still needs to be played.
        List<Ball> original = new ArrayList<>();
        for (int s = 1; s <= 24; s++) {
            original.add(legal(s, (((s - 1) / 6) % 2 == 0) ? BOWLER_A : BOWLER_B, Control.DOT, 0, null, null));
        }
        for (int s = 25; s <= 28; s++) {
            original.add(legal(s, BOWLER_A, Control.WICKET, 0, UUID.randomUUID(), "BOWLED"));
        }
        Ball mistypedWicket = legal(29, BOWLER_A, Control.WICKET, 0, UUID.randomUUID(), "BOWLED");
        original.add(mistypedWicket);

        Ball fixed = corrected(mistypedWicket, BOWLER_A, Control.DOT, 0, null, null);

        Classification result = CorrectionImpact.classify(original, fixed, 5, null, 6, false);
        assertThat(result).isEqualTo(Classification.INNINGS_RESTORED);
    }

    @Test
    public void AC_COR_12_earlierBallCorrectedToAWicket_laterRecordedBallsNowInvalid() {
        // C-70: lineup of 2 closes at 1 wicket (lineupSize - 1). Ball 10 was originally a dot; correcting it
        // to the first wicket means the innings should have ended right there - the 10 balls recorded after
        // it are now beyond the innings and must be voided.
        List<Ball> original = new ArrayList<>();
        for (int s = 1; s <= 20; s++) {
            original.add(legal(s, (((s - 1) / 6) % 2 == 0) ? BOWLER_A : BOWLER_B, Control.DOT, 0, null, null));
        }
        Ball toCorrect = original.get(9);
        Ball fixed = corrected(toCorrect, toCorrect.bowlerId(), Control.WICKET, 0, UUID.randomUUID(), "BOWLED");

        Classification result = CorrectionImpact.classify(original, fixed, 5, null, 2, false);
        assertThat(result).isEqualTo(Classification.LATER_BALLS_NOW_INVALID);
    }

    @Test
    public void AC_COR_13_bowlerCorrectionCreatesConsecutiveOvers_bowlerNowIllegal() {
        // Over 1 bowled by A, over 2 by B. Correcting over 2's first ball to bowler A makes it A -> A.
        List<Ball> original = new ArrayList<>();
        for (int s = 1; s <= 6; s++) {
            original.add(legal(s, BOWLER_A, Control.DOT, 0, null, null));
        }
        for (int s = 7; s <= 12; s++) {
            original.add(legal(s, BOWLER_B, Control.DOT, 0, null, null));
        }
        Ball toCorrect = original.get(6); // first ball of over 2
        Ball fixed = corrected(toCorrect, BOWLER_A, Control.DOT, 0, null, null);

        Classification result = CorrectionImpact.classify(original, fixed, 5, null, 2, false);
        assertThat(result).isEqualTo(Classification.BOWLER_NOW_ILLEGAL);
    }

    @Test
    public void AC_COR_14_innings1RestoredClassification_isReportedEvenWithInnings2Underway() {
        // The suspension of innings 2 downstream (C-71) is slice B's job; this pure engine just needs to
        // report INNINGS_RESTORED correctly for the innings-1 deliveries it was given.
        List<Ball> original = new ArrayList<>();
        for (int s = 1; s <= 24; s++) {
            original.add(legal(s, (((s - 1) / 6) % 2 == 0) ? BOWLER_A : BOWLER_B, Control.DOT, 0, null, null));
        }
        Ball mistypedWicket = legal(25, BOWLER_A, Control.WICKET, 0, UUID.randomUUID(), "BOWLED");
        original.add(mistypedWicket);
        Ball fixed = corrected(mistypedWicket, BOWLER_A, Control.DOT, 0, null, null);

        Classification result = CorrectionImpact.classify(original, fixed, 5, null, 2, false);
        assertThat(result).isEqualTo(Classification.INNINGS_RESTORED);
    }

    @Test
    public void recalculate_foldsRunsWicketsAndFiguresOverNonVoidedBallsInSequenceOrder() {
        List<Ball> balls = List.of(
                legal(2, BOWLER_A, Control.ONE, 1, null, null),
                legal(1, BOWLER_A, Control.TWO, 2, null, null),
                legal(3, BOWLER_A, Control.WICKET, 0, UUID.randomUUID(), "BOWLED"));

        MatchFigures figures = CorrectionImpact.recalculate(balls);
        assertThat(figures.runs()).isEqualTo(3);
        assertThat(figures.wickets()).isEqualTo(1);
        assertThat(figures.legalBalls()).isEqualTo(3);
        assertThat(figures.bowlerFigures().get(BOWLER_A).wickets()).isEqualTo(1);
    }

    @Test
    public void recalculate_ignoresVoidedBalls() {
        Ball counted = legal(1, BOWLER_A, Control.ONE, 1, null, null);
        Ball voided = new Ball(UUID.randomUUID(), "1", 1, 2, 2, BOWLER_A, STRIKER, NON_STRIKER, Control.TWO, 2, 0,
                true, false, null, null, false, true);

        MatchFigures figures = CorrectionImpact.recalculate(List.of(counted, voided));
        assertThat(figures.runs()).isEqualTo(1);
        assertThat(figures.legalBalls()).isEqualTo(1);
    }

    @Test
    public void recalculate_wideIsNotABallFaced_noBallIsABallFaced() {
        Ball wideBall = wide(1, BOWLER_A, 0, null, null);
        Ball noBall = new Ball(UUID.randomUUID(), "1", 1, 0, 2, BOWLER_A, STRIKER, NON_STRIKER, Control.NO_BALL,
                0, 1, false, false, null, null, false, false);

        MatchFigures figures = CorrectionImpact.recalculate(List.of(wideBall, noBall));
        assertThat(figures.batterFigures().get(STRIKER).ballsFaced()).isEqualTo(1);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/rules/DeliveryOutcomeTest.java -->
### `app/src/test/java/com/bolibazz/scoring/rules/DeliveryOutcomeTest.java`
```java
package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bolibazz.scoring.rules.DeliveryOutcome.Derived;
import org.testng.annotations.Test;

/** AC-SCO-01 to 16, BR-SCO-01 to 17. */
public class DeliveryOutcomeTest {

    @Test
    public void AC_SCO_02_oneRun_awardCausesNoStrikeChange() {
        Derived d = DeliveryOutcome.derive(Control.ONE, null, null, false);
        assertThat(d.legalBall()).isTrue();
        assertThat(d.teamRuns()).isEqualTo(1);
        assertThat(d.batterRuns()).isEqualTo(1);
        assertThat(d.strikeChanges()).isFalse();
        assertThat(d.wicketFalls()).isFalse();
    }

    @Test
    public void AC_SCO_16_dot_noRunsNoWicketNoStrikeChange() {
        Derived d = DeliveryOutcome.derive(Control.DOT, null, null, false);
        assertThat(d.legalBall()).isTrue();
        assertThat(d.teamRuns()).isZero();
        assertThat(d.wicketFalls()).isFalse();
        assertThat(d.strikeChanges()).isFalse();
    }

    @Test
    public void AC_SCO_03_boxOut_ordinaryBall_strikerOutWicketToBowler() {
        Derived d = DeliveryOutcome.derive(Control.BOX_OUT, null, null, false);
        assertThat(d.legalBall()).isTrue();
        assertThat(d.teamRuns()).isZero();
        assertThat(d.wicketFalls()).isTrue();
        assertThat(d.wicketToBowler()).isTrue();
    }

    @Test
    public void AC_SCO_06_boxOut_onFreeHit_notOutFreeHitUsedUp() {
        Derived d = DeliveryOutcome.derive(Control.BOX_OUT, null, null, true);
        assertThat(d.wicketFalls()).isFalse();
        assertThat(d.teamRuns()).isZero();
        assertThat(d.freeHitNext()).isFalse();
    }

    @Test
    public void AC_SCO_04_noBallPlus2D_threeTeamRunsZeroLegalBalls() {
        Derived d = DeliveryOutcome.derive(Control.NO_BALL, 2, null, false);
        assertThat(d.legalBall()).isFalse();
        assertThat(d.teamRuns()).isEqualTo(3);
        assertThat(d.batterRuns()).isEqualTo(2);
        assertThat(d.extraRuns()).isEqualTo(1);
        assertThat(d.freeHitNext()).isTrue();
    }

    @Test
    public void BR_SCO_05_noBallPlus1D_twoTeamRuns() {
        Derived d = DeliveryOutcome.derive(Control.NO_BALL, 1, null, false);
        assertThat(d.teamRuns()).isEqualTo(2);
    }

    @Test
    public void AC_SCO_13_noBall_directHitOutOfBox_strikerStaysIn() {
        Derived d = DeliveryOutcome.derive(Control.NO_BALL, 0, null, false);
        assertThat(d.wicketFalls()).isFalse();
        assertThat(d.teamRuns()).isEqualTo(1);
        assertThat(d.legalBall()).isFalse();
    }

    @Test
    public void BR_SCO_04_noBall_onlyRunOutCanDismiss() {
        assertThatThrownBy(() -> DeliveryOutcome.derive(Control.NO_BALL, 0, "STUMPED", false))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void AC_SCO_07_wide_oneDAndTwoDDisabled_oneCompletedRunAddsTwoChangesEnds() {
        Derived d = DeliveryOutcome.derive(Control.WIDE, 1, null, false);
        assertThat(d.legalBall()).isFalse();
        assertThat(d.teamRuns()).isEqualTo(2);
        assertThat(d.extraRuns()).isEqualTo(2);
        assertThat(d.batterRuns()).isZero();
        assertThat(d.strikeChanges()).isTrue();
    }

    @Test
    public void AC_SCO_08_wideStumped_strikerOutWicketToBowler() {
        Derived d = DeliveryOutcome.derive(Control.WIDE, 0, "STUMPED", false);
        assertThat(d.wicketFalls()).isTrue();
        assertThat(d.wicketToBowler()).isTrue();
        assertThat(d.teamRuns()).isEqualTo(1);
    }

    @Test
    public void AC_SCO_09_wideRunOut_penaltyPlusCompletedRunsNoBowlerCredit() {
        // BR-SCO-14 worked example: wide, 1 completed run, run-out attempting the second -> 2 team runs added.
        Derived d = DeliveryOutcome.derive(Control.WIDE, 1, "RUN_OUT", false);
        assertThat(d.teamRuns()).isEqualTo(2);
        assertThat(d.wicketFalls()).isTrue();
        assertThat(d.wicketToBowler()).isFalse();
    }

    @Test
    public void AC_SCO_10_wideOnFreeHit_onlyRunOutAllowed() {
        assertThatThrownBy(() -> DeliveryOutcome.derive(Control.WIDE, 0, "STUMPED", true))
                .isInstanceOf(IllegalArgumentException.class);
        Derived d = DeliveryOutcome.derive(Control.WIDE, 0, "RUN_OUT", true);
        assertThat(d.wicketFalls()).isTrue();
        assertThat(d.freeHitNext()).isTrue();
    }

    @Test
    public void AC_SCO_05_freeHit_wideCarriesItForward() {
        Derived d = DeliveryOutcome.derive(Control.WIDE, 0, null, true);
        assertThat(d.freeHitNext()).isTrue();
    }

    @Test
    public void BR_SCO_17_wicket_runOutNotCreditedToBowler() {
        Derived d = DeliveryOutcome.derive(Control.WICKET, 1, "RUN_OUT", false);
        assertThat(d.wicketFalls()).isTrue();
        assertThat(d.wicketToBowler()).isFalse();
        assertThat(d.batterRuns()).isEqualTo(1);
    }

    @Test
    public void BR_SCO_17_wicket_bowledCreditedToBowler() {
        Derived d = DeliveryOutcome.derive(Control.WICKET, 0, "BOWLED", false);
        assertThat(d.wicketToBowler()).isTrue();
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/rules/InningsCompletionTest.java -->
### `app/src/test/java/com/bolibazz/scoring/rules/InningsCompletionTest.java`
```java
package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-MAT-05/07/08, BR-MAT-08/09, BR-WDR-06. */
public class InningsCompletionTest {

    private static Ball legalBall(int over, int ballInOver, int seq, int runs) {
        return new Ball(UUID.randomUUID(), "1", over, ballInOver, seq, UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), Control.ONE, runs, 0, true, false, null, null, false, false);
    }

    private static Ball wicketBall(int over, int ballInOver, int seq, UUID dismissed) {
        return new Ball(UUID.randomUUID(), "1", over, ballInOver, seq, UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), Control.WICKET, 0, 0, true, false, dismissed, "BOWLED", false, false);
    }

    @Test
    public void AC_MAT_05_defaultLastBatterRule_sixASide_closesAtFiveWickets() {
        List<Ball> balls = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            balls.add(wicketBall(1, 1, i, UUID.randomUUID()));
        }
        assertThat(InningsCompletion.isInningsOver(balls, 5, null, 6, false)).isTrue();
    }

    @Test
    public void AC_MAT_05_lastBatterPlaysAlone_sixASide_doesNotCloseAtFiveWickets() {
        List<Ball> balls = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            balls.add(wicketBall(1, 1, i, UUID.randomUUID()));
        }
        assertThat(InningsCompletion.isInningsOver(balls, 5, null, 6, true)).isFalse();
    }

    @Test
    public void AC_MAT_05_lastBatterPlaysAlone_closesAtSixWickets() {
        List<Ball> balls = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            balls.add(wicketBall(1, 1, i, UUID.randomUUID()));
        }
        assertThat(InningsCompletion.isInningsOver(balls, 5, null, 6, true)).isTrue();
    }

    @Test
    public void oversComplete_endsTheInnings() {
        List<Ball> balls = new ArrayList<>();
        for (int b = 1; b <= 30; b++) {
            balls.add(legalBall(((b - 1) / 6) + 1, ((b - 1) % 6) + 1, b, 0));
        }
        assertThat(InningsCompletion.isInningsOver(balls, 5, null, 6, false)).isTrue();
    }

    @Test
    public void targetReached_endsTheInnings() {
        List<Ball> balls = List.of(legalBall(1, 1, 1, 10), legalBall(1, 2, 2, 10));
        assertThat(InningsCompletion.isInningsOver(balls, 5, 20, 6, false)).isTrue();
    }

    @Test
    public void AC_MAT_07_soloBatter_alwaysStaysOnStrike() {
        UUID striker = UUID.randomUUID();
        UUID nonStriker = UUID.randomUUID();
        UUID result = InningsCompletion.nextBatterOnStrike(striker, nonStriker, nonStriker, true);
        assertThat(result).isEqualTo(striker);
    }

    @Test
    public void soloBatter_strikerWasDismissed_nonStrikerBecomesTheSoleSurvivor() {
        UUID striker = UUID.randomUUID();
        UUID nonStriker = UUID.randomUUID();
        UUID result = InningsCompletion.nextBatterOnStrike(striker, nonStriker, striker, true);
        assertThat(result).isEqualTo(nonStriker);
    }

    @Test
    public void notASoloBatterSituation_returnsNull() {
        UUID result = InningsCompletion.nextBatterOnStrike(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), false);
        assertThat(result).isNull();
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/rules/MatchResultCalculatorTest.java -->
### `app/src/test/java/com/bolibazz/scoring/rules/MatchResultCalculatorTest.java`
```java
package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.rules.MatchResultCalculator.Outcome;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.tournament.rules.Rules.BowlingPatternType;
import com.bolibazz.tournament.rules.Rules.TiePolicy;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-SO-06/07, BR-MAT-08/10, BR-SO-04/05: normal match outcome and tie-policy resolution. */
public class MatchResultCalculatorTest {

    private static final UUID TEAM_A = UUID.randomUUID();
    private static final UUID TEAM_B = UUID.randomUUID();

    @Test
    public void chaseExceedsFirstInnings_secondBattingTeamWinsNormal() {
        Outcome out = MatchResultCalculator.resolve(
                20, 21, TEAM_A, TEAM_B, TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER, "LEAGUE", true);
        assertThat(out).isEqualTo(new Outcome("NORMAL", null, TEAM_B, false));
    }

    @Test
    public void firstInningsDefended_firstBattingTeamWinsNormal() {
        Outcome out = MatchResultCalculator.resolve(
                25, 20, TEAM_A, TEAM_B, TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER, "LEAGUE", true);
        assertThat(out).isEqualTo(new Outcome("NORMAL", null, TEAM_A, false));
    }

    @Test
    public void AC_SO_07_leagueTieUnderDefaultPolicy_sharedPointNoSuperOver() {
        Outcome out = MatchResultCalculator.resolve(
                18, 18, TEAM_A, TEAM_B, TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER, "LEAGUE", true);
        assertThat(out).isEqualTo(new Outcome("SHARED_POINT", "SHARED_POINT", null, false));
    }

    @Test
    public void AC_SO_06_leagueTieUnderSuperOverAlways_routesToSuperOver() {
        Outcome out = MatchResultCalculator.resolve(
                48, 48, TEAM_A, TEAM_B, TiePolicy.SUPER_OVER_ALWAYS, "LEAGUE", true);
        assertThat(out).isEqualTo(new Outcome("SUPER_OVER", "SUPER_OVER", null, true));
    }

    @Test
    public void knockoutTie_routesToSuperOverRegardlessOfLeaguePolicy() {
        Outcome out = MatchResultCalculator.resolve(
                30, 30, TEAM_A, TEAM_B, TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER, "KNOCKOUT", true);
        assertThat(out).isEqualTo(new Outcome("SUPER_OVER", "SUPER_OVER", null, true));
    }

    @Test
    public void bowlingPattern_freshEveryOver_returnsOversSizedList() {
        Rules rules = Rules.defaults();
        assertThat(MatchResultCalculator.bowlingPattern(rules)).containsExactly(1, 1, 1, 1, 1);
    }

    @Test
    public void bowlingPattern_custom_returnsConfiguredPattern() {
        Rules d = Rules.defaults();
        Rules custom = new Rules(d.format(), d.teamCount(), d.squadSize(), d.playingSide(), d.batMin(), d.batMax(),
                d.bowlMin(), d.bowlMax(), d.arMin(), d.arMax(), d.purse(), d.basePrice(), d.minIncrement(),
                d.topupFeeInr(), d.topupPoints(), d.topupMax(), 4, BowlingPatternType.CUSTOM, List.of(2, 1, 1),
                d.lastBatterPlaysAlone(), d.soloRunCounting(), d.freeHit(), d.tiePolicy(), d.pointsWin(),
                d.pointsTie(), d.pointsNoResult(), d.pointsLoss(), d.tieBreakers(), d.roundRobin(), d.playoffFormat(),
                d.registrationFeeInr(), d.refundBeforeAuction(), d.refundAfterAuctionStart(),
                d.refundReleasedUnapproved(), d.photoRequired(), d.mvpPointsRun(), d.mvpPointsWicket(),
                d.mvpPointsDot(), d.outlookThresholdPct());
        assertThat(MatchResultCalculator.bowlingPattern(custom)).containsExactly(2, 1, 1);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/rules/OverHistoryTest.java -->
### `app/src/test/java/com/bolibazz/scoring/rules/OverHistoryTest.java`
```java
package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;

/** BR-SCO-12, BR-MAT-04. */
public class OverHistoryTest {

    private static final UUID RAVI = UUID.randomUUID();
    private static final UUID AMAN = UUID.randomUUID();

    private static Ball ball(int over, UUID bowler) {
        return new Ball(UUID.randomUUID(), "1", over, 1, over, bowler, UUID.randomUUID(), UUID.randomUUID(),
                Control.DOT, 0, 0, true, false, null, null, false, false);
    }

    @Test
    public void lastOverBowler_returnsBowlerOfTheHighestOverNumber() {
        List<Ball> balls = List.of(ball(1, RAVI), ball(1, RAVI), ball(2, AMAN));
        assertThat(OverHistory.lastOverBowler(balls)).isEqualTo(AMAN);
    }

    @Test
    public void lastOverBowler_ignoresVoidedBalls() {
        Ball voided = new Ball(UUID.randomUUID(), "1", 3, 1, 3, AMAN, UUID.randomUUID(), UUID.randomUUID(),
                Control.DOT, 0, 0, true, false, null, null, false, true);
        List<Ball> balls = List.of(ball(1, RAVI), ball(2, AMAN), voided);
        assertThat(OverHistory.lastOverBowler(balls)).isEqualTo(AMAN);
    }

    @Test
    public void lastOverBowler_emptyList_returnsNull() {
        assertThat(OverHistory.lastOverBowler(List.of())).isNull();
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/rules/RunCountingTest.java -->
### `app/src/test/java/com/bolibazz/scoring/rules/RunCountingTest.java`
```java
package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;

import org.testng.annotations.Test;

/** AC-MAT-06/07, BR-MAT-09, C-25. */
public class RunCountingTest {

    @Test
    public void AC_MAT_06_pairsOnly_oneCompletedRunScoresZero() {
        assertThat(RunCounting.scoredRuns(1, true)).isZero();
    }

    @Test
    public void AC_MAT_06_pairsOnly_threeCompletedRunsScoreTwo() {
        assertThat(RunCounting.scoredRuns(3, true)).isEqualTo(2);
    }

    @Test
    public void pairsOnly_twoCompletedRunsScoreTwo() {
        assertThat(RunCounting.scoredRuns(2, true)).isEqualTo(2);
    }

    @Test
    public void notPairsOnly_everyCompletedRunCountsInFull() {
        assertThat(RunCounting.scoredRuns(3, false)).isEqualTo(3);
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/rules/ScoringAcceptanceRulesTest.java -->
### `app/src/test/java/com/bolibazz/scoring/rules/ScoringAcceptanceRulesTest.java`
```java
package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.rules.DeliveryOutcome.Derived;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-SCO-14 / AC-SCO-15 / AC-MAT-04 pure-rule parts. */
public class ScoringAcceptanceRulesTest {

    private static final UUID RAVI = UUID.randomUUID();
    private static final UUID AMAN = UUID.randomUUID();

    private static Ball ball(int over, int ballInOver, UUID bowler) {
        return new Ball(UUID.randomUUID(), "1", over, ballInOver, (over - 1) * 6 + ballInOver, bowler, UUID.randomUUID(),
                UUID.randomUUID(), Control.DOT, 0, 0, true, false, null, null, false, false);
    }

    @Test
    public void AC_SCO_14_afterSixthLegalBall_sameBowlerIsBlockedAndAnotherIsAllowed() {
        List<Ball> over1 = new ArrayList<>();
        for (int b = 1; b <= 6; b++) {
            over1.add(ball(1, b, RAVI));
        }
        assertThat(BowlerEligibility.canBowl(RAVI, over1)).isFalse();
        assertThat(BowlerEligibility.canBowl(AMAN, over1)).isTrue();
    }

    @Test
    public void AC_SCO_15_noBallWithOneCompletedRun_teamGetsTwoBatterGetsOneAndBallDoesNotCount() {
        Derived d = DeliveryOutcome.derive(Control.NO_BALL, 1, null, false);
        assertThat(d.legalBall()).isFalse();
        assertThat(d.teamRuns()).isEqualTo(2);
        assertThat(d.batterRuns()).isEqualTo(1);
        assertThat(d.strikeChanges()).isTrue();
    }

    @Test
    public void AC_SCO_15_completedRunOnNonZoneBall_creditsStrikerCountsTheBallAndChangesEnds() {
        Derived d = DeliveryOutcome.derive(Control.RUNS, 1, null, false);
        assertThat(d.legalBall()).isTrue();
        assertThat(d.teamRuns()).isEqualTo(1);
        assertThat(d.batterRuns()).isEqualTo(1);
        assertThat(d.strikeChanges()).isTrue();
        assertThat(DeliveryOutcome.derive(Control.RUNS, 2, null, false).strikeChanges()).isFalse();
        // The 1D award itself never changes ends (BR-SCO-02).
        assertThat(DeliveryOutcome.derive(Control.ONE, null, null, false).strikeChanges()).isFalse();
    }
}
```

<!-- FILE: app/src/test/java/com/bolibazz/scoring/rules/SuperOverEligibilityTest.java -->
### `app/src/test/java/com/bolibazz/scoring/rules/SuperOverEligibilityTest.java`
```java
package com.bolibazz.scoring.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.scoring.rules.SuperOverEligibility.SuperOverRound;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;

/** AC-SO-04, BR-SO-03. */
public class SuperOverEligibilityTest {

    private static final UUID TEAM = UUID.randomUUID();
    private static final UUID BOWLER = UUID.randomUUID();
    private static final UUID BATTER = UUID.randomUUID();

    @Test
    public void AC_SO_04_previousSuperOverBowler_cannotBowlTheNext() {
        List<SuperOverRound> rounds = List.of(new SuperOverRound(1, TEAM, BOWLER, List.of()));
        assertThat(SuperOverEligibility.canBowl(BOWLER, rounds)).isFalse();
    }

    @Test
    public void newBowler_canBowl() {
        List<SuperOverRound> rounds = List.of(new SuperOverRound(1, TEAM, BOWLER, List.of()));
        assertThat(SuperOverEligibility.canBowl(UUID.randomUUID(), rounds)).isTrue();
    }

    @Test
    public void AC_SO_04_batterDismissedInAnyPreviousSuperOver_cannotBatAgain() {
        List<SuperOverRound> rounds = List.of(new SuperOverRound(1, TEAM, BOWLER, List.of(BATTER)));
        assertThat(SuperOverEligibility.canBat(BATTER, rounds)).isFalse();
    }

    @Test
    public void notDismissedBatter_canBat() {
        List<SuperOverRound> rounds = List.of(new SuperOverRound(1, TEAM, BOWLER, List.of(BATTER)));
        assertThat(SuperOverEligibility.canBat(UUID.randomUUID(), rounds)).isTrue();
    }

    @Test
    public void noPriorRounds_everyoneEligible() {
        assertThat(SuperOverEligibility.canBowl(BOWLER, List.of())).isTrue();
        assertThat(SuperOverEligibility.canBat(BATTER, List.of())).isTrue();
    }
}
```
