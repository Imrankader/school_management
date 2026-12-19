package com.school.auth.security;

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
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class ManagementAccessGuardTest {
    @Autowired ManagementAccessGuard guard;
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;
    @Autowired ManagementPermissionRepository permissionRepository;

    private void loginAs(String email) {
        var auth = new UsernamePasswordAuthenticationToken(email, null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @BeforeEach
    void removeLeftoverRows() {
        List<String> emails = List.of("guard-teacher@example.com", "guard-suspended@example.com",
                "guard-nogrant@example.com", "guard-grant@example.com");
        emails.forEach(email -> userRepository.findByEmail(email).ifPresent(user -> {
            permissionRepository.deleteAll(permissionRepository.findByUserId(user.getId()));
            userRepository.delete(user);
        }));
        List<String> schoolNames = List.of("GuardTestSchool", "GuardTestSchool2", "GuardTestSchool3", "GuardTestSchool4");
        schoolRepository.findAll().stream()
                .filter(s -> schoolNames.contains(s.getName()))
                .forEach(schoolRepository::delete);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsNonManagementRole() {
        School school = schoolRepository.save(School.builder().name("GuardTestSchool").build());
        User teacher = userRepository.save(User.builder().name("T").email("guard-teacher@example.com")
                .password("x").role(Role.TEACHER).schoolId(school.getId()).build());
        loginAs(teacher.getEmail());
        assertThatThrownBy(guard::requireActiveManagementAccount)
                .isInstanceOf(ResponseStatusException.class)
                .hasFieldOrPropertyWithValue("statusCode", HttpStatus.FORBIDDEN);
    }

    @Test
    void rejectsSuspendedManagementAccount() {
        School school = schoolRepository.save(School.builder().name("GuardTestSchool2").build());
        User mgmt = userRepository.save(User.builder().name("M").email("guard-suspended@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("SUSPENDED").schoolId(school.getId()).build());
        loginAs(mgmt.getEmail());
        assertThatThrownBy(guard::requireActiveManagementAccount).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void requirePermissionRejectsWhenNoRowGranted() {
        School school = schoolRepository.save(School.builder().name("GuardTestSchool3").build());
        User mgmt = userRepository.save(User.builder().name("M2").email("guard-nogrant@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        loginAs(mgmt.getEmail());
        assertThatThrownBy(() -> guard.requirePermission(ManagementPermission.MGMT_STUDENTS))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void requirePermissionPassesWhenGranted() {
        School school = schoolRepository.save(School.builder().name("GuardTestSchool4").build());
        User mgmt = userRepository.save(User.builder().name("M3").email("guard-grant@example.com")
                .password("x").role(Role.SCHOOL_MANAGEMENT).status("ACTIVE").schoolId(school.getId()).build());
        permissionRepository.save(ManagementPermission.builder().userId(mgmt.getId())
                .permissionKey(ManagementPermission.MGMT_STUDENTS).allowed(true).build());
        loginAs(mgmt.getEmail());
        assertThatCode(() -> guard.requirePermission(ManagementPermission.MGMT_STUDENTS)).doesNotThrowAnyException();
    }
}
