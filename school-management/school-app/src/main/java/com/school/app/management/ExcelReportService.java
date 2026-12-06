package com.school.app.management;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

/** Renders one header row plus data rows to an .xlsx, mirroring the (headers, rows) contract of PdfReportService. */
@Service
public class ExcelReportService {

    public byte[] render(String sheetName, List<String> columnHeaders, List<List<String>> rows) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(WorkbookUtil.createSafeSheetName(sheetName));

            Font bold = workbook.createFont();
            bold.setBold(true);
            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFont(bold);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < columnHeaders.size(); i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(columnHeaders.get(i));
                cell.setCellStyle(headerStyle);
            }

            int rowIndex = 1;
            for (List<String> row : rows) {
                Row dataRow = sheet.createRow(rowIndex++);
                for (int i = 0; i < columnHeaders.size(); i++) {
                    // Always a string cell, so a value starting with "=" is shown as text and never evaluated.
                    dataRow.createCell(i).setCellValue(i < row.size() && row.get(i) != null ? row.get(i) : "");
                }
            }

            for (int i = 0; i < columnHeaders.size(); i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not render the Excel report.", e);
        }
    }
}
