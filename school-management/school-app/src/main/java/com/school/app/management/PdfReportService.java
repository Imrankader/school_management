package com.school.app.management;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.util.List;

/** Renders one title plus one table to a PDF. The Report Centre builds (headers, rows) per report. */
@Service
public class PdfReportService {

    private static final Font TITLE_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
    private static final Font HEADER_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);
    private static final Font CELL_FONT = FontFactory.getFont(FontFactory.HELVETICA, 8);

    public byte[] render(String title, List<String> columnHeaders, List<List<String>> rows) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 28, 28, 28, 28);
        try {
            PdfWriter.getInstance(document, out);
            document.open();

            Paragraph heading = new Paragraph(title, TITLE_FONT);
            heading.setSpacingAfter(10);
            document.add(heading);

            PdfPTable table = new PdfPTable(columnHeaders.size());
            table.setWidthPercentage(100);
            // A table made only of header rows is dropped by OpenPDF, so with no data rows the header
            // is left as an ordinary row and still prints.
            table.setHeaderRows(rows.isEmpty() ? 0 : 1);
            for (String header : columnHeaders) {
                PdfPCell cell = new PdfPCell(new Phrase(header, HEADER_FONT));
                cell.setBackgroundColor(new Color(230, 230, 230));
                cell.setHorizontalAlignment(Element.ALIGN_LEFT);
                cell.setPadding(4);
                table.addCell(cell);
            }
            for (List<String> row : rows) {
                // Pad/truncate to the header width so one short row can't shift every later cell.
                for (int i = 0; i < columnHeaders.size(); i++) {
                    String value = i < row.size() && row.get(i) != null ? row.get(i) : "";
                    PdfPCell cell = new PdfPCell(new Phrase(value, CELL_FONT));
                    cell.setPadding(3);
                    table.addCell(cell);
                }
            }
            document.add(table);
        } catch (DocumentException e) {
            throw new IllegalStateException("Could not render the PDF report.", e);
        } finally {
            document.close();
        }
        return out.toByteArray();
    }
}
