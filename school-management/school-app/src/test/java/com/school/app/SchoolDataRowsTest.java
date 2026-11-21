package com.school.app;

import com.school.common.module.SchoolDataRows;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Turns stored records into plain rows (readable column names) for the school backup workbook. */
public class SchoolDataRowsTest {

    enum Kind { A, B }

    static class Sample {
        static String CONSTANT = "never exported";
        Long id = 1L;
        String studentName = "Asha";
        LocalDate dateOfBirth = LocalDate.of(2015, 6, 1);
        Kind kind = Kind.B;
        Double marks = 88.5;
        Boolean active = true;
        String passwordHash = "secret";
        String remarks = null;
        List<String> tags = List.of("x");
        Object nested = new Object();
    }

    @Test
    void mapsSimpleFieldsWithReadableHeadersInDeclarationOrder() {
        List<Map<String, Object>> rows = SchoolDataRows.toRows(List.of(new Sample()), "passwordHash");

        assertEquals(1, rows.size());
        Map<String, Object> row = rows.get(0);
        assertEquals(List.of("Id", "Student Name", "Date Of Birth", "Kind", "Marks", "Active", "Remarks"),
                List.copyOf(row.keySet()));
        assertEquals(1L, row.get("Id"));
        assertEquals("Asha", row.get("Student Name"));
        assertEquals("2015-06-01", row.get("Date Of Birth"));
        assertEquals("B", row.get("Kind"));
        assertEquals(88.5, row.get("Marks"));
        assertEquals(true, row.get("Active"));
    }

    @Test
    void leavesOutExcludedSecretsStaticFieldsCollectionsAndObjects() {
        Map<String, Object> row = SchoolDataRows.toRows(List.of(new Sample()), "passwordHash").get(0);

        assertFalse(row.containsKey("Password Hash"));
        assertFalse(row.containsKey("Constant"));
        assertFalse(row.containsKey("Tags"));
        assertFalse(row.containsKey("Nested"));
    }

    @Test
    void nullValuesStayNullSoTheCellIsBlank() {
        Map<String, Object> row = SchoolDataRows.toRows(List.of(new Sample()), "passwordHash").get(0);

        assertTrue(row.containsKey("Remarks"));
        assertNull(row.get("Remarks"));
    }

    @Test
    void noRecordsGivesNoRows() {
        assertTrue(SchoolDataRows.toRows(List.of()).isEmpty());
    }
}
