package com.school.app.management;

import com.school.academic.dto.BoardResultDTO;
import com.school.academic.dto.MarkDTO;
import com.school.academic.service.AcademicService;
import com.school.attendance.dto.AttendanceDTO;
import com.school.attendance.dto.LeaveRecordDTO;
import com.school.attendance.entity.TeacherLeaveRequest;
import com.school.attendance.service.AttendanceService;
import com.school.auth.dto.UserSummaryDTO;
import com.school.auth.service.UserService;
import com.school.common.enums.PersonType;
import com.school.fee.dto.ClassBillingSummaryDTO;
import com.school.fee.dto.RecentPaymentDTO;
import com.school.fee.dto.StudentBillingRowDTO;
import com.school.fee.service.FeeService;
import com.school.student.dto.StudentDTO;
import com.school.student.service.StudentService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Turns each {@link ReportType} into (headers, rows) from the same service methods the Management
 * pages already call, always scoped to the caller's own school. Sensitive columns are left out
 * entirely -- header and cells -- unless {@code sensitiveAllowed}, so a masked report carries no
 * trace of the value.
 */
@Component
public class ManagementReportBuilder {

    public record Filters(LocalDate fromDate, LocalDate toDate, String className, String section,
                          String academicYear, String examName, String paymentMethod) {}

    /** {@code sensitiveColumnsIncluded}: this report has sensitive columns AND they were left in. */
    public record Table(List<String> headers, List<List<String>> rows, boolean sensitiveColumnsIncluded) {}

    private static final int MAX_ATTENDANCE_RANGE_DAYS = 366;
    private static final int EVERYTHING = 100_000;

    private final StudentService studentService;
    private final UserService userService;
    private final AttendanceService attendanceService;
    private final FeeService feeService;
    private final AcademicService academicService;

    public ManagementReportBuilder(StudentService studentService, UserService userService,
                                   AttendanceService attendanceService, FeeService feeService,
                                   AcademicService academicService) {
        this.studentService = studentService;
        this.userService = userService;
        this.attendanceService = attendanceService;
        this.feeService = feeService;
        this.academicService = academicService;
    }

    public Table build(ReportType type, Filters filters, Long schoolId, boolean sensitiveAllowed) {
        return switch (type) {
            case STUDENT_DIRECTORY -> studentDirectory(filters, schoolId, sensitiveAllowed);
            case CLASS_WISE_STUDENTS -> classWiseStudents(filters, schoolId, sensitiveAllowed);
            case STAFF_DIRECTORY -> staffDirectory();
            case STUDENT_ATTENDANCE -> studentAttendance(filters, schoolId);
            case STAFF_ATTENDANCE -> staffAttendance(filters, schoolId);
            case FEE_COLLECTION -> feeCollection(filters, schoolId);
            case OUTSTANDING_FEES -> outstandingFees(filters, schoolId, sensitiveAllowed);
            case PAYMENT_HISTORY -> paymentHistory(filters, schoolId, sensitiveAllowed);
            case EXAMINATION_RESULTS -> examinationResults(filters, schoolId);
            case BOARD_RESULTS -> boardResults(filters, schoolId);
            case STUDENT_LEAVE -> studentLeave(filters, schoolId);
            case STAFF_LEAVE -> staffLeave(filters, schoolId);
        };
    }

    // ---- Students / staff ----

    private Table studentDirectory(Filters f, Long schoolId, boolean sensitive) {
        List<String> headers = new ArrayList<>(List.of("Admission No", "Name", "Class", "Section", "Gender",
                "Date of Birth", "Father", "Mother", "Status"));
        if (sensitive) {
            headers.addAll(List.of("Phone", "Address"));
        }
        List<List<String>> rows = new ArrayList<>();
        for (StudentDTO s : students(f, schoolId)) {
            List<String> row = new ArrayList<>(List.of(text(s.getAdmissionNumber()), text(s.getName()),
                    text(s.getClassName()), text(s.getSection()), text(s.getGender()), text(s.getDateOfBirth()),
                    text(s.getFatherName()), text(s.getMotherName()), activeLabel(s)));
            if (sensitive) {
                row.addAll(List.of(phone(s), text(s.getAddress())));
            }
            rows.add(row);
        }
        return new Table(headers, rows, sensitive);
    }

    private Table classWiseStudents(Filters f, Long schoolId, boolean sensitive) {
        List<String> headers = new ArrayList<>(List.of("Class", "Section", "Admission No", "Name", "Gender"));
        if (sensitive) {
            headers.addAll(List.of("Phone", "Address"));
        }
        List<StudentDTO> sorted = students(f, schoolId).stream()
                .sorted(Comparator.comparing((StudentDTO s) -> text(s.getClassName()), FeeService::naturalClassCompare)
                        .thenComparing(s -> text(s.getSection()))
                        .thenComparing(s -> text(s.getName())))
                .toList();
        List<List<String>> rows = new ArrayList<>();
        for (StudentDTO s : sorted) {
            List<String> row = new ArrayList<>(List.of(text(s.getClassName()), text(s.getSection()),
                    text(s.getAdmissionNumber()), text(s.getName()), text(s.getGender())));
            if (sensitive) {
                row.addAll(List.of(phone(s), text(s.getAddress())));
            }
            rows.add(row);
        }
        return new Table(headers, rows, sensitive);
    }

    /** UserSummaryDTO carries no phone or address, so this report has no sensitive columns to mask. */
    private Table staffDirectory() {
        List<List<String>> rows = new ArrayList<>();
        for (UserSummaryDTO u : userService.getStaffUsers()) {
            rows.add(List.of(text(u.getName()), text(u.getEmail()), text(u.getRole()),
                    text(u.getAssignedClass()), text(u.getAssignedSection())));
        }
        return new Table(List.of("Name", "Email", "Role", "Assigned Class", "Assigned Section"), rows, false);
    }

    // ---- Attendance & leave ----

    private Table studentAttendance(Filters f, Long schoolId) {
        boolean filtering = notBlank(f.className()) || notBlank(f.section());
        Map<Long, StudentDTO> byId = students(f, schoolId).stream()
                .collect(Collectors.toMap(StudentDTO::getId, Function.identity(), (a, b) -> a));
        List<List<String>> rows = new ArrayList<>();
        for (LocalDate date : attendanceDates(f)) {
            for (AttendanceDTO a : attendanceService.getAttendanceByDateAndType(date, PersonType.STUDENT, schoolId)) {
                StudentDTO s = byId.get(a.getPersonId());
                if (s == null && filtering) {
                    continue;
                }
                rows.add(List.of(text(date),
                        s != null ? text(s.getAdmissionNumber()) : "",
                        s != null ? text(s.getName()) : "Student #" + a.getPersonId(),
                        s != null ? text(s.getClassName()) : "",
                        s != null ? text(s.getSection()) : "",
                        text(a.getStatus())));
            }
        }
        return new Table(List.of("Date", "Admission No", "Name", "Class", "Section", "Status"), rows, false);
    }

    private Table staffAttendance(Filters f, Long schoolId) {
        Map<Long, UserSummaryDTO> staff = userService.getStaffUsers().stream()
                .collect(Collectors.toMap(UserSummaryDTO::getId, Function.identity(), (a, b) -> a));
        List<List<String>> rows = new ArrayList<>();
        for (LocalDate date : attendanceDates(f)) {
            for (AttendanceDTO a : attendanceService.getAttendanceByDateAndType(date, PersonType.TEACHER, schoolId)) {
                UserSummaryDTO u = staff.get(a.getPersonId());
                rows.add(List.of(text(date),
                        u != null ? text(u.getName()) : "Staff #" + a.getPersonId(),
                        u != null ? text(u.getRole()) : "",
                        text(a.getStatus())));
            }
        }
        return new Table(List.of("Date", "Name", "Role", "Status"), rows, false);
    }

    private Table studentLeave(Filters f, Long schoolId) {
        List<List<String>> rows = new ArrayList<>();
        for (LeaveRecordDTO r : attendanceService.getAllLeaveRecordsEnriched(schoolId)) {
            LocalDate start = r.getStartDate() != null ? r.getStartDate() : r.getLeaveDate();
            if (!overlaps(start, r.getEndDate(), f) || !matches(f.className(), r.getClassName())) {
                continue;
            }
            rows.add(List.of(text(start), text(r.getEndDate() != null ? r.getEndDate() : start),
                    text(r.getAdmissionNumber()), text(r.getStudentName()), text(r.getClassName()),
                    text(r.getSection()), text(r.getReason()), text(r.getStatus())));
        }
        return new Table(List.of("Start Date", "End Date", "Admission No", "Student", "Class", "Section",
                "Reason", "Status"), rows, false);
    }

    private Table staffLeave(Filters f, Long schoolId) {
        List<List<String>> rows = new ArrayList<>();
        for (TeacherLeaveRequest r : attendanceService.getAllTeacherLeave(schoolId)) {
            if (!overlaps(r.getStartDate(), r.getEndDate(), f)) {
                continue;
            }
            rows.add(List.of(text(r.getStartDate()), text(r.getEndDate() != null ? r.getEndDate() : r.getStartDate()),
                    text(r.getTeacherName()), text(r.getAssignedClass()), text(r.getAssignedSection()),
                    text(r.getReason()), text(r.getStatus())));
        }
        return new Table(List.of("Start Date", "End Date", "Staff", "Class", "Section", "Reason", "Status"),
                rows, false);
    }

    // ---- Finance ----

    /** Class-level aggregate (current totals); already non-individual, so nothing is masked. */
    private Table feeCollection(Filters f, Long schoolId) {
        List<List<String>> rows = new ArrayList<>();
        for (ClassBillingSummaryDTO c : classSummaries(f, schoolId)) {
            rows.add(List.of(text(c.getClassName()), text(c.getTotalStudents()), money(c.getTotalAmount()),
                    money(c.getTotalPaidAmount()), money(c.getTotalOutstandingAmount())));
        }
        return new Table(List.of("Class", "Students", "Total Fees", "Paid", "Outstanding"), rows, false);
    }

    /** One row per student who still owes something; the per-student amount is the sensitive column. */
    private Table outstandingFees(Filters f, Long schoolId, boolean sensitive) {
        List<String> headers = new ArrayList<>(List.of("Class", "Admission No", "Student", "Status"));
        if (sensitive) {
            headers.add("Outstanding");
        }
        List<List<String>> rows = new ArrayList<>();
        for (ClassBillingSummaryDTO c : classSummaries(f, schoolId)) {
            for (StudentBillingRowDTO s : feeService.getStudentBillingForClass(c.getClassName(), schoolId)) {
                BigDecimal due = s.getOutstandingAmount();
                if (due == null || due.signum() <= 0) {
                    continue;
                }
                List<String> row = new ArrayList<>(List.of(text(c.getClassName()), text(s.getAdmissionNumber()),
                        text(s.getStudentName()), text(s.getStatus())));
                if (sensitive) {
                    row.add(money(due));
                }
                rows.add(row);
            }
        }
        return new Table(headers, rows, sensitive);
    }

    private Table paymentHistory(Filters f, Long schoolId, boolean sensitive) {
        List<String> headers = new ArrayList<>(List.of("Date", "Admission No", "Student", "Class", "Method"));
        if (sensitive) {
            headers.add("Amount");
        }
        headers.add("Note");
        List<List<String>> rows = new ArrayList<>();
        for (RecentPaymentDTO p : feeService.getRecentPayments(EVERYTHING, f.fromDate(), f.toDate(), schoolId)) {
            if (!matches(f.paymentMethod(), p.getPaymentMethod())) {
                continue;
            }
            List<String> row = new ArrayList<>(List.of(text(p.getPaymentDate()), text(p.getAdmissionNumber()),
                    text(p.getStudentName()), text(p.getClassName()), text(p.getPaymentMethod())));
            if (sensitive) {
                row.add(money(p.getAmountPaid()));
            }
            row.add(text(p.getNote()));
            rows.add(row);
        }
        return new Table(headers, rows, sensitive);
    }

    // ---- Academics ----

    private Table examinationResults(Filters f, Long schoolId) {
        List<List<String>> rows = new ArrayList<>();
        for (MarkDTO m : academicService.searchMarks(blankToNull(f.className()), blankToNull(f.section()),
                blankToNull(f.examName()), null, schoolId)) {
            rows.add(List.of(text(m.getExamName()), text(m.getClassName()), text(m.getSection()),
                    text(m.getAdmissionNumber()), text(m.getStudentName()), text(m.getSubjectName()),
                    number(m.getMarksObtained()), number(m.getMaxMarks()), text(m.getGrade())));
        }
        return new Table(List.of("Exam", "Class", "Section", "Admission No", "Student", "Subject", "Marks",
                "Max Marks", "Grade"), rows, false);
    }

    private Table boardResults(Filters f, Long schoolId) {
        List<List<String>> rows = new ArrayList<>();
        for (BoardResultDTO b : academicService.getAllBoardResults(schoolId)) {
            if (!matches(f.academicYear(), b.getAcademicYear())) {
                continue;
            }
            rows.add(List.of(text(b.getAcademicYear()), text(b.getBoard()), text(b.getStandard()),
                    text(b.getAdmissionNumber()), text(b.getStudentName()), number(b.getTotalMarks()),
                    text(b.getSchoolName())));
        }
        return new Table(List.of("Academic Year", "Board", "Standard", "Admission No", "Student", "Total Marks",
                "School"), rows, false);
    }

    // ---- Helpers ----

    private List<StudentDTO> students(Filters f, Long schoolId) {
        return studentService.searchStudents(null, blankToNull(f.className()), "All", blankToNull(f.section()),
                PageRequest.of(0, EVERYTHING, Sort.by("name").ascending()), schoolId).getContent();
    }

    private List<ClassBillingSummaryDTO> classSummaries(Filters f, Long schoolId) {
        return feeService.getClassBillingSummaries(schoolId).stream()
                .filter(c -> matches(f.className(), c.getClassName()))
                .toList();
    }

    /** Inclusive day list for the attendance reports: defaults to today, rejects reversed or over-long ranges. */
    private static List<LocalDate> attendanceDates(Filters f) {
        LocalDate from = f.fromDate() != null ? f.fromDate() : (f.toDate() != null ? f.toDate() : LocalDate.now());
        LocalDate to = f.toDate() != null ? f.toDate() : from;
        if (to.isBefore(from)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "toDate must not be before fromDate.");
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAX_ATTENDANCE_RANGE_DAYS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Attendance reports cover at most " + MAX_ATTENDANCE_RANGE_DAYS + " days.");
        }
        return from.datesUntil(to.plusDays(1)).toList();
    }

    /** Leave runs from start to end (end defaults to start); either bound of the filter may be open. */
    private static boolean overlaps(LocalDate start, LocalDate end, Filters f) {
        if (start == null) {
            return true;
        }
        LocalDate last = end != null ? end : start;
        if (f.fromDate() != null && last.isBefore(f.fromDate())) {
            return false;
        }
        return f.toDate() == null || !start.isAfter(f.toDate());
    }

    /** A blank filter matches everything; otherwise case-insensitive equality. */
    private static boolean matches(String filter, String value) {
        return !notBlank(filter) || (value != null && filter.trim().equalsIgnoreCase(value.trim()));
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String blankToNull(String s) {
        return notBlank(s) ? s.trim() : null;
    }

    private static String text(Object o) {
        return o == null ? "" : o.toString();
    }

    private static String activeLabel(StudentDTO s) {
        return Boolean.FALSE.equals(s.getIsActive()) ? "Inactive" : "Active";
    }

    private static String phone(StudentDTO s) {
        for (String candidate : new String[]{s.getContactNumber(), s.getFatherMobileNumber(),
                s.getMotherMobileNumber(), s.getGuardianMobileNumber(), s.getPhoneNumber()}) {
            if (notBlank(candidate)) {
                return candidate;
            }
        }
        return "";
    }

    private static String money(BigDecimal amount) {
        return (amount != null ? amount : BigDecimal.ZERO).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    private static String number(Double value) {
        return value == null ? "" : BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }
}
