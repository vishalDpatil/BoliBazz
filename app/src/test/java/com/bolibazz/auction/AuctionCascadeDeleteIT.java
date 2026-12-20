package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.bolibazz.support.ApiClient;
import com.bolibazz.tournament.DatabaseBackup;
import java.util.UUID;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/**
 * Deleting a tournament must take its auction_event rows with it, exercising the append-only trigger's
 * {@code pg_trigger_depth() < 2} escape hatch for a cascade delete (V007 migration, §B.2) for real.
 */
public class AuctionCascadeDeleteIT extends AuctionTestSupport {

    @MockitoBean
    DatabaseBackup backup;

    @Test
    public void deletingATournamentDeletesItsAuctionEventRowsTooCascade() {
        MiniAuction m = setupMiniAuction("cascade");
        ApiClient api = m.organizer().api();
        JsonNode state = nextUntilLotOrFinished(api, m.tid(), start(api, m.tid()));
        UUID lotId = UUID.fromString(state.get("lot").get("lotId").asString());
        // A blocked bid, so a BID_BLOCKED row exists too (not just the append-friendly ones).
        bid(api, m.tid(), lotId, m.teamIds().get(0), 1, state.get("version").asInt());

        Integer before = jdbc.sql("SELECT count(*) FROM auction_event WHERE tournament_id = :tid").param("tid", m.tid())
                .query(Integer.class).single();
        assertThat(before).isGreaterThan(0);

        when(backup.run()).thenReturn("/backups/test.dump");
        String tournamentName = api.get("/api/v1/tournaments/" + m.tid()).expect(200).json().get("name").asString();
        admin().post("/api/v1/admin/tournaments/" + m.tid() + "/delete",
                "{\"confirmName\":\"" + tournamentName + "\",\"reason\":\"Cascade delete test\"}").expect(200);

        Integer after = jdbc.sql("SELECT count(*) FROM auction_event WHERE tournament_id = :tid").param("tid", m.tid())
                .query(Integer.class).single();
        assertThat(after).isEqualTo(0);
    }
}
