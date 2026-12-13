package com.school.app.management;

import com.school.attendance.dto.AttendanceDTO;
import com.school.auth.dto.UserSummaryDTO;
import com.school.auth.service.UserService;
import com.school.student.dto.StudentDTO;
import com.school.student.service.StudentService;
import com.school.attendance.dto.LeaveRecordDTO;
import com.school.attendance.entity.TeacherLeaveRequest;
import com.school.attendance.service.AttendanceService;
import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.User;
import com.school.auth.security.ManagementAccessGuard;
import com.school.common.dto.ApiResponse;
import com.school.common.enums.AttendanceStatus;
import com.school.common.enums.PersonType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Read-only Attendance page for the School Management Portal (business-modules plan, Task 3):
 * daily attendance plus student/staff leave records, both under ManagementPermission.MGMT_ATTENDANCE
 * (Review Focus item 4 -- one permission key, two endpoints, not a second key for leave).
 */
@RestController
@RequestMapping("/api/management")
public class ManagementAttendanceController {

    private final ManagementAccessGuard guard;
    private final AttendanceService attendanceService;
    private final StudentService studentService;
    private final UserService userService;

    public ManagementAttendanceController(ManagementAccessGuard guard, AttendanceService attendanceService,
                                          StudentService studentService, UserService userService) {
        this.guard = guard;
        this.attendanceService = attendanceService;
        this.studentService = studentService;
        this.userService = userService;
    }

    /**
     * Attendance for one date. personType = STUDENT, TEACHER, or ALL / blank (students + teachers).
     * {@code absentees} lists the people marked ABSENT that day with their names, so the page can show
     * who was absent instead of bare person ids. present/absent/records are kept for older callers.
     */
    @GetMapping("/attendance")
    public ResponseEntity<ApiResponse<Map<String, Object>>> attendance(
            @RequestParam("date") LocalDate date,
            @RequestParam(value = "personType", required = false) String personType) {
        guard.requirePermission(ManagementPermission.MGMT_ATTENDANCE);
        User user = guard.requireActiveManagementAccount();
        Long schoolId = user.getSchoolId();

        List<PersonType> types = (personType == null || personType.isBlank() || "ALL".equalsIgnoreCase(personType))
                ? List.of(PersonType.STUDENT, PersonType.TEACHER)
                : List.of(PersonType.valueOf(personType.trim().toUpperCase()));

        List<AttendanceDTO> records = new ArrayList<>();
        for (PersonType type : types) {
            records.addAll(attendanceService.getAttendanceByDateAndType(date, type, schoolId));
        }
        long present = records.stream().filter(a -> a.getStatus() == AttendanceStatus.PRESENT).count();
        long absent = records.stream().filter(a -> a.getStatus() == AttendanceStatus.ABSENT).count();

        Map<Long, UserSummaryDTO> staff = types.contains(PersonType.TEACHER)
                ? userService.getStaffUsers().stream()
                        .collect(Collectors.toMap(UserSummaryDTO::getId, Function.identity(), (a, b) -> a))
                : Map.of();
        List<Map<String, Object>> absentees = new ArrayList<>();
        for (AttendanceDTO a : records) {
            if (a.getStatus() != AttendanceStatus.ABSENT) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("personType", a.getPersonType());
            row.put("personId", a.getPersonId());
            if (a.getPersonType() == PersonType.STUDENT) {
                StudentDTO s = findStudent(a.getPersonId(), schoolId);
                row.put("name", s != null ? s.getName() : "Student #" + a.getPersonId());
                row.put("admissionNumber", s != null ? s.getAdmissionNumber() : null);
                row.put("className", s != null ? s.getClassName() : null);
                row.put("section", s != null ? s.getSection() : null);
            } else {
                UserSummaryDTO u = staff.get(a.getPersonId());
                row.put("name", u != null ? u.getName() : "Staff #" + a.getPersonId());
                row.put("role", u != null ? u.getRole() : null);
                row.put("className", u != null ? u.getAssignedClass() : null);
                row.put("section", u != null ? u.getAssignedSection() : null);
            }
            absentees.add(row);
        }

        // People on recorded leave that day count as absent too, even if no ABSENT mark was saved.
        java.util.Set<String> listed = new java.util.HashSet<>();
        absentees.forEach(r -> listed.add(r.get("personType") + ":" + r.get("personId")));
        if (types.contains(PersonType.STUDENT)) {
            for (LeaveRecordDTO l : attendanceService.getAllLeaveRecordsEnriched(schoolId)) {
                LocalDate from = l.getStartDate() != null ? l.getStartDate() : l.getLeaveDate();
                LocalDate to = l.getEndDate() != null ? l.getEndDate() : from;
                if (from == null || date.isBefore(from) || date.isAfter(to)) continue;
                if (!listed.add(PersonType.STUDENT + ":" + l.getStudentId())) continue;
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("personType", PersonType.STUDENT);
                row.put("personId", l.getStudentId());
                row.put("name", l.getStudentName());
                row.put("admissionNumber", l.getAdmissionNumber());
                row.put("className", l.getClassName());
                row.put("section", l.getSection());
                row.put("reason", l.getReason());
                row.put("onLeave", true);
                absentees.add(row);
            }
        }
        if (types.contains(PersonType.TEACHER)) {
            for (TeacherLeaveRequest l : attendanceService.getAllTeacherLeave(schoolId)) {
                LocalDate from = l.getStartDate();
                LocalDate to = l.getEndDate() != null ? l.getEndDate() : from; // no end date = one day
                if (from == null || date.isBefore(from) || date.isAfter(to)) continue;
                if (!listed.add(PersonType.TEACHER + ":" + l.getTeacherId())) continue;
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("personType", PersonType.TEACHER);
                row.put("personId", l.getTeacherId());
                row.put("name", l.getTeacherName());
                row.put("className", l.getAssignedClass());
                row.put("section", l.getAssignedSection());
                row.put("reason", l.getReason());
                row.put("onLeave", true);
                absentees.add(row);
            }
        }

        Map<String, Object> body = new HashMap<>();
        body.put("present", present);
        body.put("absent", absent);
        body.put("records", records);
        body.put("absentees", absentees);
        return ResponseEntity.ok(ApiResponse.success(body));
    }

    private StudentDTO findStudent(Long id, Long schoolId) {
        try {
            return studentService.getStudentById(id, schoolId);
        } catch (RuntimeException e) {
            return null;
        }
    }

    @GetMapping("/leave")
    public ResponseEntity<ApiResponse<Map<String, Object>>> leave() {
        guard.requirePermission(ManagementPermission.MGMT_ATTENDANCE);
        User user = guard.requireActiveManagementAccount();

        List<LeaveRecordDTO> studentLeave = attendanceService.getAllLeaveRecordsEnriched(user.getSchoolId());
        List<TeacherLeaveRequest> staffLeave = attendanceService.getAllTeacherLeave(user.getSchoolId());

        Map<String, Object> body = new HashMap<>();
        body.put("studentLeave", studentLeave);
        body.put("staffLeave", staffLeave);
        return ResponseEntity.ok(ApiResponse.success(body));
    }
}
