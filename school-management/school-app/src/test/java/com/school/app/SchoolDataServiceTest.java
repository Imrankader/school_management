package com.school.app;

import com.school.app.web.SchoolDataService;
import com.school.app.web.SchoolDataService.SchoolDataClearException;
import com.school.common.module.SchoolDataModule;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Orchestrates the school "back up, then clear everything" across every module's own database. */
public class SchoolDataServiceTest {

    /** A module with fixed data that remembers what it was asked to do. */
    static class FakeModule implements SchoolDataModule {
        final Map<String, Long> counts = new LinkedHashMap<>();
        final Map<String, List<Map<String, Object>>> rows = new LinkedHashMap<>();
        final List<Long> clearedFor = new ArrayList<>();
        RuntimeException failOnClear;

        @Override public Map<String, Long> countSchoolData(Long schoolId) { return counts; }
        @Override public Map<String, List<Map<String, Object>>> exportSchoolData(Long schoolId) { return rows; }
        @Override public Map<String, Long> clearSchoolData(Long schoolId) {
            clearedFor.add(schoolId);
            if (failOnClear != null) throw failOnClear;
            return counts;
        }
    }

    private static Map<String, Object> row(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    @Test
    void summaryMergesEveryModulesCountsInOrder() {
        FakeModule students = new FakeModule();
        students.counts.put("Students", 12L);
        FakeModule billing = new FakeModule();
        billing.counts.put("Fees", 12L);
        billing.counts.put("Payments", 40L);

        Map<String, Long> summary = new SchoolDataService(List.of(students, billing)).summary(7L);

        assertEquals(List.of("Students", "Fees", "Payments"), List.copyOf(summary.keySet()));
        assertEquals(40L, summary.get("Payments"));
    }

    @Test
    void clearRunsEveryModuleForThatSchoolOnly() {
        FakeModule a = new FakeModule();
        a.counts.put("Students", 3L);
        FakeModule b = new FakeModule();
        b.counts.put("Payments", 9L);

        Map<String, Long> deleted = new SchoolDataService(List.of(a, b)).clear(7L);

        assertEquals(List.of(7L), a.clearedFor);
        assertEquals(List.of(7L), b.clearedFor);
        assertEquals(Map.of("Students", 3L, "Payments", 9L), deleted);
    }

    @Test
    void clearKeepsGoingWhenOneModuleFailsAndReportsIt() {
        FakeModule first = new FakeModule();
        first.counts.put("Students", 3L);
        FakeModule broken = new FakeModule();
        broken.failOnClear = new IllegalStateException("db is down");
        FakeModule last = new FakeModule();
        last.counts.put("Notifications", 5L);

        SchoolDataClearException ex = assertThrows(SchoolDataClearException.class,
                () -> new SchoolDataService(List.of(first, broken, last)).clear(7L));

        assertEquals(List.of(7L), last.clearedFor, "modules after the failing one must still be cleared");
        assertEquals(Map.of("Students", 3L, "Notifications", 5L), ex.getDeleted());
        assertEquals(1, ex.getFailures().size());
        assertTrue(ex.getFailures().get(0).contains("db is down"));
    }

    @Test
    void backupHasAnAboutSheetAndOneSheetPerDataset() throws Exception {
        FakeModule students = new FakeModule();
        students.counts.put("Students", 2L);
        students.rows.put("Students", List.of(
                row("Id", 1L, "Student Name", "Asha", "Marks", 88.5),
                row("Id", 2L, "Student Name", "Ravi", "Remarks", "late")));
        FakeModule empty = new FakeModule();
        empty.counts.put("Notifications", 0L);
        empty.rows.put("Notifications", List.of());
        empty.counts.put("Fees / Billing?", 0L);
        empty.rows.put("Fees / Billing?", List.of());

        byte[] xlsx = new SchoolDataService(List.of(students, empty)).backup(7L);

        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertEquals("About", wb.getSheetAt(0).getSheetName());
            assertEquals("Students", wb.getSheetAt(1).getSheetName());
            assertEquals("Notifications", wb.getSheetAt(2).getSheetName());
            String illegalFree = wb.getSheetAt(3).getSheetName();
            assertTrue(illegalFree.length() <= 31 && !illegalFree.matches(".*[\\\\/?*\\[\\]:].*"), illegalFree);

            Sheet sheet = wb.getSheet("Students");
            Row header = sheet.getRow(0);
            // columns are the union of every row's keys, in first-seen order
            assertEquals(List.of("Id", "Student Name", "Marks", "Remarks"),
                    List.of(header.getCell(0).getStringCellValue(), header.getCell(1).getStringCellValue(),
                            header.getCell(2).getStringCellValue(), header.getCell(3).getStringCellValue()));
            assertEquals(1.0, sheet.getRow(1).getCell(0).getNumericCellValue());
            assertEquals("Asha", sheet.getRow(1).getCell(1).getStringCellValue());
            assertEquals(88.5, sheet.getRow(1).getCell(2).getNumericCellValue());
            assertEquals("late", sheet.getRow(2).getCell(3).getStringCellValue());

            Row emptyNote = wb.getSheet("Notifications").getRow(0);
            assertNotNull(emptyNote);
            assertTrue(emptyNote.getCell(0).getStringCellValue().toLowerCase().contains("no records"));
        }
    }
}
