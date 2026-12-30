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

        // Finish restored innings 1 (2 runs -> target 3 so innings 2's 2-run ball hasn't reached the target yet).
        JsonNode afterRestoredBall = ball(api, base, 2, "TWO", a0, h0, h1);
        JsonNode resumed = api.post(base + "/close-innings-1", "{}",
                "If-Match", String.valueOf(afterRestoredBall.get("version").asInt())).expect(200).json();
        assertThat(resumed.get("status").asString()).isEqualTo("LIVE");
        assertThat(resumed.get("currentInnings").asString()).isEqualTo("2");
        assertThat(resumed.get("score").get("runs").asInt()).isEqualTo(2);
        assertThat(resumed.get("score").get("legalBalls").asInt()).isEqualTo(1);
        assertThat(resumed.get("target").asInt()).isEqualTo(3);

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
