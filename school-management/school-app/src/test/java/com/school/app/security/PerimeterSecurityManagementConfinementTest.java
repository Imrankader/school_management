package com.school.app.security;

import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.auth.security.JwtUtil;
import com.school.common.enums.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * I1 regression (final whole-branch review of the 2026-12-04 school-management-portal-foundation
 * plan): confirms the perimeter's catch-all confines a SCHOOL_MANAGEMENT account to
 * /api/management/**, through the real filter chain (JwtAuthFilter + PerimeterSecurityConfig) --
 * unlike ManagementPortalControllerTest, which disables the servlet filters to test the
 * controller's own guard.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PerimeterSecurityManagementConfinementTest {

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;
    @Autowired JwtUtil jwtUtil;

    @BeforeEach
    void removeLeftoverRows() {
        userRepository.findByEmail("perimeter-mgmt@example.com").ifPresent(userRepository::delete);
        schoolRepository.findAll().stream()
                .filter(s -> "PerimeterMgmtTestSchool".equals(s.getName()))
                .forEach(schoolRepository::delete);
    }

    @Test
    void aManagementAccountsTokenIsRejectedOnABusinessModuleEndpointButAcceptedOnManagementPaths() throws Exception {
        School school = schoolRepository.save(School.builder().name("PerimeterMgmtTestSchool").build());
        User mgmt = userRepository.save(User.builder()
                .name("Perimeter Mgmt").email("perimeter-mgmt@example.com").password("x")
                .role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        String token = jwtUtil.generateToken(
                mgmt.getEmail(), mgmt.getRole().name(), mgmt.getId(), null, null, null, mgmt.getSchoolId());

        mockMvc.perform(get("/api/students").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/management/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }
}
