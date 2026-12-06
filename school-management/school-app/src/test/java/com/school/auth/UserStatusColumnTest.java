package com.school.auth;

import com.school.auth.dto.LoginRequest;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.auth.service.UserService;
import com.school.common.enums.Role;
import com.school.common.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class UserStatusColumnTest {
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;
    @Autowired UserService userService;
    @Autowired PasswordEncoder passwordEncoder;

    @BeforeEach
    void removeLeftoverRows() {
        List.of("status-col-test@example.com", "status-col-suspended@example.com")
                .forEach(email -> userRepository.findByEmail(email).ifPresent(userRepository::delete));
        schoolRepository.findAll().stream()
                .filter(s -> "StatusColTestSchool".equals(s.getName()))
                .forEach(schoolRepository::delete);
    }

    @Test
    void newUserDefaultsToActiveStatusAndNullDesignation() {
        School school = schoolRepository.save(School.builder().name("StatusColTestSchool").build());
        User saved = userRepository.save(User.builder()
                .name("Status Test").email("status-col-test@example.com").password("x")
                .role(Role.TEACHER).schoolId(school.getId()).build());
        User reloaded = userRepository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo("ACTIVE");
        assertThat(reloaded.getDesignation()).isNull();
    }

    @Test
    void loginRejectsASuspendedAccountEvenWithTheRightPassword() {
        School school = schoolRepository.save(School.builder().name("StatusColTestSchool").build());
        userRepository.save(User.builder()
                .name("Suspended Teacher").email("status-col-suspended@example.com")
                .password(passwordEncoder.encode("correct-password")).status("SUSPENDED")
                .role(Role.TEACHER).schoolId(school.getId()).build());

        LoginRequest request = new LoginRequest();
        request.setEmail("status-col-suspended@example.com");
        request.setPassword("correct-password");

        assertThatThrownBy(() -> userService.login(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("This account is not active.");
    }
}
