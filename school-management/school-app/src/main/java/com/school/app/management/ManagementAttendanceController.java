package com.school.app.management;

import com.school.attendance.dto.AttendanceDTO;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

    public ManagementAttendanceController(ManagementAccessGuard guard, AttendanceService attendanceService) {
        this.guard = guard;
        this.attendanceService = attendanceService;
    }

    /** Same shape as the existing Admin attendance-by-date endpoint. */
    @GetMapping("/attendance")
    public ResponseEntity<ApiResponse<Map<String, Object>>> attendance(
            @RequestParam("date") LocalDate date,
            @RequestParam("personType") PersonType personType) {
        guard.requirePermission(ManagementPermission.MGMT_ATTENDANCE);
        User user = guard.requireActiveManagementAccount();

        List<AttendanceDTO> records = attendanceService.getAttendanceByDateAndType(date, personType, user.getSchoolId());
        long present = records.stream().filter(a -> a.getStatus() == AttendanceStatus.PRESENT).count();
        long absent = records.stream().filter(a -> a.getStatus() == AttendanceStatus.ABSENT).count();

        Map<String, Object> body = new HashMap<>();
        body.put("present", present);
        body.put("absent", absent);
        body.put("records", records);
        return ResponseEntity.ok(ApiResponse.success(body));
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
