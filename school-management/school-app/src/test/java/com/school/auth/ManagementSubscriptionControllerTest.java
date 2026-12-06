package com.school.auth;

import com.school.app.management.ManagementSubscriptionController;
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

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** GET /api/management/subscription (business-modules plan, Task 9). */
@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
class ManagementSubscriptionControllerTest {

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
        List.of("mgmt-subscription@example.com", "mgmt-subscription-norole@example.com")
                .forEach(email -> userRepository.findByEmail(email).ifPresent(user -> {
                    permissionRepository.deleteAll(permissionRepository.findByUserId(user.getId()));
                    userRepository.delete(user);
                }));
        schoolRepository.findAll().stream()
                .filter(s -> "MgmtSubscriptionSchool".equals(s.getName()))
                .forEach(schoolRepository::delete);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void worksUnderTheGrantedPermission() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtSubscriptionSchool").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Subscription").email("mgmt-subscription@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        permissionRepository.save(ManagementPermission.builder()
                .userId(mgmt.getId()).permissionKey(ManagementPermission.MGMT_SUBSCRIPTION).allowed(true).build());
        loginAs(mgmt.getEmail());

        mockMvc.perform(get("/api/management/subscription"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(school.getId()));
    }

    @Test
    void rejectsWhenPermissionNotGranted() throws Exception {
        School school = schoolRepository.save(School.builder().name("MgmtSubscriptionSchool").build());
        User mgmt = userRepository.save(User.builder().name("Mgmt Subscription No Role").email("mgmt-subscription-norole@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        loginAs(mgmt.getEmail());

        mockMvc.perform(get("/api/management/subscription"))
                .andExpect(status().isForbidden());
    }

    /** Review Focus item 5: this controller must never expose a write path to updateSubscription,
     *  even though SchoolService (which owns getOwnSchool) also owns that write method two
     *  methods away. Reflection keeps this true permanently, not just incidentally. */
    @Test
    void controllerExposesNoWriteMethod() {
        Set<String> writeAnnotations = Set.of(
                "org.springframework.web.bind.annotation.PostMapping",
                "org.springframework.web.bind.annotation.PutMapping",
                "org.springframework.web.bind.annotation.PatchMapping",
                "org.springframework.web.bind.annotation.DeleteMapping");
        for (Method method : ManagementSubscriptionController.class.getDeclaredMethods()) {
            for (Annotation annotation : method.getAnnotations()) {
                assertThat(writeAnnotations).doesNotContain(annotation.annotationType().getName());
            }
        }
    }
}
