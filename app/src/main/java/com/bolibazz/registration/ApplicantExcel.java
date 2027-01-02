package com.bolibazz.registration;

import com.bolibazz.shared.ApiException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Builds the downloadable Excel template and parses organizer-uploaded .xlsx player sheets. */
public final class ApplicantExcel {

    public static final int MAX_BYTES = 2 * 1024 * 1024;
    public static final int MAX_ROWS = 500;
    public static final String XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    public record RawPlayerRow(int rowNumber, String name, String role, String basePrice, String jerseySize) {
    }

    private ApplicantExcel() {
    }

    public static byte[] templateBytes() {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Players");
            Row header = sheet.createRow(0);
            String[] cols = {"Name", "Role", "Base Price", "Jersey Size"};
            for (int i = 0; i < cols.length; i++) {
                header.createCell(i).setCellValue(cols[i]);
            }
            Object[][] samples = {
                {"Rahul Sharma", "Batsman", "1000", "38"},
                {"Virat Patel", "All rounder", "1500", "40"},
                {"Jasprit Verma", "Bowler", "", "42"},
                {"Rohan Kulkarni", "Fielder", "", "38"},
                {"Rohit Deshmukh", "Captain", "2000", "40"}
            };
            for (int i = 0; i < samples.length; i++) {
                Row row = sheet.createRow(i + 1);
                for (int c = 0; c < samples[i].length; c++) {
                    row.createCell(c).setCellValue(String.valueOf(samples[i][c]));
                }
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not generate Excel template.", e);
        }
    }

    public static List<RawPlayerRow> parse(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw ApiException.unprocessable("EXCEL_EMPTY", "Choose an Excel (.xlsx) file to upload.");
        }
        if (bytes.length > MAX_BYTES) {
            throw ApiException.unprocessable("EXCEL_TOO_BIG", "The Excel file is larger than 2 MB. Split it into smaller files.");
        }
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = wb.getSheetAt(0);
            DataFormatter fmt = new DataFormatter(Locale.ENGLISH);
            int nameCol = 0;
            int roleCol = 1;
            int basePriceCol = 2;
            int jerseyCol = 3;
            Row header = sheet.getRow(0);
            if (header != null) {
                int lastCol = header.getLastCellNum();
                for (int c = 0; c < lastCol; c++) {
                    String h = fmt.formatCellValue(header.getCell(c)).trim().toLowerCase(Locale.ROOT).replaceAll("[\\s_-]+", "");
                    switch (h) {
                        case "name", "player", "playername" -> nameCol = c;
                        case "role", "skill", "category" -> roleCol = c;
                        case "baseprice", "price", "amount", "base" -> basePriceCol = c;
                        case "jerseysize", "jersey", "size", "kitsize" -> jerseyCol = c;
                        default -> { }
                    }
                }
            }
            List<RawPlayerRow> rows = new ArrayList<>();
            int last = sheet.getLastRowNum();
            for (int r = 1; r <= last; r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                String name = fmt.formatCellValue(row.getCell(nameCol)).trim();
                String role = fmt.formatCellValue(row.getCell(roleCol)).trim();
                String basePrice = fmt.formatCellValue(row.getCell(basePriceCol)).trim();
                String jerseySize = fmt.formatCellValue(row.getCell(jerseyCol)).trim();
                if (name.isEmpty() && role.isEmpty() && basePrice.isEmpty() && jerseySize.isEmpty()) {
                    continue;
                }
                if (rows.size() >= MAX_ROWS) {
                    throw ApiException.unprocessable("EXCEL_TOO_MANY_ROWS",
                            "Upload at most " + MAX_ROWS + " players per Excel file.");
                }
                rows.add(new RawPlayerRow(r + 1, name, role, basePrice, jerseySize));
            }
            return rows;
        } catch (ApiException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw ApiException.unprocessable("EXCEL_INVALID",
                    "Could not read that file. Upload a valid .xlsx Excel workbook.");
        }
    }

    /** True when the Excel role column designates a team Captain (mapped to ALL_ROUNDER). */
    public static boolean isCaptainRole(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        String norm = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[\\s_-]+", "");
        return "captain".equals(norm) || "capt".equals(norm) || "c".equals(norm);
    }

    /** Returns {declaredBatting, declaredBowling} for Batsman / Bowler / All rounder / Fielder / Captain. */
    public static boolean[] parseRole(String raw) {
        if (raw == null || raw.isBlank()) {
            throw ApiException.unprocessable("ROLE_INVALID", "Role must be Batsman, Bowler, All rounder, Fielder, or Captain.");
        }
        String norm = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[\\s_-]+", "");
        return switch (norm) {
            case "batsman", "batter", "bat" -> new boolean[] {true, false};
            case "bowler", "bowl" -> new boolean[] {false, true};
            case "allrounder", "allround", "ar", "captain", "capt", "c" -> new boolean[] {true, true};
            case "fielder", "filder", "field" -> new boolean[] {false, false};
            default -> throw ApiException.unprocessable("ROLE_INVALID",
                    "Role must be Batsman, Bowler, All rounder, Fielder, or Captain.");
        };
    }

    /** Deterministic 10-digit placeholder phone so Excel rows without a phone still satisfy DB constraints. */
    public static String placeholderPhone(String name) {
        long h = Math.abs((long) name.trim().toLowerCase(Locale.ROOT).hashCode()) % 1_000_000_000L;
        return String.format(Locale.ENGLISH, "0%09d", h);
    }
}
