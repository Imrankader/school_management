package com.school.app.management;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ExcelReportServiceTest {

    private final ExcelReportService excelReportService = new ExcelReportService();

    @Test
    void rendersWorkbookWithGivenRowCount() throws Exception {
        byte[] xlsx = excelReportService.render("Test Report",
                List.of("Name", "Class"), List.of(List.of("Asha", "5"), List.of("Ravi", "6")));

        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            var sheet = workbook.getSheetAt(0);
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Name");
            assertThat(sheet.getRow(0).getCell(1).getStringCellValue()).isEqualTo("Class");
            assertThat(sheet.getRow(1).getCell(0).getStringCellValue()).isEqualTo("Asha");
            assertThat(sheet.getRow(2).getCell(1).getStringCellValue()).isEqualTo("6");
            assertThat(sheet.getLastRowNum()).isEqualTo(2);
        }
    }

    @Test
    void sheetNameWithIllegalCharactersIsSanitisedNotRejected() throws Exception {
        byte[] xlsx = excelReportService.render("Fee: Collection/Summary [2026]",
                List.of("A"), List.of(List.of("x")));

        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertThat(workbook.getSheetAt(0).getSheetName()).doesNotContain(":", "/", "[", "]");
        }
    }

    @Test
    void aValueStartingWithEqualsIsStoredAsTextNotAFormula() throws Exception {
        byte[] xlsx = excelReportService.render("Inj", List.of("A"), List.of(List.of("=1+1")));

        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertThat(workbook.getSheetAt(0).getRow(1).getCell(0).getStringCellValue()).isEqualTo("=1+1");
        }
    }
}
