package com.school.app.business;

import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.auth.security.JwtUtil;
import com.school.common.enums.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The BUSINESS_OWNER role is confined to /api/business/**, nobody else may enter that path, and a school
 * Admin can no longer create privileged accounts through /api/auth/register. Runs through the real filter chain.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BusinessPerimeterTest {

    private static final String SCHOOL_NAME = "BusinessPerimeterTestSchool";
    private static final List<String> EMAILS = List.of(
            "bp-owner@example.com", "bp-super@example.com", "bp-admin@example.com", "bp-teacher@example.com",
            "bp-parent@example.com", "bp-mgmt@example.com", "bo-escalate@example.com",
            "bp-new-teacher@example.com", "bp-saved-owner@example.com");

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;
    @Autowired JwtUtil jwtUtil;

    private Long schoolId;

    @BeforeEach
    void setUp() {
        clean();
        schoolId = schoolRepository.save(School.builder().name(SCHOOL_NAME).build()).getId();
    }

    @AfterEach
    void clean() {
        EMAILS.forEach(e -> userRepository.findByEmail(e).ifPresent(userRepository::delete));
        schoolRepository.findAll().stream().filter(s -> SCHOOL_NAME.equals(s.getName()))
                .forEach(schoolRepository::delete);
    }

    private String bearer(String email, Role role, Long school) {
        User u = userRepository.save(User.builder().name("BP " + role).email(email).password("x")
                .role(role).status("ACTIVE").schoolId(school).build());
        return "Bearer " + jwtUtil.generateToken(u.getEmail(), role.name(), u.getId(), null, null, null, school);
    }

    @Test
    void ownerIsRefusedOnEveryOtherApi() throws Exception {
        String owner = bearer("bp-owner@example.com", Role.BUSINESS_OWNER, null);
        for (String path : List.of("/api/students", "/api/fees", "/api/attendance", "/api/academic/classes",
                "/api/notifications/my", "/api/management/me", "/api/auth/schools", "/api/auth/staff",
                "/api/auth/feature-toggles", "/api/auth/owner-accounts")) {
            mockMvc.perform(get(path).header("Authorization", owner))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void otherRolesAreRefusedOnBusinessApi() throws Exception {
        String[] tokens = {
                bearer("bp-super@example.com", Role.SUPER_ADMIN, null),
                bearer("bp-admin@example.com", Role.ADMIN, schoolId),
                bearer("bp-teacher@example.com", Role.TEACHER, schoolId),
                bearer("bp-parent@example.com", Role.PARENT, schoolId),
                bearer("bp-mgmt@example.com", Role.SCHOOL_MANAGEMENT, schoolId)};
        for (String token : tokens) {
            mockMvc.perform(get("/api/business/me").header("Authorization", token))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void businessApiWithoutTokenIs401() throws Exception {
        mockMvc.perform(get("/api/business/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void adminCannotRegisterPrivilegedRoles() throws Exception {
        String admin = bearer("bp-admin@example.com", Role.ADMIN, schoolId);
        for (Role role : List.of(Role.SUPER_ADMIN, Role.SCHOOL_MANAGEMENT, Role.BUSINESS_OWNER)) {
            mockMvc.perform(post("/api/auth/register").header("Authorization", admin)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Esc\",\"email\":\"bo-escalate@example.com\","
                                    + "\"password\":\"password123\",\"role\":\"" + role + "\"}"))
                    .andExpect(status().isBadRequest());
            assertThat(userRepository.findByEmail("bo-escalate@example.com")).isEmpty();
        }
    }

    @Test
    void adminCanStillRegisterATeacher() throws Exception {
        String admin = bearer("bp-admin@example.com", Role.ADMIN, schoolId);
        mockMvc.perform(post("/api/auth/register").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"New Teacher\",\"email\":\"bp-new-teacher@example.com\","
                                + "\"password\":\"password123\",\"role\":\"TEACHER\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void ownerRowCanBeSaved() {
        User saved = userRepository.save(User.builder().name("Saved Owner").email("bp-saved-owner@example.com")
                .password("x").role(Role.BUSINESS_OWNER).status("ACTIVE").build());
        assertThat(userRepository.findById(saved.getId())).get()
                .extracting(User::getRole).isEqualTo(Role.BUSINESS_OWNER);
    }
}
