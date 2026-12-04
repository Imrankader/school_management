package com.school.auth;

import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.common.enums.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class RoleCheckConstraintTest {
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;

    @Test
    void savesUserWithSchoolManagementRole() {
        School school = schoolRepository.save(School.builder().name("CheckConstraintTestSchool").build());
        User saved = userRepository.save(User.builder()
                .name("Mgmt Test").email("mgmt-check-test@example.com").password("x")
                .role(Role.SCHOOL_MANAGEMENT).schoolId(school.getId()).build());
        assertThat(userRepository.findById(saved.getId())).isPresent();
    }
}
