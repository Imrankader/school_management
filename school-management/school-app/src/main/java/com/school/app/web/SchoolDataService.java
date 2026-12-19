package com.school.app.web;

import com.school.common.module.SchoolDataModule;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.ClassUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The admin's "back up, then clear all data" action for one school. Every module keeps its own database, so
 * this only orchestrates: it asks each {@link SchoolDataModule} (in their declared order) for counts, rows to
 * back up, or to delete the school's records. It never decides which school: callers pass the admin's own.
 */
@Service
public class SchoolDataService {

    private static final Logger log = LoggerFactory.getLogger(SchoolDataService.class);

    private static final int MAX_CELL_TEXT = 32000; // Excel allows 32,767 characters per cell
    private static final int MAX_SHEET_NAME = 31;

    private final List<SchoolDataModule> modules;

    public SchoolDataService(List<SchoolDataModule> modules) {
        this.modules = modules;
    }

    /** Dataset name to number of records the school has, across every module. */
    public Map<String, Long> summary(Long schoolId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (SchoolDataModule module : modules) {
            counts.putAll(module.countSchoolData(schoolId));
        }
        return counts;
    }

    /** A readable Excel copy of everything {@link #clear} would delete: an About sheet, then one sheet per dataset. */
    public byte[] backup(Long schoolId) throws IOException {
        Map<String, List<Map<String, Object>>> datasets = new LinkedHashMap<>();
        for (SchoolDataModule module : modules) {
            datasets.putAll(module.exportSchoolData(schoolId));
        }

        SXSSFWorkbook workbook = new SXSSFWorkbook(100); // streams rows to disk: large schools must not fill the heap
        try {
            Font bold = workbook.createFont();
            bold.setBold(true);
            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFont(bold);

            Set<String> usedNames = new LinkedHashSet<>();
            Sheet about = workbook.createSheet(uniqueSheetName("About", usedNames));
            int r = 0;
            writeText(about.createRow(r++), 0, "School data backup", headerStyle);
            writeText(about.createRow(r++), 0, "Created");
            writeText(about.getRow(r - 1), 1, LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm")));
            r++;
            Row aboutHeader = about.createRow(r++);
            writeText(aboutHeader, 0, "Dataset", headerStyle);
            writeText(aboutHeader, 1, "Records", headerStyle);
            for (Map.Entry<String, List<Map<String, Object>>> e : datasets.entrySet()) {
                Row line = about.createRow(r++);
                writeText(line, 0, e.getKey());
                line.createCell(1).setCellValue(e.getValue().size());
            }
            r++;
            writeText(about.createRow(r++), 0,
                    "This is a readable copy of your records. Passwords and photos are not included, and it is not a one-click restore.");

            for (Map.Entry<String, List<Map<String, Object>>> e : datasets.entrySet()) {
                Sheet sheet = workbook.createSheet(uniqueSheetName(e.getKey(), usedNames));
                List<Map<String, Object>> rows = e.getValue();
                if (rows.isEmpty()) {
                    writeText(sheet.createRow(0), 0, "No records in this dataset.");
                    continue;
                }
                Set<String> columns = new LinkedHashSet<>();
                rows.forEach(row -> columns.addAll(row.keySet()));
                List<String> columnList = new ArrayList<>(columns);

                Row header = sheet.createRow(0);
                for (int c = 0; c < columnList.size(); c++) {
                    writeText(header, c, columnList.get(c), headerStyle);
                }
                int rowIndex = 1;
                for (Map<String, Object> record : rows) {
                    Row row = sheet.createRow(rowIndex++);
                    for (int c = 0; c < columnList.size(); c++) {
                        writeValue(row, c, record.get(columnList.get(c)));
                    }
                }
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return out.toByteArray();
        } finally {
            workbook.dispose();
            workbook.close();
        }
    }

    /**
     * Permanently deletes the school's records in every module and returns how many were deleted per dataset.
     * One module failing does not stop the others (each has its own database, so there is no single transaction):
     * the failures are reported together, and running it again finishes the job.
     */
    public Map<String, Long> clear(Long schoolId) {
        Map<String, Long> deleted = new LinkedHashMap<>();
        List<String> failures = new ArrayList<>();
        for (SchoolDataModule module : modules) {
            String name = ClassUtils.getUserClass(module).getSimpleName();
            try {
                deleted.putAll(module.clearSchoolData(schoolId));
            } catch (RuntimeException e) {
                log.error("Clearing school {} data failed in {}", schoolId, name, e);
                failures.add(name + ": " + e.getMessage());
            }
        }
        log.warn("Cleared school {} data: {}{}", schoolId, deleted, failures.isEmpty() ? "" : " (failures: " + failures + ")");
        if (!failures.isEmpty()) {
            throw new SchoolDataClearException(deleted, failures);
        }
        return deleted;
    }

    /** Some modules were cleared and some were not; carries what was deleted and what failed. */
    public static class SchoolDataClearException extends RuntimeException {
        private final Map<String, Long> deleted;
        private final List<String> failures;

        public SchoolDataClearException(Map<String, Long> deleted, List<String> failures) {
            super("Some data could not be cleared: " + String.join("; ", failures));
            this.deleted = deleted;
            this.failures = failures;
        }

        public Map<String, Long> getDeleted() {
            return deleted;
        }

        public List<String> getFailures() {
            return failures;
        }
    }

    // ---- workbook helpers ----

    private static String uniqueSheetName(String wanted, Set<String> used) {
        String base = wanted.replaceAll("[\\\\/?*\\[\\]:]", "-").trim();
        if (base.isEmpty()) base = "Sheet";
        if (base.length() > MAX_SHEET_NAME) base = base.substring(0, MAX_SHEET_NAME);
        String name = base;
        int n = 2;
        while (!used.add(name.toLowerCase())) {
            String suffix = " " + n++;
            name = base.substring(0, Math.min(base.length(), MAX_SHEET_NAME - suffix.length())) + suffix;
        }
        return name;
    }

    private static void writeText(Row row, int column, String text) {
        writeText(row, column, text, null);
    }

    private static void writeText(Row row, int column, String text, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue(text);
        if (style != null) cell.setCellStyle(style);
    }

    private static void writeValue(Row row, int column, Object value) {
        if (value == null) return; // blank cell
        Cell cell = row.createCell(column);
        if (value instanceof Number n) {
            cell.setCellValue(n.doubleValue());
        } else if (value instanceof Boolean b) {
            cell.setCellValue(b);
        } else {
            String text = value.toString();
            cell.setCellValue(text.length() > MAX_CELL_TEXT ? text.substring(0, MAX_CELL_TEXT) : text);
        }
    }
}
