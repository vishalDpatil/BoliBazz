package com.bolibazz.export;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.MatchRepository.MatchRow;
import com.bolibazz.standings.StandingsDtos.BattingLeaderView;
import com.bolibazz.standings.StandingsDtos.BowlingLeaderView;
import com.bolibazz.standings.StandingsDtos.LeaderboardsView;
import com.bolibazz.standings.StandingsDtos.MvpLeaderView;
import com.bolibazz.standings.rules.LeaderboardCalculator.PlayerMatchLine;
import com.bolibazz.standings.rules.LeaderboardCalculator.TopPerformer;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

/** Unit test for C-79 organizer Match Stats & Man of the Match Excel export. */
class MatchStatsWorkbookExporterTest {

    @Test
    void renders_player_summary_mom_and_match_log_sheets() throws Exception {
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID matchId = UUID.randomUUID();

        UUID tid = UUID.randomUUID();
        var teams = List.of(
                new TeamRow(t1, tid, 1, "Kings", "KNG", 1, null, null),
                new TeamRow(t2, tid, 2, "Titans", "TIT", 1, null, null));
        var match = new MatchRow(matchId, UUID.randomUUID(), "LEAGUE", 1, null, "M1", t1, t2,
                null, null, false, null, null, null, "OFFICIAL", t1, null, null, null, 1, 1, false, null);

        var line = new PlayerMatchLine(matchId, "KNG v TIT", 15, 8, 1, 1, 2, 1, false, null, 6, 4, 1, 3, 0, 0, 30);
        var boards = new LeaderboardsView(
                List.of(new BattingLeaderView(1, p1, "Virat", "Kings", 1, 15, 8, 1, 1, 2, 1, 187.5, List.of(line))),
                List.of(new BowlingLeaderView(1, p1, "Virat", "Kings", 1, 1, 6, 4, 3, 0, 0, 4.0, List.of(line))),
                List.of(new MvpLeaderView(1, p1, "Virat", "Kings", 1, 30, 15, 1, 3, List.of(line))),
                List.of());
        var mom = Map.of(matchId, new TopPerformer(p1, "Virat", t1, "Kings", 30, 15, 1, 3, true));

        byte[] bytes = new MatchStatsWorkbookExporter().render("Naigaon Cup", "As of today", teams,
                List.of(match), boards, mom);

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertThat(wb.getSheetName(0)).isEqualTo("Player Summary");
            assertThat(wb.getSheetName(1)).isEqualTo("Match Results & MoM");
            assertThat(wb.getSheetName(2)).isEqualTo("Player Match Log");

            var summaryHeader = wb.getSheet("Player Summary").getRow(2);
            assertThat(summaryHeader.getCell(5).getStringCellValue()).isEqualTo("1D");
            assertThat(summaryHeader.getCell(6).getStringCellValue()).isEqualTo("2D");
            assertThat(summaryHeader.getCell(7).getStringCellValue()).isEqualTo("4B");
            assertThat(summaryHeader.getCell(8).getStringCellValue()).isEqualTo("4R");
            assertThat(summaryHeader.getCell(13).getStringCellValue()).isEqualTo("Dots");

            var momRow = wb.getSheet("Match Results & MoM").getRow(3);
            assertThat(momRow.getCell(4).getStringCellValue()).isEqualTo("Virat");
            assertThat(momRow.getCell(6).getStringCellValue()).isEqualTo("Organizer pick");
        }
    }

    @Test
    void handles_null_stats_byes_placeholders_and_auto_mom() throws Exception {
        UUID tid = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID pBatOnly = UUID.randomUUID();
        UUID pBowlOnly = UUID.randomUUID();
        UUID mBye = UUID.randomUUID();
        UUID mPlaceholders = UUID.randomUUID();
        UUID mAutoMom = UUID.randomUUID();

        var teams = List.of(new TeamRow(t1, tid, 1, "Kings", "KNG", 1, null, null));
        var byeMatch = new MatchRow(mBye, UUID.randomUUID(), "PLAYOFF", 1, null, "B1", t1, null,
                null, null, true, null, null, null, "OFFICIAL", t1, null, null, null, 1, 1, false, null);
        var phMatch = new MatchRow(mPlaceholders, UUID.randomUUID(), "PLAYOFF", 1, null, null, null, null,
                "Rank 1", "Rank 2", false, null, null, null, "SCHEDULED", null, null, null, null, 1, 1, false, null);
        var autoMatch = new MatchRow(mAutoMom, UUID.randomUUID(), "LEAGUE", 1, null, "M2", null, null,
                null, null, false, null, null, null, "OFFICIAL", null, null, null, null, 1, 1, false, null);

        var outLine = new PlayerMatchLine(mAutoMom, "A v B", 5, 3, 1, 0, 1, 0, true, "Caught", 0, 0, 0, 0, 0, 0, 5);
        var outNullLine = new PlayerMatchLine(mAutoMom, "A v B", 0, 1, 0, 0, 0, 0, true, null, 6, 6, 1, 2, 1, 1, 10);
        var boards = new LeaderboardsView(
                List.of(new BattingLeaderView(1, pBatOnly, "Bat", "Kings", 1, 5, 3, 1, 0, 1, 0, 166.7, List.of(outLine))),
                List.of(new BowlingLeaderView(1, pBowlOnly, "Bowl", "Kings", 1, 1, 6, 6, 2, 1, 1, 6.0, List.of(outNullLine))),
                List.of(),
                List.of());
        var mom = Map.of(mAutoMom, new TopPerformer(pBowlOnly, "Bowl", t1, "Kings", 10, 0, 1, 2, false));

        byte[] bytes = new MatchStatsWorkbookExporter().render("Cup", "Now", teams,
                List.of(byeMatch, phMatch, autoMatch), boards, mom);

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertThat(wb.getSheet("Player Summary").getLastRowNum()).isEqualTo(4);
            assertThat(wb.getSheet("Match Results & MoM").getLastRowNum()).isEqualTo(4);
            assertThat(wb.getSheet("Match Results & MoM").getRow(3).getCell(0).getStringCellValue()).isEqualTo("Rank 1 v Rank 2");
            assertThat(wb.getSheet("Match Results & MoM").getRow(4).getCell(0).getStringCellValue()).isEqualTo("M2: TBD v TBD");
            assertThat(wb.getSheet("Match Results & MoM").getRow(4).getCell(6).getStringCellValue()).isEqualTo("Auto (MVP)");
            assertThat(wb.getSheet("Player Match Log").getRow(3).getCell(9).getStringCellValue()).isEqualTo("Caught");
            assertThat(wb.getSheet("Player Match Log").getRow(4).getCell(9).getStringCellValue()).isEqualTo("Out");
        }
    }
}
