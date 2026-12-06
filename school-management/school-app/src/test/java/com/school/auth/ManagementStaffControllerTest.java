package com.school.auth;

import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.ManagementPermissionRepository;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.common.enums.Role;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/management/staff (business-modules plan, Task 2). */
@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
class ManagementStaffControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;
    @Autowired ManagementPermissionRepository permissionRepository;

    private void loginAs(String email) {
        var auth = new UsernamePasswordAuthenticationToken(email, null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @BeforeEach
    void removeLeftoverRows() {
        List.of("mgmt-staff-a@example.com", "mgmt-staff-b@example.com", "mgmt-staff-norole@example.com",
                        "mgmt-staff-teacher-a@example.com", "mgmt-staff-teacher-b@example.com")
                .forEach(email -> userRepository.findByEmail(email).ifPresent(user -> {
                    permissionRepository.deleteAll(permissionRepository.findByUserId(user.getId()));
                    userRepository.delete(user);
                }));
        schoolRepository.findAll().stream()
                .filter(s -> Set.of("MgmtStaffSchoolA", "MgmtStaffSchoolB").contains(s.getName()))
                .forEach(schoolRepository::delete);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsOnlyCallingSchoolsStaff() throws Exception {
        School schoolA = schoolRepository.save(School.builder().name("MgmtStaffSchoolA").build());
        School schoolB = schoolRepository.save(School.builder().name("MgmtStaffSchoolB").build());
        userRepository.save(User.builder().name("Teacher A").email("mgmt-staff-teacher-a@example.com")
                .password("x").role(Role.TEACHER).status("ACTIVE").schoolId(schoolA.getId()).build());
        userRepository.save(User.builder().name("Teacher B").email("mgmt-staff-teacher-b@example.com")
                .password("x").role(Role.TEACHER).status("ACTIVE").schoolId(schoolB.getId()).build());

        User mgmtA = userRepository.save(User.builder().name("Mgmt Staff A").email("mgmt-staff-a@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(schoolA.getId()).build());
        permissionRepository.save(ManagementPermission.builder()
                .userId(mgmtA.getId()).permissionKey(ManagementPermission.MGMT_STAFF).allowed(true).build());
        User mgmtB = userRepository.save(User.builder().name("Mgmt Staff B").email("mgmt-staff-b@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(schoolB.getId()).build());
        permissionRepository.save(ManagementPermission.builder()
                .userId(mgmtB.getId()).permissionKey(ManagementPermission.MGMT_STAFF).allowed(true).build());

        loginAs(mgmtA.getEmail());
        mockMvc.perform(get("/api/management/staff"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].name").value("Teacher A"));

        loginAs(mgmtB.getEmail());
        mockMvc.perform(get("/api/management/staff"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].name").value("Teacher B"));
    }

    @Test
    void rejectsWhenPermissionNotGranted() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtStaffSchoolA").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Staff No Role").email("mgmt-staff-norole@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        loginAs(mgmt.getEmail());

        mockMvc.perform(get("/api/management/staff"))
                .andExpect(status().isForbidden());
    }
}
