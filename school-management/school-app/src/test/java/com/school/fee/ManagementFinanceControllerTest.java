package com.school.fee;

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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/management/finance/summary and /payments (business-modules plan, Task 5). */
@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
class ManagementFinanceControllerTest {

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
        List.of("mgmt-finance@example.com", "mgmt-finance-norole@example.com")
                .forEach(email -> userRepository.findByEmail(email).ifPresent(user -> {
                    permissionRepository.deleteAll(permissionRepository.findByUserId(user.getId()));
                    userRepository.delete(user);
                }));
        schoolRepository.findAll().stream()
                .filter(s -> "MgmtFinanceSchool".equals(s.getName()))
                .forEach(schoolRepository::delete);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void bothEndpointsWorkUnderTheGrantedPermission() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtFinanceSchool").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Finance").email("mgmt-finance@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        permissionRepository.save(ManagementPermission.builder()
                .userId(mgmt.getId()).permissionKey(ManagementPermission.MGMT_FINANCE).allowed(true).build());
        loginAs(mgmt.getEmail());

        mockMvc.perform(get("/api/management/finance/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());

        mockMvc.perform(get("/api/management/finance/payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    void rejectsBothEndpointsWhenPermissionNotGranted() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtFinanceSchool").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Finance No Role").email("mgmt-finance-norole@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        loginAs(mgmt.getEmail());

        mockMvc.perform(get("/api/management/finance/summary"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/management/finance/payments"))
                .andExpect(status().isForbidden());
    }
}
