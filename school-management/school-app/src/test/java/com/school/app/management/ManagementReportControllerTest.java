package com.school.app.management;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import com.school.academic.entity.BoardResult;
import com.school.academic.entity.Mark;
import com.school.academic.repository.BoardResultRepository;
import com.school.academic.repository.MarkRepository;
import com.school.attendance.entity.Attendance;
import com.school.attendance.entity.LeaveRequest;
import com.school.attendance.entity.TeacherLeaveRequest;
import com.school.attendance.repository.AttendanceRepository;
import com.school.attendance.repository.LeaveRequestRepository;
import com.school.attendance.repository.TeacherLeaveRequestRepository;
import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.AuditLogRepository;
import com.school.auth.repository.ManagementPermissionRepository;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.common.enums.AttendanceStatus;
import com.school.common.enums.FeeStatus;
import com.school.common.enums.PersonType;
import com.school.common.enums.Role;
import com.school.fee.entity.Fee;
import com.school.fee.entity.Payment;
import com.school.fee.repository.FeeRepository;
import com.school.fee.repository.PaymentRepository;
import com.school.student.entity.Student;
import com.school.student.repository.StudentRepository;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/management/reports/{reportType} (reports plan, Task 3). Same MockMvc-with-filters-off
 *  pattern as the module controller tests: ManagementAccessGuard is the authorization under test. */
@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
class ManagementReportControllerTest {

    private static final String PHONE = "9876500001";
    private static final String ADDRESS = "7 Report Road";
    private static final String ADMISSION = "MGMT-RPT-1";

    /** One value that only the matching report can carry, seeded in the school under test. */
    private static final Map<ReportType, String> MARKER = Map.ofEntries(
            Map.entry(ReportType.STUDENT_DIRECTORY, ADMISSION),
            Map.entry(ReportType.CLASS_WISE_STUDENTS, ADMISSION),
            Map.entry(ReportType.STAFF_DIRECTORY, "Report Teacher"),
            Map.entry(ReportType.STUDENT_ATTENDANCE, ADMISSION),
            Map.entry(ReportType.STAFF_ATTENDANCE, "Report Teacher"),
            Map.entry(ReportType.FEE_COLLECTION, "Class 5"),
            Map.entry(ReportType.OUTSTANDING_FEES, ADMISSION),
            Map.entry(ReportType.PAYMENT_HISTORY, "RPTCASH"),
            Map.entry(ReportType.EXAMINATION_RESULTS, "RPTMIDTERM"),
            Map.entry(ReportType.BOARD_RESULTS, "RPTBOARD"),
            Map.entry(ReportType.STUDENT_LEAVE, "RPTSTUDENTLEAVE"),
            Map.entry(ReportType.STAFF_LEAVE, "RPTSTAFFLEAVE"));

    private static final String[] ALL_REPORT_KEYS = {
            ManagementPermission.REPORT_STUDENTS, ManagementPermission.REPORT_STAFF,
            ManagementPermission.REPORT_ATTENDANCE, ManagementPermission.REPORT_FINANCE,
            ManagementPermission.REPORT_EXAMINATIONS, ManagementPermission.REPORT_BOARD_RESULTS};

    private static final List<String> EMAILS = List.of(
            "mgmt-report-all@example.com", "mgmt-report-nosens@example.com", "mgmt-report-nofin@example.com",
            "mgmt-report-teacher@example.com");

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;
    @Autowired ManagementPermissionRepository permissionRepository;
    @Autowired StudentRepository studentRepository;
    @Autowired AttendanceRepository attendanceRepository;
    @Autowired LeaveRequestRepository leaveRequestRepository;
    @Autowired TeacherLeaveRequestRepository teacherLeaveRequestRepository;
    @Autowired FeeRepository feeRepository;
    @Autowired PaymentRepository paymentRepository;
    @Autowired MarkRepository markRepository;
    @Autowired BoardResultRepository boardResultRepository;
    @Autowired AuditLogRepository auditLogRepository;

    private School school;
    private School otherSchool;
    private final List<Runnable> cleanup = new ArrayList<>();

    @BeforeEach
    void seed() {
        EMAILS.forEach(email -> userRepository.findByEmail(email).ifPresent(user -> {
            permissionRepository.deleteAll(permissionRepository.findByUserId(user.getId()));
            userRepository.delete(user);
        }));
        List.of(ADMISSION, "MGMT-RPT-OTHER").forEach(a ->
                studentRepository.findByAdmissionNumber(a).ifPresent(studentRepository::delete));
        schoolRepository.findAll().stream()
                .filter(s -> Set.of("MgmtReportSchool", "MgmtReportOtherSchool").contains(s.getName()))
                .forEach(schoolRepository::delete);

        school = schoolRepository.save(School.builder().name("MgmtReportSchool").build());
        otherSchool = schoolRepository.save(School.builder().name("MgmtReportOtherSchool").build());
        Long id = school.getId();
        LocalDate today = LocalDate.now();

        Student student = studentRepository.save(Student.builder().admissionNumber(ADMISSION).name("Report Student")
                .className("Class 5").section("A").gender("F").contactNumber(PHONE).address(ADDRESS)
                .isActive(true).schoolId(id).build());
        cleanup.add(() -> studentRepository.delete(student));
        Student other = studentRepository.save(Student.builder().admissionNumber("MGMT-RPT-OTHER").name("Other School Student")
                .className("Class 5").section("A").isActive(true).schoolId(otherSchool.getId()).build());
        cleanup.add(() -> studentRepository.delete(other));

        User teacher = userRepository.save(User.builder().name("Report Teacher").email("mgmt-report-teacher@example.com")
                .password("x").role(Role.TEACHER).status("ACTIVE").schoolId(id).build());
        cleanup.add(() -> userRepository.delete(teacher));

        Attendance studentAttendance = attendanceRepository.save(Attendance.builder().personType(PersonType.STUDENT)
                .personId(student.getId()).date(today).status(AttendanceStatus.PRESENT).schoolId(id).build());
        Attendance teacherAttendance = attendanceRepository.save(Attendance.builder().personType(PersonType.TEACHER)
                .personId(teacher.getId()).date(today).status(AttendanceStatus.PRESENT).schoolId(id).build());
        cleanup.add(() -> attendanceRepository.delete(studentAttendance));
        cleanup.add(() -> attendanceRepository.delete(teacherAttendance));

        LeaveRequest studentLeave = leaveRequestRepository.save(LeaveRequest.builder().studentId(student.getId())
                .parentId(student.getId()).startDate(today).reason("RPTSTUDENTLEAVE").schoolId(id).build());
        TeacherLeaveRequest staffLeave = teacherLeaveRequestRepository.save(TeacherLeaveRequest.builder()
                .teacherId(teacher.getId()).teacherName("Report Teacher").startDate(today).reason("RPTSTAFFLEAVE")
                .schoolId(id).build());
        cleanup.add(() -> leaveRequestRepository.delete(studentLeave));
        cleanup.add(() -> teacherLeaveRequestRepository.delete(staffLeave));

        Fee fee = feeRepository.save(Fee.builder().studentId(student.getId()).admissionNumber(ADMISSION)
                .studentName("Report Student").className("Class 5").totalAmount(new BigDecimal("5000"))
                .paidAmount(new BigDecimal("1000")).pendingAmount(new BigDecimal("4000"))
                .status(FeeStatus.PENDING).schoolId(id).build());
        Payment payment = paymentRepository.save(Payment.builder().feeId(fee.getId()).studentId(student.getId())
                .amountPaid(new BigDecimal("1000")).paymentDate(today).paymentMethod("RPTCASH").schoolId(id).build());
        cleanup.add(() -> paymentRepository.delete(payment));
        cleanup.add(() -> feeRepository.delete(fee));

        Mark mark = markRepository.save(Mark.builder().studentId(student.getId()).admissionNumber(ADMISSION)
                .studentName("Report Student").className("Class 5").section("A").examId(987_001L).examName("RPTMIDTERM")
                .subjectId(987_002L).subjectName("Maths").marksObtained(80.0).maxMarks(100.0).schoolId(id).build());
        cleanup.add(() -> markRepository.delete(mark));

        BoardResult board = boardResultRepository.save(BoardResult.builder().studentName("Report Student")
                .board("RPTBOARD").standard("X").academicYear("2025-26").totalMarks(450.0).schoolId(id).build());
        cleanup.add(() -> boardResultRepository.delete(board));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        for (int i = cleanup.size() - 1; i >= 0; i--) {
            cleanup.get(i).run();
        }
        cleanup.clear();
    }

    private User manager(String email, String... permissionKeys) {
        User mgmt = userRepository.save(User.builder().name("Mgmt Reports").email(email).password("x")
                .role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        for (String key : permissionKeys) {
            permissionRepository.save(ManagementPermission.builder().userId(mgmt.getId()).permissionKey(key).allowed(true).build());
        }
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(email, null, List.of()));
        return mgmt;
    }

    private static String[] withSensitive(String... keys) {
        String[] all = java.util.Arrays.copyOf(keys, keys.length + 1);
        all[keys.length] = ManagementPermission.SENSITIVE_DATA;
        return all;
    }

    private byte[] download(ReportType type, String format) throws Exception {
        return mockMvc.perform(get("/api/management/reports/" + type.name()).param("format", format))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
    }

    private static List<List<String>> sheetRows(byte[] xlsx) throws Exception {
        List<List<String>> rows = new ArrayList<>();
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            Sheet sheet = workbook.getSheetAt(0);
            for (Row row : sheet) {
                List<String> cells = new ArrayList<>();
                for (Cell cell : row) {
                    cells.add(cell.getStringCellValue());
                }
                rows.add(cells);
            }
        }
        return rows;
    }

    private static String pdfText(byte[] pdf) throws Exception {
        PdfReader reader = new PdfReader(pdf);
        try {
            PdfTextExtractor extractor = new PdfTextExtractor(reader);
            StringBuilder text = new StringBuilder();
            for (int page = 1; page <= reader.getNumberOfPages(); page++) {
                text.append(extractor.getTextFromPage(page)).append('\n');
            }
            return text.toString();
        } finally {
            reader.close();
        }
    }

    private long auditRows(String action, String actorEmail) {
        return auditLogRepository.findAll().stream()
                .filter(e -> action.equals(e.getAction()) && actorEmail.equals(e.getActorEmail()))
                .count();
    }

    /** Review Focus item 5: loop the whole enum, and prove each type carries its own seeded data. */
    @Test
    void allTwelveReportTypesProduceTheirOwnDataInBothFormats() throws Exception {
        manager("mgmt-report-all@example.com", withSensitive(ALL_REPORT_KEYS));

        for (ReportType type : ReportType.values()) {
            List<List<String>> rows = sheetRows(download(type, "excel"));
            assertThat(rows).as("%s excel has a header and at least one data row", type).hasSizeGreaterThanOrEqualTo(2);
            Set<String> dataCells = new HashSet<>();
            rows.stream().skip(1).forEach(dataCells::addAll);
            assertThat(dataCells).as("%s excel data", type).anyMatch(c -> c.contains(MARKER.get(type)));

            byte[] pdf = download(type, "pdf");
            assertThat(new String(pdf, 0, 4, java.nio.charset.StandardCharsets.ISO_8859_1)).isEqualTo("%PDF");
            assertThat(pdfText(pdf)).as("%s pdf", type).contains(MARKER.get(type));
        }
    }

    /** Review Focus item 1: absent from the generated bytes, not just blank-looking. */
    @Test
    void studentReportsOmitPhoneAndAddressWhenSensitiveDataNotGranted() throws Exception {
        manager("mgmt-report-nosens@example.com", ManagementPermission.REPORT_STUDENTS);

        for (ReportType type : List.of(ReportType.STUDENT_DIRECTORY, ReportType.CLASS_WISE_STUDENTS)) {
            List<List<String>> rows = sheetRows(download(type, "excel"));
            assertThat(rows.get(0)).as("%s headers", type).doesNotContain("Phone", "Address");
            assertThat(rows.stream().flatMap(List::stream)).as("%s cells", type).doesNotContain(PHONE, ADDRESS);
            assertThat(rows).as("%s still lists the student", type).hasSizeGreaterThanOrEqualTo(2);

            String pdf = pdfText(download(type, "pdf"));
            assertThat(pdf).as("%s pdf", type).contains(ADMISSION).doesNotContain(PHONE, ADDRESS, "Phone", "Address");
        }
    }

    @Test
    void studentReportsIncludePhoneAndAddressAndAuditTheViewWhenSensitiveDataGranted() throws Exception {
        User mgmt = manager("mgmt-report-all@example.com", withSensitive(ManagementPermission.REPORT_STUDENTS));
        long downloads = auditRows("MANAGEMENT_REPORT_DOWNLOADED", mgmt.getEmail());
        long views = auditRows("MANAGEMENT_SENSITIVE_DATA_VIEWED", mgmt.getEmail());

        List<List<String>> rows = sheetRows(download(ReportType.STUDENT_DIRECTORY, "excel"));

        assertThat(rows.get(0)).contains("Phone", "Address");
        assertThat(rows.stream().flatMap(List::stream)).contains(PHONE, ADDRESS);
        assertThat(auditRows("MANAGEMENT_REPORT_DOWNLOADED", mgmt.getEmail())).isEqualTo(downloads + 1);
        assertThat(auditRows("MANAGEMENT_SENSITIVE_DATA_VIEWED", mgmt.getEmail())).isEqualTo(views + 1);
    }

    @Test
    void financeReportsMaskTheIndividualAmountColumnsWithoutSensitiveData() throws Exception {
        manager("mgmt-report-nosens@example.com", ManagementPermission.REPORT_FINANCE);

        List<List<String>> outstanding = sheetRows(download(ReportType.OUTSTANDING_FEES, "excel"));
        assertThat(outstanding.get(0)).doesNotContain("Outstanding");
        assertThat(outstanding.stream().flatMap(List::stream)).doesNotContain("4000.00");

        List<List<String>> payments = sheetRows(download(ReportType.PAYMENT_HISTORY, "excel"));
        assertThat(payments.get(0)).doesNotContain("Amount");
        assertThat(payments.stream().flatMap(List::stream)).doesNotContain("1000.00");

        // Class-level totals are an aggregate: they always show.
        List<List<String>> collection = sheetRows(download(ReportType.FEE_COLLECTION, "excel"));
        assertThat(collection.get(0)).contains("Outstanding");
    }

    /** Review Focus item 2. */
    @Test
    void allThreeFinanceReportsRejectedWithoutReportFinance() throws Exception {
        manager("mgmt-report-nofin@example.com", withSensitive(
                ManagementPermission.REPORT_STUDENTS, ManagementPermission.REPORT_STAFF,
                ManagementPermission.REPORT_ATTENDANCE, ManagementPermission.REPORT_EXAMINATIONS,
                ManagementPermission.REPORT_BOARD_RESULTS, ManagementPermission.MGMT_FINANCE));

        for (ReportType type : List.of(ReportType.FEE_COLLECTION, ReportType.OUTSTANDING_FEES, ReportType.PAYMENT_HISTORY)) {
            mockMvc.perform(get("/api/management/reports/" + type.name()).param("format", "excel"))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/api/management/reports/" + ReportType.STUDENT_DIRECTORY.name()).param("format", "excel"))
                .andExpect(status().isOk());
    }

    /** Review Focus item 3. */
    @Test
    void rejectsAnUnknownOrMissingFormat() throws Exception {
        manager("mgmt-report-all@example.com", ALL_REPORT_KEYS);

        mockMvc.perform(get("/api/management/reports/STUDENT_DIRECTORY").param("format", "csv"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/management/reports/STUDENT_DIRECTORY"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/management/reports/NOT_A_REPORT").param("format", "pdf"))
                .andExpect(status().isBadRequest());
    }

    /** Review Focus item 4. */
    @Test
    void boardResultsLogsADownloadButNeverASensitiveViewEvenWithTheFlagGranted() throws Exception {
        User mgmt = manager("mgmt-report-all@example.com", withSensitive(ALL_REPORT_KEYS));
        long downloads = auditRows("MANAGEMENT_REPORT_DOWNLOADED", mgmt.getEmail());
        long views = auditRows("MANAGEMENT_SENSITIVE_DATA_VIEWED", mgmt.getEmail());

        download(ReportType.BOARD_RESULTS, "pdf");

        assertThat(auditRows("MANAGEMENT_REPORT_DOWNLOADED", mgmt.getEmail())).isEqualTo(downloads + 1);
        assertThat(auditRows("MANAGEMENT_SENSITIVE_DATA_VIEWED", mgmt.getEmail())).isEqualTo(views);
    }

    @Test
    void reportsOnlyEverCoverTheCallersOwnSchoolAndIgnoreASchoolIdParameter() throws Exception {
        manager("mgmt-report-all@example.com", ALL_REPORT_KEYS);

        byte[] xlsx = mockMvc.perform(get("/api/management/reports/STUDENT_DIRECTORY")
                        .param("format", "excel").param("schoolId", String.valueOf(otherSchool.getId())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();

        List<String> cells = sheetRows(xlsx).stream().flatMap(List::stream).toList();
        assertThat(cells).contains(ADMISSION).doesNotContain("MGMT-RPT-OTHER", "Other School Student");
    }

    @Test
    void anAttendanceRangeEndingBeforeItStartsIsRejected() throws Exception {
        manager("mgmt-report-all@example.com", ALL_REPORT_KEYS);

        mockMvc.perform(get("/api/management/reports/STUDENT_ATTENDANCE").param("format", "excel")
                        .param("fromDate", "2026-12-05").param("toDate", "2026-12-01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aDateRangeFilterNarrowsLeaveReports() throws Exception {
        manager("mgmt-report-all@example.com", ALL_REPORT_KEYS);

        byte[] xlsx = mockMvc.perform(get("/api/management/reports/STUDENT_LEAVE").param("format", "excel")
                        .param("fromDate", "2000-01-01").param("toDate", "2000-01-31"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();

        assertThat(sheetRows(xlsx)).as("header only: today's leave is outside the range").hasSize(1);
    }
}
