package com.bolibazz.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantDtos.CreateApplicantRequest;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.tournament.ImageRepository;
import com.bolibazz.tournament.PriceGroupRepository;
import com.bolibazz.tournament.PriceGroupRepository.PriceGroup;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class ApplicantServiceExcelImportTest {

    @Test
    void coversCreateExcelTemplateAndImportExcelBranches() throws Exception {
        TournamentService tournamentService = mock(TournamentService.class);
        PriceGroupRepository priceGroups = mock(PriceGroupRepository.class);
        ApplicantRepository applicants = mock(ApplicantRepository.class);

        ApplicantService svc = new ApplicantService(tournamentService, mock(TournamentRepository.class),
                mock(RulesRepository.class), priceGroups, applicants, mock(RefundRepository.class),
                mock(ImageRepository.class), mock(Audit.class));

        UUID tid = UUID.randomUUID();
        UUID groupId = UUID.randomUUID();
        SessionUser user = new SessionUser(UUID.randomUUID(), "org", false, 0);
        TournamentRow activeT = new TournamentRow(tid, user.id(), "Cup", "V1", "R1", 0, "ACTIVE",
                null, null, null, null, null, Instant.now(), 0);
        when(tournamentService.ownedForUpdate(user, tid)).thenReturn(activeT);
        when(tournamentService.owned(user, tid)).thenReturn(activeT);

        // create: null body + valid + duplicate
        assertThatThrownBy(() -> svc.create(user, tid, null)).isInstanceOf(ApiException.class);
        ApplicantRow saved = new ApplicantRow(UUID.randomUUID(), tid, "Virat", "9876543210", true, false, "HELPER", null,
                "SUBMITTED", null, null, null, null, null, null, null, null, null, Instant.now(), 0, "M");
        when(applicants.find(eq(tid), any())).thenReturn(Optional.of(saved));
        assertThat(svc.create(user, tid, new CreateApplicantRequest("Virat", "9876543210", true, false, "38")).name())
                .isEqualTo("Virat");

        when(applicants.existsActiveByNameAndPhone(tid, "Virat", "9876543210")).thenReturn(true);
        assertThatThrownBy(() -> svc.create(user, tid, new CreateApplicantRequest("Virat", "9876543210", true, false, "38")))
                .isInstanceOf(ApiException.class).hasMessageContaining("already registered");

        // excelTemplate
        assertThat(svc.excelTemplate(user, tid)).isNotEmpty();

        // importExcel covering: captain + existing price group, new price group, blank price, invalid price, zero price, duplicate
        byte[] xlsx;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("Players");
            Row h = s.createRow(0);
            h.createCell(0).setCellValue("Name");
            h.createCell(1).setCellValue("Role");
            h.createCell(2).setCellValue("Base Price");
            h.createCell(3).setCellValue("Jersey Size");

            String[][] data = {
                    {"Captain One", "Captain", "1000", "40"},
                    {"New Price", "Batsman", "2500", "38"},
                    {"No Price", "Bowler", "", "36"},
                    {"Bad Price", "All rounder", "abc", "42"},
                    {"Zero Price", "Fielder", "0", "38"},
                    {"Dup Player", "Batsman", "500", "38"},
            };
            for (int i = 0; i < data.length; i++) {
                Row r = s.createRow(i + 1);
                for (int c = 0; c < 4; c++) {
                    r.createCell(c).setCellValue(data[i][c]);
                }
            }
            wb.write(out);
            xlsx = out.toByteArray();
        }

        when(priceGroups.list(tid)).thenReturn(List.of(new PriceGroup(groupId, "Base 1000", 1000, 1)));
        when(applicants.existsActiveByNameAndPhone(eq(tid), eq("Dup Player"), any())).thenReturn(true);

        var res = svc.importExcel(user, tid, xlsx);
        assertThat(res.importedCount()).isEqualTo(5);
        assertThat(res.skippedCount()).isEqualTo(1);
    }
}
