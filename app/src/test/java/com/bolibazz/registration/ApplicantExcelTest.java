package com.bolibazz.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bolibazz.shared.ApiException;
import java.io.ByteArrayOutputStream;
import java.util.List;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class ApplicantExcelTest {

    @Test
    void templateRoundTripsThroughParser() {
        byte[] template = ApplicantExcel.templateBytes();
        assertThat(template).isNotEmpty();

        List<ApplicantExcel.RawPlayerRow> rows = ApplicantExcel.parse(template);
        assertThat(rows).hasSize(5);
        assertThat(rows.get(3).role()).isEqualTo("Fielder");
        assertThat(rows.get(4).role()).isEqualTo("Captain");
        ApplicantExcel.RawPlayerRow r = rows.get(0);
        assertThat(r.rowNumber()).isEqualTo(2);
        assertThat(r.name()).isEqualTo("Rahul Sharma");
        assertThat(r.role()).isEqualTo("Batsman");
        assertThat(r.basePrice()).isEqualTo("1000");
        assertThat(r.jerseySize()).isEqualTo("38");
    }

    @Test
    void parsesRolesAndSkipsBlankRows() throws Exception {
        byte[] xlsx;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("Players");
            s.createRow(0).createCell(0).setCellValue("Name");
            s.createRow(1);
            Row r = s.createRow(2);
            r.createCell(0).setCellValue("Virat");
            r.createCell(1).setCellValue("All rounder");
            r.createCell(2).setCellValue(1500);
            r.createCell(3).setCellValue(40);
            wb.write(out);
            xlsx = out.toByteArray();
        }
        List<ApplicantExcel.RawPlayerRow> rows = ApplicantExcel.parse(xlsx);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).rowNumber()).isEqualTo(3);
        assertThat(rows.get(0).basePrice()).isEqualTo("1500");
        assertThat(ApplicantExcel.parseRole("Batsman")).containsExactly(true, false);
        assertThat(ApplicantExcel.parseRole("Bowler")).containsExactly(false, true);
        assertThat(ApplicantExcel.parseRole("All rounder")).containsExactly(true, true);
        assertThat(ApplicantExcel.parseRole("Fielder")).containsExactly(false, false);
        assertThat(ApplicantExcel.parseRole("filder")).containsExactly(false, false);
        assertThat(ApplicantExcel.parseRole("Captain")).containsExactly(true, true);
        assertThatThrownBy(() -> ApplicantExcel.parseRole("Keeper")).isInstanceOf(ApiException.class);
    }

    @Test
    void detectsSwappedColumnsFromHeaderRow() throws Exception {
        byte[] xlsx;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("Players");
            Row h = s.createRow(0);
            h.createCell(0).setCellValue("Name");
            h.createCell(1).setCellValue("Role");
            h.createCell(2).setCellValue("Jersey Size");
            h.createCell(3).setCellValue("Base Price");
            Row r = s.createRow(1);
            r.createCell(0).setCellValue("Vijay Thapa (Gabber)");
            r.createCell(1).setCellValue("Bowler");
            r.createCell(2).setCellValue(60);
            r.createCell(3).setCellValue(400);
            wb.write(out);
            xlsx = out.toByteArray();
        }
        List<ApplicantExcel.RawPlayerRow> rows = ApplicantExcel.parse(xlsx);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).jerseySize()).isEqualTo("60");
        assertThat(rows.get(0).basePrice()).isEqualTo("400");
    }

    @Test
    void rejectsEmptyAndInvalidFiles() {
        assertThatThrownBy(() -> ApplicantExcel.parse(new byte[0]))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Choose an Excel");
        assertThatThrownBy(() -> ApplicantExcel.parse("not-an-excel-file".getBytes()))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("valid .xlsx");
    }
}
