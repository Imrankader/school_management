package com.school.auth;

import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.ManagementPermissionRepository;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.common.enums.Role;
import com.school.student.entity.Student;
import com.school.student.repository.StudentRepository;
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

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GET /api/management/me. Goes through MockMvc rather than calling the controller method
 * directly (Review Focus item 3 cares about the actual HTTP/JSON shape), but the servlet filter
 * chain is disabled (see class-level annotation) since there is no spring-security-test
 * dependency in this project to drive {@code SecurityContextHolderFilter}'s per-request context
 * reset the way a real client would. The real authorization under test here is
 * {@code ManagementAccessGuard.requireActiveManagementAccount()}, which the controller calls
 * first -- same as every other management-portal endpoint.
 */
@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
class ManagementPortalControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;
    @Autowired ManagementPermissionRepository permissionRepository;
    @Autowired StudentRepository studentRepository;

    private void loginAs(String email) {
        var auth = new UsernamePasswordAuthenticationToken(email, null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @BeforeEach
    void removeLeftoverRows() {
        List<String> emails = List.of("mgmt-me@example.com", "mgmt-me-teacher@example.com",
                "mgmt-dash@example.com", "mgmt-dash-granted@example.com");
        emails.forEach(email -> userRepository.findByEmail(email).ifPresent(user -> {
            permissionRepository.deleteAll(permissionRepository.findByUserId(user.getId()));
            userRepository.delete(user);
        }));
        studentRepository.findByAdmissionNumber("MGMT-DASH-STU-1").ifPresent(studentRepository::delete);
        schoolRepository.findAll().stream()
                .filter(s -> Set.of("MgmtMeTestSchool", "MgmtDashTestSchool").contains(s.getName()))
                .forEach(schoolRepository::delete);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void meReturnsAllPermissionKeysEvenWithNoneGranted() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtMeTestSchool").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Me").email("mgmt-me@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE")
                .schoolId(school.getId()).designation("Owner").build());
        loginAs(mgmt.getEmail());

        mockMvc.perform(get("/api/management/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Mgmt Me"))
                .andExpect(jsonPath("$.data.designation").value("Owner"))
                .andExpect(jsonPath("$.data.schoolId").value(school.getId()))
                .andExpect(jsonPath("$.data.schoolName").value("MgmtMeTestSchool"))
                .andExpect(jsonPath("$.data.permissions.length()").value(17))
                .andExpect(jsonPath("$.data.permissions.*", everyItemIsFalse()));
    }

    @Test
    void meRejectsNonManagementRole() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtMeTestSchool").build());
        User teacher = userRepository.save(User.builder().name("Mgmt Me Teacher").email("mgmt-me-teacher@example.com")
                .password("x").role(Role.TEACHER).status("ACTIVE").schoolId(school.getId()).build());
        loginAs(teacher.getEmail());

        mockMvc.perform(get("/api/management/me"))
                .andExpect(status().isForbidden());
    }

    @SuppressWarnings("unchecked")
    private static org.hamcrest.Matcher<Iterable<? extends Object>> everyItemIsFalse() {
        return org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is(false));
    }

    @Test
    void dashboardRejectsWithoutOverviewPermission() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtDashTestSchool").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Dash").email("mgmt-dash@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE")
                .schoolId(school.getId()).designation("Owner").build());
        loginAs(mgmt.getEmail());

        mockMvc.perform(get("/api/management/dashboard"))
                .andExpect(status().isForbidden());
    }

    @Test
    void dashboardOmitsFieldsForUngrantedModules() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtDashTestSchool").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Dash").email("mgmt-dash@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE")
                .schoolId(school.getId()).designation("Owner").build());
        permissionRepository.save(ManagementPermission.builder()
                .userId(mgmt.getId()).permissionKey(ManagementPermission.MGMT_OVERVIEW).allowed(true).build());
        loginAs(mgmt.getEmail());

        mockMvc.perform(get("/api/management/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalStudents").value(nullValue()))
                .andExpect(jsonPath("$.data.totalStaff").value(nullValue()))
                .andExpect(jsonPath("$.data.studentsOnLeaveToday").value(nullValue()))
                .andExpect(jsonPath("$.data.staffOnLeaveToday").value(nullValue()))
                .andExpect(jsonPath("$.data.upcomingExam").value(nullValue()))
                .andExpect(jsonPath("$.data.upcomingBirthdays").value(nullValue()));
    }

    @Test
    void dashboardPopulatesStudentCountWhenGranted() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtDashTestSchool").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Dash Granted").email("mgmt-dash-granted@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE")
                .schoolId(school.getId()).designation("Owner").build());
        permissionRepository.save(ManagementPermission.builder()
                .userId(mgmt.getId()).permissionKey(ManagementPermission.MGMT_OVERVIEW).allowed(true).build());
        permissionRepository.save(ManagementPermission.builder()
                .userId(mgmt.getId()).permissionKey(ManagementPermission.MGMT_STUDENTS).allowed(true).build());
        studentRepository.save(Student.builder()
                .admissionNumber("MGMT-DASH-STU-1").name("Mgmt Dash Student").className("Class 5")
                .dateOfBirth(LocalDate.of(2015, 6, 15)).isActive(true).schoolId(school.getId()).build());
        loginAs(mgmt.getEmail());

        mockMvc.perform(get("/api/management/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalStudents").value(1))
                .andExpect(jsonPath("$.data.totalStaff").value(nullValue()));
    }
}
