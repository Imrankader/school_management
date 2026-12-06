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
import com.school.common.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
        List<String> targetEmails = List.of("jane-owner-test@example.com", "list-a1@example.com",
                "list-b1@example.com", "status-transition@example.com");
        auditLogRepository.findAll().stream()
                .filter(a -> a.getTargetEmail() != null && targetEmails.contains(a.getTargetEmail()))
                .forEach(auditLogRepository::delete);
        targetEmails.forEach(email -> userRepository.findByEmail(email).ifPresent(userRepository::delete));
        List<String> schoolNames = List.of("CreateMgmtTestSchool", "ListTestA", "ListTestB",
                "StatusTransitionTestSchool");
        schoolRepository.findAll().stream()
                .filter(s -> s.getName() != null && schoolNames.contains(s.getName()))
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

    @Test
    void listsOnlyAccountsForRequestedSchool() {
        School schoolA = schoolRepository.save(School.builder().name("ListTestA").build());
        School schoolB = schoolRepository.save(School.builder().name("ListTestB").build());
        service.create(new CreateManagementAccountRequest("A1", "list-a1@example.com", "pw", schoolA.getId(), "Chairman", null));
        service.create(new CreateManagementAccountRequest("B1", "list-b1@example.com", "pw", schoolB.getId(), "Chairman", null));
        List<ManagementAccountDTO> result = service.list(schoolA.getId());
        assertThat(result).extracting(ManagementAccountDTO::getEmail).containsExactly("list-a1@example.com");
    }

    @Test
    void suspendThenReactivateChangesStatus() {
        School school = schoolRepository.save(School.builder().name("StatusTransitionTestSchool").build());
        ManagementAccountDTO created = service.create(new CreateManagementAccountRequest(
                "S1", "status-transition@example.com", "pw", school.getId(), "Principal", null));
        assertThat(service.setStatus(created.getId(), "SUSPENDED").getStatus()).isEqualTo("SUSPENDED");
        assertThat(service.setStatus(created.getId(), "ACTIVE").getStatus()).isEqualTo("ACTIVE");
        assertThatThrownBy(() -> service.setStatus(created.getId(), "NOT_A_STATUS"))
                .isInstanceOf(BadRequestException.class);
    }
}
