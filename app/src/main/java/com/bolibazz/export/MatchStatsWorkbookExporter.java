package com.bolibazz.export;

import com.bolibazz.fixtures.MatchRepository.MatchRow;
import com.bolibazz.standings.StandingsDtos.BattingLeaderView;
import com.bolibazz.standings.StandingsDtos.BowlingLeaderView;
import com.bolibazz.standings.StandingsDtos.LeaderboardsView;
import com.bolibazz.standings.StandingsDtos.MvpLeaderView;
import com.bolibazz.standings.rules.LeaderboardCalculator.PlayerMatchLine;
import com.bolibazz.standings.rules.LeaderboardCalculator.TopPerformer;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

/**
 * Renders the organizer-only Match Stats & Man of the Match Excel workbook (C-79).
 * Includes per-player 1D, 2D, 4B (boundary four), 4R (running four), wickets, dot balls, and Man of the Match.
 */
@Component
final class MatchStatsWorkbookExporter {

    byte[] render(String tournamentName, String asOf, List<TeamRow> teamList,
                  List<MatchRow> matchList, LeaderboardsView boards,
                  Map<UUID, TopPerformer> momByMatch) {
        Map<UUID, String> teamNames = teamList.stream()
                .collect(Collectors.toMap(TeamRow::id, TeamRow::name));

        Map<UUID, BattingLeaderView> battingByPlayer = boards.mostRuns().stream()
                .collect(Collectors.toMap(BattingLeaderView::squadMemberId, b -> b, (a, b) -> a, LinkedHashMap::new));
        Map<UUID, BowlingLeaderView> bowlingByPlayer = boards.mostWickets().stream()
                .collect(Collectors.toMap(BowlingLeaderView::squadMemberId, b -> b, (a, b) -> a, LinkedHashMap::new));
        Map<UUID, MvpLeaderView> mvpByPlayer = boards.mvp().stream()
                .collect(Collectors.toMap(MvpLeaderView::squadMemberId, m -> m, (a, b) -> a, LinkedHashMap::new));

        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle bold = wb.createCellStyle();
            Font f = wb.createFont();
            f.setBold(true);
            bold.setFont(f);

            // 1. Player Summary sheet
            Sheet summary = wb.createSheet("Player Summary");
            writeHeaderBanner(summary, bold, tournamentName + " – Player Match Stats", asOf);
            writeRow(summary, 2, bold,
                    "Player", "Team", "Matches", "Runs", "Balls", "1D", "2D", "4B", "4R", "SR",
                    "Wickets", "Overs", "Runs Conceded", "Dots", "Wides", "No-balls", "Economy", "MVP Pts");

            Map<UUID, String[]> identities = new LinkedHashMap<>();
            for (BattingLeaderView b : boards.mostRuns()) {
                identities.putIfAbsent(b.squadMemberId(), new String[] {b.playerName(), b.teamName()});
            }
            for (BowlingLeaderView b : boards.mostWickets()) {
                identities.putIfAbsent(b.squadMemberId(), new String[] {b.playerName(), b.teamName()});
            }
            for (MvpLeaderView m : boards.mvp()) {
                identities.putIfAbsent(m.squadMemberId(), new String[] {m.playerName(), m.teamName()});
            }

            int rIdx = 3;
            for (Map.Entry<UUID, String[]> entry : identities.entrySet()) {
                UUID pid = entry.getKey();
                String name = entry.getValue()[0];
                String team = entry.getValue()[1];
                BattingLeaderView bat = battingByPlayer.get(pid);
                BowlingLeaderView bowl = bowlingByPlayer.get(pid);
                MvpLeaderView mvp = mvpByPlayer.get(pid);
                int matches = mvp != null ? mvp.matches()
                        : (bat != null ? bat.matches() : (bowl != null ? bowl.matches() : 0));
                int runs = bat == null ? 0 : bat.runs();
                int balls = bat == null ? 0 : bat.ballsFaced();
                int ones = bat == null ? 0 : bat.ones();
                int twos = bat == null ? 0 : bat.twos();
                int fours = bat == null ? 0 : bat.fours();
                int runningFours = bat == null ? 0 : bat.runningFours();
                String sr = bat == null ? "0.0" : String.format(Locale.ROOT, "%.1f", bat.strikeRate());
                int wickets = bowl == null ? 0 : bowl.wickets();
                String overs = bowl == null ? "0.0" : oversText(bowl.legalBalls());
                int conceded = bowl == null ? 0 : bowl.runsConceded();
                int dots = bowl == null ? 0 : bowl.dots();
                int wides = bowl == null ? 0 : bowl.wides();
                int noBalls = bowl == null ? 0 : bowl.noBalls();
                String econ = bowl == null ? "0.00" : String.format(Locale.ROOT, "%.2f", bowl.economy());
                int mvpPts = mvp == null ? 0 : mvp.mvpPoints();

                writeRow(summary, rIdx++, null, name, team, matches, runs, balls, ones, twos, fours, runningFours,
                        sr, wickets, overs, conceded, dots, wides, noBalls, econ, mvpPts);
            }

            // 2. Match Results & Man of the Match sheet
            Sheet momSheet = wb.createSheet("Match Results & MoM");
            writeHeaderBanner(momSheet, bold, tournamentName + " – Match Results & Man of the Match", asOf);
            writeRow(momSheet, 2, bold,
                    "Match", "Stage", "Status", "Winner",
                    "Man of the Match", "MoM Team", "Selection", "Runs", "Wickets", "Dots", "MVP Pts");
            int mIdx = 3;
            for (MatchRow m : matchList) {
                if (m.bye()) {
                    continue;
                }
                String home = m.homeTeamId() != null ? teamNames.getOrDefault(m.homeTeamId(), "TBD")
                        : (m.homePlaceholder() == null ? "TBD" : m.homePlaceholder());
                String away = m.awayTeamId() != null ? teamNames.getOrDefault(m.awayTeamId(), "TBD")
                        : (m.awayPlaceholder() == null ? "TBD" : m.awayPlaceholder());
                String label = m.slotLabel() != null ? m.slotLabel() + ": " + home + " v " + away : home + " v " + away;
                String winner = m.winnerTeamId() != null ? teamNames.getOrDefault(m.winnerTeamId(), "") : "";
                TopPerformer mom = momByMatch.get(m.id());
                writeRow(momSheet, mIdx++, null, label, m.stage(), m.status(), winner,
                        mom == null ? "" : mom.playerName(),
                        mom == null ? "" : mom.teamName(),
                        mom == null ? "" : (mom.manual() ? "Organizer pick" : "Auto (MVP)"),
                        mom == null ? "" : mom.runs(),
                        mom == null ? "" : mom.wickets(),
                        mom == null ? "" : mom.dots(),
                        mom == null ? "" : mom.mvpPoints());
            }

            // 3. Player Match Log sheet
            Sheet logSheet = wb.createSheet("Player Match Log");
            writeHeaderBanner(logSheet, bold, tournamentName + " – Player Match-by-Match Log", asOf);
            writeRow(logSheet, 2, bold,
                    "Match", "Player", "Team", "Runs", "Balls", "1D", "2D", "4B", "4R", "Dismissal",
                    "Overs", "Runs Conceded", "Wickets", "Dots", "Wides", "No-balls", "MVP Pts");
            int lIdx = 3;
            for (Map.Entry<UUID, String[]> entry : identities.entrySet()) {
                UUID pid = entry.getKey();
                String name = entry.getValue()[0];
                String team = entry.getValue()[1];
                List<PlayerMatchLine> lines = mvpByPlayer.containsKey(pid) ? mvpByPlayer.get(pid).matchLines()
                        : (battingByPlayer.containsKey(pid) ? battingByPlayer.get(pid).matchLines()
                        : (bowlingByPlayer.containsKey(pid) ? bowlingByPlayer.get(pid).matchLines() : List.of()));
                for (PlayerMatchLine l : lines) {
                    writeRow(logSheet, lIdx++, null, l.matchLabel(), name, team,
                            l.runs(), l.ballsFaced(), l.ones(), l.twos(), l.fours(), l.runningFours(),
                            l.out() ? (l.dismissalSummary() == null ? "Out" : l.dismissalSummary()) : "Not out",
                            oversText(l.legalBallsBowled()), l.runsConceded(), l.wickets(), l.dots(),
                            l.wides(), l.noBalls(), l.mvpPoints());
                }
            }

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not write match stats Excel workbook.", e);
        }
    }

    private static String oversText(int legalBalls) {
        return (legalBalls / 6) + "." + (legalBalls % 6);
    }

    private static void writeHeaderBanner(Sheet sheet, CellStyle bold, String title, String asOf) {
        Row titleRow = sheet.createRow(0);
        titleRow.createCell(0).setCellValue(title);
        titleRow.getCell(0).setCellStyle(bold);
        sheet.createRow(1).createCell(0).setCellValue(asOf);
    }

    private static void writeRow(Sheet sheet, int rowIdx, CellStyle style, Object... values) {
        Row row = sheet.createRow(rowIdx);
        for (int i = 0; i < values.length; i++) {
            var cell = row.createCell(i);
            Object v = values[i];
            if (v instanceof Number n) {
                cell.setCellValue(n.doubleValue());
            } else {
                cell.setCellValue(v == null ? "" : v.toString());
            }
            if (style != null) {
                cell.setCellStyle(style);
            }
        }
    }
}
