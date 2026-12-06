package com.school.auth;

import com.school.auth.dto.CreateManagementAccountRequest;
import com.school.auth.dto.ManagementAccountDTO;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.AuditLogRepository;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.auth.service.ManagementAccountService;
import com.school.common.enums.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class ManagementAccountServiceTest {
    @Autowired ManagementAccountService service;
    @Autowired UserRepository userRepository;
    @Autowired SchoolRepository schoolRepository;
    @Autowired AuditLogRepository auditLogRepository;

    @BeforeEach
    void removeLeftoverRows() {
        // Audit rows first (no FK, but this test creates one each run, so clean it up too),
        // then the user, then the school it points to (FK-safe order).
        auditLogRepository.findAll().stream()
                .filter(a -> "jane-owner-test@example.com".equals(a.getTargetEmail()))
                .forEach(auditLogRepository::delete);
        userRepository.findByEmail("jane-owner-test@example.com").ifPresent(userRepository::delete);
        schoolRepository.findAll().stream()
                .filter(s -> "CreateMgmtTestSchool".equals(s.getName()))
                .forEach(schoolRepository::delete);
    }

    @Test
    void createsAccountWithHashedPasswordAndAuditEntry() {
        School school = schoolRepository.save(School.builder().name("CreateMgmtTestSchool").build());
        var request = new CreateManagementAccountRequest("Jane Owner", "jane-owner-test@example.com",
                "plaintextpw", school.getId(), "Owner", null);
        ManagementAccountDTO dto = service.create(request);
        User saved = userRepository.findByEmail("jane-owner-test@example.com").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.SCHOOL_MANAGEMENT);
        assertThat(saved.getPassword()).isNotEqualTo("plaintextpw");
        assertThat(saved.getStatus()).isEqualTo("ACTIVE");
        assertThat(dto.getDesignation()).isEqualTo("Owner");
        assertThat(auditLogRepository.findAll()).anyMatch(a -> a.getAction().equals("MANAGEMENT_ACCOUNT_CREATED")
                && a.getTargetEmail().equals("jane-owner-test@example.com"));
    }
}
