package com.school.app.management;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PdfReportServiceTest {

    private final PdfReportService pdfReportService = new PdfReportService();

    @Test
    void rendersGivenContentIntoARealPdf() throws Exception {
        byte[] pdf = pdfReportService.render("Test Report",
                List.of("Name", "Class"), List.of(List.of("Asha", "5"), List.of("Ravi", "6")));

        assertThat(pdf).isNotEmpty();
        PdfReader reader = new PdfReader(pdf);
        String text = new PdfTextExtractor(reader).getTextFromPage(1);
        reader.close();
        assertThat(text).contains("Test Report", "Name", "Class", "Asha", "Ravi");
    }

    @Test
    void rendersAnEmptyReportWithHeadersOnly() throws Exception {
        byte[] pdf = pdfReportService.render("Empty", List.of("Name"), List.of());

        PdfReader reader = new PdfReader(pdf);
        String text = new PdfTextExtractor(reader).getTextFromPage(1);
        reader.close();
        assertThat(text).contains("Empty", "Name");
    }

    @Test
    void aShortRowDoesNotShiftTheCellsAfterIt() throws Exception {
        byte[] pdf = pdfReportService.render("Ragged",
                List.of("A", "B"), List.of(List.of("only-a"), List.of("a2", "b2")));

        PdfReader reader = new PdfReader(pdf);
        String text = new PdfTextExtractor(reader).getTextFromPage(1);
        reader.close();
        assertThat(text).contains("only-a", "a2", "b2");
    }
}
