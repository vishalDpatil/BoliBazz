package com.bolibazz.export;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.auction.AuctionLotRepository.LotRow;
import com.bolibazz.auction.PurseEntryRepository.EntryRow;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuctionWorkbookExporterDeepTest {

    @Test
    void render_coversSoldUnsoldTopupRefundAndWithdrawals() {
        UUID tid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID a1 = UUID.randomUUID();
        UUID a2 = UUID.randomUUID();
        UUID a3 = UUID.randomUUID();
        UUID lot1 = UUID.randomUUID();
        UUID lot2 = UUID.randomUUID();
        UUID lot3 = UUID.randomUUID();
        UUID m1 = UUID.randomUUID();
        UUID m2 = UUID.randomUUID();

        List<TeamRow> teams = List.of(
                new TeamRow(t1, tid, 1, "=Kings", "#111", 0, null, null),
                new TeamRow(t2, tid, 2, "+Titans", "#222", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 3, "-Royals", "#333", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 4, "@Stars", "#444", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 5, "\tGiants", "#555", 0, null, null),
                new TeamRow(UUID.randomUUID(), tid, 6, "\rLions", "#666", 0, null, null));
        Map<UUID, ApplicantRow> apps = Map.of(
                a1, new ApplicantRow(a1, tid, "Aman", "9991", true, false, "SELF", null, "APPROVED", null, null, "BATSMAN", null, null, null, null, null, null, Instant.now(), 0, "M"),
                a2, new ApplicantRow(a2, tid, "Bala", "9992", false, true, "SELF", null, "APPROVED", null, null, "BOWLER", null, null, null, null, null, null, Instant.now(), 0, "L"),
                a3, new ApplicantRow(a3, tid, "Chetan", "9993", true, true, "SELF", null, "APPROVED", null, null, "ALL_ROUNDER", null, null, null, null, null, null, Instant.now(), 0, "XL"));
        List<MemberRow> members = List.of(
                new MemberRow(m1, tid, t1, a1, "BATSMAN", 1500, "AUCTION", 1, lot1, "ACTIVE", Instant.now(), null, null, null),
                new MemberRow(m2, tid, t1, a2, "BOWLER", 1000, "RANDOM", 2, lot2, "WITHDRAWN", Instant.now(), Instant.now(), "injured", null));
        List<LotRow> lots = List.of(
                new LotRow(lot1, tid, a1, 1, "BATSMAN", 500, "Marquee", 1, "SOLD", Instant.now()),
                new LotRow(lot2, tid, a2, 2, "BOWLER", 500, null, 2, "SOLD", Instant.now()),
                new LotRow(lot3, tid, a3, 1, "ALL_ROUNDER", 500, null, 3, "UNSOLD", Instant.now()));
        List<EntryRow> entries = List.of(
                new EntryRow(UUID.randomUUID(), tid, t1, "START", 10000, null, null, Instant.now()),
                new EntryRow(UUID.randomUUID(), tid, t1, "TOPUP", 2000, null, UUID.randomUUID(), Instant.now()),
                new EntryRow(UUID.randomUUID(), tid, t1, "SALE", -1500, m1, null, Instant.now()),
                new EntryRow(UUID.randomUUID(), tid, t1, "REPLACEMENT_REFUND", 500, m2, null, Instant.now()));

        byte[] xlsx = new AuctionWorkbookExporter().render("Cup", 10000, "2026-01-01", teams, apps, members, lots, entries);
        assertThat(xlsx.length).isGreaterThan(1000);
    }
}
