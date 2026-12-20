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
