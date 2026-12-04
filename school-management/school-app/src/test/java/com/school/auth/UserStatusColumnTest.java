package com.school.auth;

import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.common.enums.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class UserStatusColumnTest {
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;

    @BeforeEach
    void removeLeftoverRows() {
        userRepository.findByEmail("status-col-test@example.com").ifPresent(userRepository::delete);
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
}
