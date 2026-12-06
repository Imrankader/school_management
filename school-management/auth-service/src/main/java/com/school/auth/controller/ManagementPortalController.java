package com.school.auth.controller;

import com.school.auth.dto.BirthdayDTO;
import com.school.auth.dto.ManagementDashboardDTO;
import com.school.auth.dto.ManagementPermissionDTO;
import com.school.auth.dto.ManagementProfileDTO;
import com.school.auth.dto.UserSummaryDTO;
import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.ManagementPermissionRepository;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.security.ManagementAccessGuard;
import com.school.auth.service.ManagementAccountService;
import com.school.auth.service.UserService;
import com.school.common.dto.ApiResponse;
import com.school.common.module.AcademicModuleApi;
import com.school.common.module.AttendanceModuleApi;
import com.school.common.module.StudentModuleApi;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The School Management Portal's own API (as opposed to {@code ManagementAccountController},
 * which is the Super Admin's API for administering these accounts). Every endpoint here is a
 * logged-in SCHOOL_MANAGEMENT account acting on its own account/school, so each method starts
 * by calling {@link ManagementAccessGuard#requireActiveManagementAccount()}, which both enforces
 * the role/status check and returns the {@code User} -- no separate lookup needed.
 */
@RestController
@RequestMapping("/api/management")
@RequiredArgsConstructor
public class ManagementPortalController {

    private final ManagementAccessGuard guard;
    private final SchoolRepository schoolRepository;
    private final ManagementAccountService managementAccountService;
    private final ManagementPermissionRepository permissionRepository;
    private final StudentModuleApi studentModuleApi;
    private final AttendanceModuleApi attendanceModuleApi;
    private final AcademicModuleApi academicModuleApi;
    private final UserService userService;

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<ManagementProfileDTO>> me() {
        User user = guard.requireActiveManagementAccount();

        String schoolName = schoolRepository.findById(user.getSchoolId())
                .map(School::getName)
                .orElse(null);

        Map<String, Boolean> permissions = managementAccountService.getPermissions(user.getId()).stream()
                .collect(Collectors.toMap(ManagementPermissionDTO::getPermissionKey, ManagementPermissionDTO::isAllowed));

        ManagementProfileDTO profile = ManagementProfileDTO.builder()
                .name(user.getName())
                .designation(user.getDesignation())
                .schoolId(user.getSchoolId())
                .schoolName(schoolName)
                .permissions(permissions)
                .build();

        return ResponseEntity.ok(ApiResponse.success(profile));
    }

    @GetMapping("/dashboard")
    public ResponseEntity<ApiResponse<ManagementDashboardDTO>> dashboard() {
        guard.requirePermission(ManagementPermission.MGMT_OVERVIEW);
        User user = guard.requireActiveManagementAccount();
        Long schoolId = user.getSchoolId();
        LocalDate today = LocalDate.now();

        boolean mgmtStudents = hasPermission(user.getId(), ManagementPermission.MGMT_STUDENTS);
        boolean mgmtStaff = hasPermission(user.getId(), ManagementPermission.MGMT_STAFF);
        boolean mgmtAttendance = hasPermission(user.getId(), ManagementPermission.MGMT_ATTENDANCE);
        boolean mgmtExaminations = hasPermission(user.getId(), ManagementPermission.MGMT_EXAMINATIONS);

        // Shared within this request: the active-student list backs both totalStudents and the
        // student half of upcomingBirthdays, so it is fetched at most once.
        List<Map<String, Object>> activeStudents = null;
        Integer totalStudents = null;
        if (mgmtStudents) {
            activeStudents = studentModuleApi.allStudents(schoolId).stream()
                    .filter(m -> Boolean.TRUE.equals(m.get("isActive")))
                    .toList();
            totalStudents = activeStudents.size();
        }

        // Shared within this request: the staff list backs both totalStaff and the staff half of
        // upcomingBirthdays.
        List<UserSummaryDTO> staffUsers = null;
        Integer totalStaff = null;
        if (mgmtStaff) {
            staffUsers = userService.getStaffUsers();
            totalStaff = staffUsers.size();
        }

        Integer studentsOnLeaveToday = null;
        Integer staffOnLeaveToday = null;
        if (mgmtAttendance) {
            studentsOnLeaveToday = (int) attendanceModuleApi.allLeaveRecords(schoolId).stream()
                    .filter(record -> isOnLeaveToday(record, today))
                    .count();
            staffOnLeaveToday = (int) attendanceModuleApi.allTeacherLeave(schoolId).stream()
                    .filter(record -> isOnLeaveToday(record, today))
                    .count();
        }

        Map<String, Object> upcomingExam = null;
        if (mgmtExaminations) {
            upcomingExam = academicModuleApi.allExams(schoolId).stream()
                    .filter(exam -> exam.get("examDate") != null
                            && !LocalDate.parse(exam.get("examDate").toString()).isBefore(today))
                    .min(Comparator.comparing(exam -> LocalDate.parse(exam.get("examDate").toString())))
                    .orElse(null);
        }

        List<BirthdayDTO> upcomingBirthdays = null;
        if (mgmtStudents || mgmtStaff) {
            List<BirthdayDTO> combined = new ArrayList<>();
            if (mgmtStudents) {
                for (Map<String, Object> student : activeStudents) {
                    LocalDate dob = student.get("dateOfBirth") == null
                            ? null : LocalDate.parse(student.get("dateOfBirth").toString());
                    Integer daysUntil = daysUntilNextBirthday(dob);
                    if (daysUntil != null && daysUntil <= 1) {
                        combined.add(BirthdayDTO.builder()
                                .name((String) student.get("name"))
                                .kind("STUDENT")
                                .daysUntil(daysUntil)
                                .build());
                    }
                }
            }
            if (mgmtStaff) {
                for (UserSummaryDTO staff : staffUsers) {
                    Integer daysUntil = daysUntilNextBirthday(staff.getDateOfBirth());
                    if (daysUntil != null && daysUntil <= 1) {
                        combined.add(BirthdayDTO.builder()
                                .name(staff.getName())
                                .kind(staff.getRole())
                                .daysUntil(daysUntil)
                                .build());
                    }
                }
            }
            combined.sort(Comparator.comparing(BirthdayDTO::getDaysUntil).thenComparing(BirthdayDTO::getName));
            upcomingBirthdays = combined;
        }

        ManagementDashboardDTO dashboard = ManagementDashboardDTO.builder()
                .totalStudents(totalStudents)
                .totalStaff(totalStaff)
                .studentsOnLeaveToday(studentsOnLeaveToday)
                .staffOnLeaveToday(staffOnLeaveToday)
                .upcomingExam(upcomingExam)
                .upcomingBirthdays(upcomingBirthdays)
                .build();

        return ResponseEntity.ok(ApiResponse.success(dashboard));
    }

    private boolean hasPermission(Long userId, String permissionKey) {
        return permissionRepository.findByUserIdAndPermissionKey(userId, permissionKey)
                .map(ManagementPermission::isAllowed)
                .orElse(false);
    }

    /** Today falls within [startDate, endDate] inclusive; endDate missing (teacher leave with no
     *  end date) falls back to startDate, i.e. a single-day leave. */
    private static boolean isOnLeaveToday(Map<String, Object> record, LocalDate today) {
        Object startValue = record.get("startDate");
        if (startValue == null) {
            return false;
        }
        LocalDate start = LocalDate.parse(startValue.toString());
        Object endValue = record.get("endDate");
        LocalDate end = endValue == null ? start : LocalDate.parse(endValue.toString());
        return !today.isBefore(start) && !today.isAfter(end);
    }

    /** Ported from AdminDashboard.jsx's daysUntilNextBirthday: days until this person's next
     *  birthday (0 = today), or null if there is no date of birth on record. */
    private static Integer daysUntilNextBirthday(LocalDate dob) {
        if (dob == null) {
            return null;
        }
        LocalDate today = LocalDate.now();
        LocalDate next = nextOccurrence(dob, today.getYear());
        if (next.isBefore(today)) {
            next = nextOccurrence(dob, today.getYear() + 1);
        }
        return (int) ChronoUnit.DAYS.between(today, next);
    }

    private static LocalDate nextOccurrence(LocalDate dob, int year) {
        // LocalDate.of(year, 2, 29) throws outside leap years, unlike JS's silently-rolling Date —
        // clamp to Feb 28 there rather than crash.
        try {
            return LocalDate.of(year, dob.getMonthValue(), dob.getDayOfMonth());
        } catch (DateTimeException e) {
            return LocalDate.of(year, 2, 28);
        }
    }
}
