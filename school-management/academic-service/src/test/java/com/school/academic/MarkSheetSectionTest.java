package com.school.academic;

import com.school.academic.dto.BulkUploadResult;
import com.school.academic.dto.StudentInfoDTO;
import com.school.academic.entity.Exam;
import com.school.academic.entity.Mark;
import com.school.academic.entity.Subject;
import com.school.academic.repository.ExamRepository;
import com.school.academic.repository.MarkRepository;
import com.school.academic.repository.SubjectRepository;
import com.school.academic.service.MarkBulkUploadService;
import com.school.academic.service.SectionSubjectService;
import com.school.academic.service.StudentServiceClient;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * XI / XII sections study different subjects. The mark sheet can be made for one class + section with
 * that section's subjects, and an upload must still save every mark the sheet has, whatever the
 * section is set up with.
 */
class MarkSheetSectionTest {

    private static final Long SCHOOL = 1L;

    private MarkRepository markRepository;
    private SectionSubjectService sectionSubjectService;
    private MarkBulkUploadService service;

    private final Subject physics = Subject.builder().id(1L).name("Physics").schoolId(SCHOOL).build();
    private final Subject biology = Subject.builder().id(2L).name("Biology").schoolId(SCHOOL).build();
    private final Subject accountancy = Subject.builder().id(3L).name("Accountancy").schoolId(SCHOOL).build();

    private final StudentInfoDTO arun = student(11L, "Arun", "Class 11", "A");
    private final StudentInfoDTO bala = student(12L, "Bala", "Class 11", "B");
    private final StudentInfoDTO chitra = student(13L, "Chitra", "Class 11", "A");
    private final StudentInfoDTO kumarA = student(14L, "Kumar", "Class 11", "A");
    private final StudentInfoDTO kumarB = student(15L, "Kumar", "Class 11", "B");
    private final StudentInfoDTO tenth = student(16L, "Devi", "Class 10", "A");

    @BeforeEach
    void setUp() {
        markRepository = Mockito.mock(MarkRepository.class);
        SubjectRepository subjectRepository = Mockito.mock(SubjectRepository.class);
        ExamRepository examRepository = Mockito.mock(ExamRepository.class);
        StudentServiceClient client = Mockito.mock(StudentServiceClient.class);
        sectionSubjectService = Mockito.mock(SectionSubjectService.class);
        service = new MarkBulkUploadService(markRepository, subjectRepository, examRepository, client, sectionSubjectService);

        List<Subject> all = List.of(physics, biology, accountancy);
        Mockito.when(subjectRepository.findBySchoolId(SCHOOL)).thenReturn(all);
        for (Subject s : all) {
            Mockito.when(subjectRepository.findByIdAndSchoolId(s.getId(), SCHOOL)).thenReturn(Optional.of(s));
        }
        Mockito.when(examRepository.findBySchoolId(SCHOOL)).thenReturn(List.of(
                Exam.builder().id(100L).name("Quarterly").totalMarks(100).schoolId(SCHOOL).build()));
        Mockito.when(client.getAllStudents(SCHOOL)).thenReturn(List.of(bala, chitra, arun, kumarA, kumarB, tenth));
        Mockito.when(markRepository.findFirstByStudentIdAndSubjectNameIgnoreCaseAndExamNameIgnoreCaseAndSchoolId(
                Mockito.anyLong(), Mockito.anyString(), Mockito.anyString(), Mockito.anyLong())).thenReturn(Optional.empty());
    }

    // ---- template ----

    @Test
    void sectionTemplateHasOnlyThatSectionsStudentsAndItsOwnSubjects() throws IOException {
        Mockito.when(sectionSubjectService.getSubjectIds(SCHOOL, "Class 11", "A")).thenReturn(List.of(1L, 2L));

        List<List<String>> rows = read(service.generateTemplate("Class 11", "A", List.of(), "Quarterly", SCHOOL));

        assertEquals(List.of("S.No", "Mobile", "Name", "Class", "Section", "Physics", "Biology",
                "Total", "Average", "Grade", "A Physics", "A Biology"), rows.get(0));
        assertEquals(List.of("Arun", "Chitra", "Kumar"), names(rows));
        for (List<String> row : rows.subList(1, rows.size())) {
            assertEquals("XI", row.get(3));
            assertEquals("A", row.get(4));
        }
    }

    @Test
    void chosenSubjectsWinOverTheSectionSetup() throws IOException {
        List<List<String>> rows = read(service.generateTemplate("Class 11", "B", List.of(3L), null, SCHOOL));

        assertEquals("Accountancy", rows.get(0).get(5));
        assertEquals(List.of("Bala", "Kumar"), names(rows));
        Mockito.verify(sectionSubjectService, Mockito.never()).getSubjectIds(Mockito.any(), Mockito.any(), Mockito.any());
    }

    @Test
    void noSectionKeepsEverySectionOfTheClassSortedBySection() throws IOException {
        List<List<String>> rows = read(service.generateTemplate("Class 11", "", List.of(1L, 3L), null, SCHOOL));

        assertEquals(List.of("Arun", "Chitra", "Kumar", "Bala", "Kumar"), names(rows));
        assertEquals(List.of("A", "A", "A", "B", "B"), rows.subList(1, rows.size()).stream().map(r -> r.get(4)).toList());
    }

    @Test
    void noSubjectsAndNoSectionSetupIsRejected() {
        Mockito.when(sectionSubjectService.getSubjectIds(SCHOOL, "Class 11", "C")).thenReturn(List.of());
        assertThrows(IllegalArgumentException.class,
                () -> service.generateTemplate("Class 11", "C", List.of(), null, SCHOOL));
    }

    // ---- upload ----

    @Test
    void uploadSavesEverySubjectColumnWhateverTheSectionIsSetUpWith() throws IOException {
        // XI-A is set up with Physics + Biology, but the sheet also carries Accountancy marks: all must be saved
        Mockito.when(sectionSubjectService.getSubjectIds(Mockito.any(), Mockito.any(), Mockito.any())).thenReturn(List.of(1L, 2L));
        byte[] sheet = sheet(
                List.of("S.No", "Mobile", "Name", "Class", "Section", "Physics", "Biology", "Accountancy", "A Physics"),
                List.of("1", "", "Arun", "XI", "A", "90", "85", "70", ""),
                List.of("2", "", "Chitra", "XI", "A", "", "", "", "A"),
                List.of("3", "", "Bala", "XI", "B", "", "", "65", ""));

        BulkUploadResult result = service.processBulkUpload(file(sheet), "Quarterly", SCHOOL);

        assertEquals(0, result.getFailed(), () -> String.valueOf(result.getErrors()));
        assertEquals(5, result.getSuccessful());
        Map<String, String> saved = savedMarks();
        assertEquals(Map.of(
                "Arun/Physics", "90.0", "Arun/Biology", "85.0", "Arun/Accountancy", "70.0",
                "Chitra/Physics", "AB", "Bala/Accountancy", "65.0"), saved);
    }

    @Test
    void sectionColumnTellsNamesakesInDifferentSectionsApart() throws IOException {
        byte[] sheet = sheet(
                List.of("Name", "Class", "Section", "Physics"),
                List.of("Kumar", "XI", "B", "55"),
                List.of("Kumar", "XI", "A", "66"));

        BulkUploadResult result = service.processBulkUpload(file(sheet), "Quarterly", SCHOOL);

        assertEquals(0, result.getFailed(), () -> String.valueOf(result.getErrors()));
        ArgumentCaptor<Mark> captor = ArgumentCaptor.forClass(Mark.class);
        Mockito.verify(markRepository, Mockito.times(2)).save(captor.capture());
        assertEquals(15L, captor.getAllValues().get(0).getStudentId());
        assertEquals("B", captor.getAllValues().get(0).getSection());
        assertEquals(14L, captor.getAllValues().get(1).getStudentId());
    }

    @Test
    void sheetWithoutSectionColumnStillUploads() throws IOException {
        byte[] sheet = sheet(
                List.of("S.No", "Mobile", "Name", "Class", "Physics", "Accountancy"),
                List.of("1", "", "Arun", "XI", "88", ""),
                List.of("2", "", "Bala", "XI", "", "77"));

        BulkUploadResult result = service.processBulkUpload(file(sheet), "Quarterly", SCHOOL);

        assertEquals(0, result.getFailed(), () -> String.valueOf(result.getErrors()));
        assertEquals(Map.of("Arun/Physics", "88.0", "Bala/Accountancy", "77.0"), savedMarks());
    }

    @Test
    void namesakesWithoutSectionAreStillReportedNotGuessed() throws IOException {
        byte[] sheet = sheet(List.of("Name", "Class", "Physics"), List.of("Kumar", "XI", "50"));

        BulkUploadResult result = service.processBulkUpload(file(sheet), "Quarterly", SCHOOL);

        assertEquals(1, result.getFailed());
        assertEquals("Ambiguous Student", result.getErrors().get(0).getIssue());
        Mockito.verify(markRepository, Mockito.never()).save(Mockito.any());
    }

    // ---- helpers ----

    private Map<String, String> savedMarks() {
        ArgumentCaptor<Mark> captor = ArgumentCaptor.forClass(Mark.class);
        Mockito.verify(markRepository, Mockito.atLeast(0)).save(captor.capture());
        Map<String, String> saved = new HashMap<>();
        for (Mark m : captor.getAllValues()) {
            saved.put(m.getStudentName() + "/" + m.getSubjectName(),
                    "AB".equals(m.getGrade()) ? "AB" : String.valueOf(m.getMarksObtained()));
        }
        return saved;
    }

    private static StudentInfoDTO student(Long id, String name, String cls, String section) {
        return StudentInfoDTO.builder().id(id).name(name).admissionNumber("ADM-" + id)
                .className(cls).section(section).isActive(true).build();
    }

    private static List<String> names(List<List<String>> rows) {
        return rows.subList(1, rows.size()).stream().map(r -> r.get(2)).toList();
    }

    private static MockMultipartFile file(byte[] bytes) {
        return new MockMultipartFile("file", "marks.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);
    }

    @SafeVarargs
    private static byte[] sheet(List<String>... rows) throws IOException {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sh = wb.createSheet("Marks");
            for (int r = 0; r < rows.length; r++) {
                Row row = sh.createRow(r);
                for (int c = 0; c < rows[r].size(); c++) {
                    String v = rows[r].get(c);
                    if (v.isEmpty()) continue;
                    if (r > 0 && v.matches("\\d+(\\.\\d+)?")) row.createCell(c).setCellValue(Double.parseDouble(v));
                    else row.createCell(c).setCellValue(v);
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    private static List<List<String>> read(byte[] bytes) throws IOException {
        DataFormatter fmt = new DataFormatter();
        List<List<String>> rows = new ArrayList<>();
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Sheet sh = wb.getSheetAt(0);
            int width = sh.getRow(0).getLastCellNum();
            for (Row row : sh) {
                List<String> cells = new ArrayList<>();
                for (int c = 0; c < width; c++) {
                    Cell cell = row.getCell(c);
                    cells.add(cell == null || cell.getCellType() == CellType.FORMULA ? "" : fmt.formatCellValue(cell));
                }
                rows.add(cells);
            }
        }
        return rows;
    }
}
