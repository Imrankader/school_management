package com.school.attendance;

import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.ManagementPermissionRepository;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.attendance.dto.AttendanceDTO;
import com.school.attendance.entity.TeacherLeaveRequest;
import com.school.attendance.repository.TeacherLeaveRequestRepository;
import com.school.attendance.service.AttendanceService;
import com.school.common.enums.AttendanceStatus;
import com.school.common.enums.PersonType;
import com.school.common.enums.Role;
import com.school.student.dto.StudentDTO;
import com.school.student.service.StudentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/management/attendance and GET /api/management/leave (business-modules plan, Task 3):
 *  both gated by the single MGMT_ATTENDANCE key (Review Focus item 4). */
@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
class ManagementAttendanceControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;
    @Autowired ManagementPermissionRepository permissionRepository;
    @Autowired StudentService studentService;
    @Autowired AttendanceService attendanceService;
    @Autowired TeacherLeaveRequestRepository teacherLeaveRepository;

    private void loginAs(String email) {
        var auth = new UsernamePasswordAuthenticationToken(email, null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @BeforeEach
    void removeLeftoverRows() {
        List.of("mgmt-attendance@example.com", "mgmt-attendance-norole@example.com")
                .forEach(email -> userRepository.findByEmail(email).ifPresent(user -> {
                    permissionRepository.deleteAll(permissionRepository.findByUserId(user.getId()));
                    userRepository.delete(user);
                }));
        schoolRepository.findAll().stream()
                .filter(s -> "MgmtAttendanceSchool".equals(s.getName()))
                .forEach(schoolRepository::delete);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void attendanceAndLeaveBothWorkUnderTheSinglePermission() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtAttendanceSchool").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Attendance").email("mgmt-attendance@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        permissionRepository.save(ManagementPermission.builder()
                .userId(mgmt.getId()).permissionKey(ManagementPermission.MGMT_ATTENDANCE).allowed(true).build());
        loginAs(mgmt.getEmail());

        mockMvc.perform(get("/api/management/attendance")
                        .param("date", LocalDate.now().toString())
                        .param("personType", "STUDENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records").isArray());

        mockMvc.perform(get("/api/management/leave"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.studentLeave").isArray())
                .andExpect(jsonPath("$.data.staffLeave").isArray());
    }

    @Test
    void rejectsBothEndpointsWhenPermissionNotGranted() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtAttendanceSchool").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Attendance No Role").email("mgmt-attendance-norole@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        loginAs(mgmt.getEmail());

        mockMvc.perform(get("/api/management/attendance")
                        .param("date", LocalDate.now().toString())
                        .param("personType", "STUDENT"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/management/leave"))
                .andExpect(status().isForbidden());
    }

    @Test
    void allPersonTypesListsAbsentStudentsWithTheirNames() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtAttendanceSchool").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Attendance").email("mgmt-attendance@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        permissionRepository.save(ManagementPermission.builder()
                .userId(mgmt.getId()).permissionKey(ManagementPermission.MGMT_ATTENDANCE).allowed(true).build());
        loginAs(mgmt.getEmail());

        StudentDTO absentKid = studentService.createStudent(StudentDTO.builder()
                .admissionNumber("MGMT-ABS-1").name("Absent Kid").className("Class 3").section("B")
                .fatherName("Synthetic Father").build(), school.getId());
        StudentDTO presentKid = studentService.createStudent(StudentDTO.builder()
                .admissionNumber("MGMT-ABS-2").name("Present Kid").className("Class 3").section("B")
                .fatherName("Synthetic Father Two").build(), school.getId());
        LocalDate day = LocalDate.of(2001, 1, 15);
        attendanceService.markAttendance(AttendanceDTO.builder().personType(PersonType.STUDENT)
                .personId(absentKid.getId()).date(day).status(AttendanceStatus.ABSENT).build(), school.getId());
        attendanceService.markAttendance(AttendanceDTO.builder().personType(PersonType.STUDENT)
                .personId(presentKid.getId()).date(day).status(AttendanceStatus.PRESENT).build(), school.getId());

        try {
            mockMvc.perform(get("/api/management/attendance").param("date", day.toString()).param("personType", "ALL"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.absentees.length()").value(1))
                    .andExpect(jsonPath("$.data.absentees[0].name").value("Absent Kid"))
                    .andExpect(jsonPath("$.data.absentees[0].className").value("Class 3"))
                    .andExpect(jsonPath("$.data.absentees[0].section").value("B"));

            mockMvc.perform(get("/api/management/attendance").param("date", day.toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.absentees.length()").value(1));
        } finally {
            studentService.deleteStudent(absentKid.getId(), school.getId());
            studentService.deleteStudent(presentKid.getId(), school.getId());
        }
    }

    /** A teacher leave saved without an end date is a single day, not leave forever. */
    @Test
    void teacherLeaveWithoutEndDateCountsOnlyOnItsStartDate() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtAttendanceSchool").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Attendance").email("mgmt-attendance@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        permissionRepository.save(ManagementPermission.builder()
                .userId(mgmt.getId()).permissionKey(ManagementPermission.MGMT_ATTENDANCE).allowed(true).build());
        loginAs(mgmt.getEmail());

        LocalDate day = LocalDate.of(2001, 2, 15);
        TeacherLeaveRequest request = new TeacherLeaveRequest();
        request.setLeaveDate(day);
        request.setReason("Synthetic");
        TeacherLeaveRequest saved = attendanceService.submitTeacherLeave(987654L, "Synthetic Teacher",
                "Class 3", "B", request, school.getId());

        try {
            mockMvc.perform(get("/api/management/attendance").param("date", day.toString()).param("personType", "TEACHER"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.absentees.length()").value(1));
            mockMvc.perform(get("/api/management/attendance").param("date", day.plusDays(1).toString()).param("personType", "TEACHER"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.absentees.length()").value(0));
        } finally {
            teacherLeaveRepository.deleteById(saved.getId());
        }
    }
}
