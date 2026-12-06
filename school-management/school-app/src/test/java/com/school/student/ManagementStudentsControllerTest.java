package com.school.student;

import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.AuditLogRepository;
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

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/management/students (business-modules plan, Task 1). Same MockMvc-with-filters-off
 *  pattern as ManagementPortalControllerTest: the real authorization under test is
 *  ManagementAccessGuard.requirePermission(MGMT_STUDENTS), which the controller calls first. */
@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
class ManagementStudentsControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;
    @Autowired ManagementPermissionRepository permissionRepository;
    @Autowired StudentRepository studentRepository;
    @Autowired AuditLogRepository auditLogRepository;

    private void loginAs(String email) {
        var auth = new UsernamePasswordAuthenticationToken(email, null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @BeforeEach
    void removeLeftoverRows() {
        List.of("mgmt-students-a@example.com", "mgmt-students-norole@example.com",
                        "mgmt-students-nosens@example.com", "mgmt-students-sens@example.com")
                .forEach(email -> userRepository.findByEmail(email).ifPresent(user -> {
                    permissionRepository.deleteAll(permissionRepository.findByUserId(user.getId()));
                    userRepository.delete(user);
                }));
        List.of("MGMT-STU-A-1", "MGMT-STU-B-1")
                .forEach(admissionNumber -> studentRepository.findByAdmissionNumber(admissionNumber)
                        .ifPresent(studentRepository::delete));
        schoolRepository.findAll().stream()
                .filter(s -> Set.of("MgmtStudentsSchoolA", "MgmtStudentsSchoolB").contains(s.getName()))
                .forEach(schoolRepository::delete);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsOnlyCallingSchoolsStudents() throws Exception {
        School schoolA = schoolRepository.save(School.builder().name("MgmtStudentsSchoolA").build());
        School schoolB = schoolRepository.save(School.builder().name("MgmtStudentsSchoolB").build());
        studentRepository.save(Student.builder()
                .admissionNumber("MGMT-STU-A-1").name("Student A").className("Class 5")
                .isActive(true).schoolId(schoolA.getId()).build());
        studentRepository.save(Student.builder()
                .admissionNumber("MGMT-STU-B-1").name("Student B").className("Class 5")
                .isActive(true).schoolId(schoolB.getId()).build());

        User mgmt = userRepository.save(User.builder().name("Mgmt Students").email("mgmt-students-a@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(schoolA.getId()).build());
        permissionRepository.save(ManagementPermission.builder()
                .userId(mgmt.getId()).permissionKey(ManagementPermission.MGMT_STUDENTS).allowed(true).build());
        loginAs(mgmt.getEmail());

        // schoolId in the query string must be ignored -- the endpoint takes it from the token only.
        mockMvc.perform(get("/api/management/students").param("schoolId", String.valueOf(schoolB.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.data.length()").value(1))
                .andExpect(jsonPath("$.data.data[0].admissionNumber").value("MGMT-STU-A-1"));
    }

    private User seedStudentWithContactDetailsAndManager(String managerEmail, boolean grantSensitive) {
        School school = schoolRepository.save(School.builder().name("MgmtStudentsSchoolA").build());
        studentRepository.save(Student.builder()
                .admissionNumber("MGMT-STU-A-1").name("Student A").className("Class 5")
                .contactNumber("9876543210").fatherMobileNumber("9111111111").address("12 Test Street")
                .isActive(true).schoolId(school.getId()).build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Students").email(managerEmail)
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        permissionRepository.save(ManagementPermission.builder()
                .userId(mgmt.getId()).permissionKey(ManagementPermission.MGMT_STUDENTS).allowed(true).build());
        if (grantSensitive) {
            permissionRepository.save(ManagementPermission.builder()
                    .userId(mgmt.getId()).permissionKey(ManagementPermission.SENSITIVE_DATA).allowed(true).build());
        }
        loginAs(managerEmail);
        return mgmt;
    }

    private long sensitiveViewRowsBy(String actorEmail) {
        return auditLogRepository.findAll().stream()
                .filter(e -> "MANAGEMENT_SENSITIVE_DATA_VIEWED".equals(e.getAction()) && actorEmail.equals(e.getActorEmail()))
                .count();
    }

    @Test
    void contactDetailsAreAbsentWithoutSensitiveData() throws Exception {
        User mgmt = seedStudentWithContactDetailsAndManager("mgmt-students-nosens@example.com", false);

        mockMvc.perform(get("/api/management/students"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.data[0].name").value("Student A"))
                .andExpect(jsonPath("$.data.data[0].contactNumber").doesNotExist())
                .andExpect(jsonPath("$.data.data[0].fatherMobileNumber").doesNotExist())
                .andExpect(jsonPath("$.data.data[0].address").doesNotExist());
        assertThat(sensitiveViewRowsBy(mgmt.getEmail())).isZero();
    }

    @Test
    void contactDetailsShowAndTheViewIsAuditedWithSensitiveData() throws Exception {
        User mgmt = seedStudentWithContactDetailsAndManager("mgmt-students-sens@example.com", true);
        long before = sensitiveViewRowsBy(mgmt.getEmail());

        mockMvc.perform(get("/api/management/students"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.data[0].contactNumber").value("9876543210"))
                .andExpect(jsonPath("$.data.data[0].address").value("12 Test Street"));
        assertThat(sensitiveViewRowsBy(mgmt.getEmail())).isEqualTo(before + 1);
    }

    @Test
    void rejectsWhenPermissionNotGranted() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtStudentsSchoolA").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Students No Role").email("mgmt-students-norole@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        loginAs(mgmt.getEmail());

        mockMvc.perform(get("/api/management/students"))
                .andExpect(status().isForbidden());
    }
}
