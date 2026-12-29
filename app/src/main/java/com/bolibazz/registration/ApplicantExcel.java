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

    public record RawPlayerRow(int rowNumber, String name, String phone, String batting, String bowling,
                               String jerseySize) {
    }

    private ApplicantExcel() {
    }

    public static byte[] templateBytes() {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Players");
            Row header = sheet.createRow(0);
            String[] cols = {"Name", "Phone", "Batting", "Bowling", "Jersey Size"};
            for (int i = 0; i < cols.length; i++) {
                header.createCell(i).setCellValue(cols[i]);
            }
            Row sample = sheet.createRow(1);
            sample.createCell(0).setCellValue("Rahul Sharma");
            sample.createCell(1).setCellValue("9876543210");
            sample.createCell(2).setCellValue("Yes");
            sample.createCell(3).setCellValue("No");
            sample.createCell(4).setCellValue("38");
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
            List<RawPlayerRow> rows = new ArrayList<>();
            int last = sheet.getLastRowNum();
            for (int r = 1; r <= last; r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                String name = fmt.formatCellValue(row.getCell(0)).trim();
                String phone = fmt.formatCellValue(row.getCell(1)).trim();
                String batting = fmt.formatCellValue(row.getCell(2)).trim();
                String bowling = fmt.formatCellValue(row.getCell(3)).trim();
                String jerseySize = fmt.formatCellValue(row.getCell(4)).trim();
                if (name.isEmpty() && phone.isEmpty() && batting.isEmpty() && bowling.isEmpty() && jerseySize.isEmpty()) {
                    continue;
                }
                if (rows.size() >= MAX_ROWS) {
                    throw ApiException.unprocessable("EXCEL_TOO_MANY_ROWS",
                            "Upload at most " + MAX_ROWS + " players per Excel file.");
                }
                rows.add(new RawPlayerRow(r + 1, name, phone, batting, bowling, jerseySize));
            }
            return rows;
        } catch (ApiException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw ApiException.unprocessable("EXCEL_INVALID",
                    "Could not read that file. Upload a valid .xlsx Excel workbook.");
        }
    }

    public static boolean parseYesNo(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        String s = raw.trim().toLowerCase(Locale.ROOT);
        return s.equals("yes") || s.equals("y") || s.equals("true") || s.equals("1");
    }
}
