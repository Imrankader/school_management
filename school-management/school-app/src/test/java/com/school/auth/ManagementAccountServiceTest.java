package com.school.auth;

import com.school.auth.dto.CreateManagementAccountRequest;
import com.school.auth.dto.ManagementAccountDTO;
import com.school.auth.dto.ManagementPermissionDTO;
import com.school.auth.dto.UpdateManagementAccountRequest;
import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.AuditLogRepository;
import com.school.auth.repository.ManagementPermissionRepository;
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
    @Autowired ManagementPermissionRepository permissionRepository;

    @BeforeEach
    void removeLeftoverRows() {
        // Audit rows first (no FK, but this test creates one each run, so clean it up too),
        // then the user, then the school it points to (FK-safe order).
        // Note: editSucceedsEvenWhenRevoked renames edit-revoked@example.com to
        // edit-revoked-new@example.com mid-test via update(), so after a completed run the
        // leftover row sits under the NEW email. Clean up by both emails so a rerun reliably
        // finds and removes it regardless of which email it currently holds.
        List<String> targetEmails = List.of("jane-owner-test@example.com", "list-a1@example.com",
                "list-b1@example.com", "status-transition@example.com", "edit-revoked@example.com",
                "edit-revoked-new@example.com", "reset-pw@example.com", "perm-get@example.com",
                "perm-set@example.com", "perm-set-all@example.com");
        auditLogRepository.findAll().stream()
                .filter(a -> a.getTargetEmail() != null && targetEmails.contains(a.getTargetEmail()))
                .forEach(auditLogRepository::delete);
        // ManagementPermission rows reference user_id (no DB-level FK, but clean up before the
        // User row anyway for hygiene) for the two accounts this task's tests create.
        List.of("perm-get@example.com", "perm-set@example.com", "perm-set-all@example.com").forEach(email ->
                userRepository.findByEmail(email).ifPresent(user ->
                        permissionRepository.findByUserId(user.getId())
                                .forEach(permissionRepository::delete)));
        targetEmails.forEach(email -> userRepository.findByEmail(email).ifPresent(userRepository::delete));
        List<String> schoolNames = List.of("CreateMgmtTestSchool", "ListTestA", "ListTestB",
                "StatusTransitionTestSchool", "EditRevokedTestSchool", "ResetPwTestSchool",
                "PermGetTestSchool", "PermSetTestSchool", "PermSetAllTestSchool");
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

    @Test
    void editSucceedsEvenWhenRevoked() {
        School school = schoolRepository.save(School.builder().name("EditRevokedTestSchool").build());
        ManagementAccountDTO created = service.create(new CreateManagementAccountRequest(
                "E1", "edit-revoked@example.com", "pw", school.getId(), "Headmaster", null));
        service.setStatus(created.getId(), "REVOKED");
        ManagementAccountDTO updated = service.update(created.getId(),
                new UpdateManagementAccountRequest("E1 Renamed", "edit-revoked-new@example.com", "Headmaster", null));
        assertThat(updated.getEmail()).isEqualTo("edit-revoked-new@example.com");
        assertThat(updated.getStatus()).isEqualTo("REVOKED");
    }

    @Test
    void resetPasswordChangesHash() {
        School school = schoolRepository.save(School.builder().name("ResetPwTestSchool").build());
        ManagementAccountDTO created = service.create(new CreateManagementAccountRequest(
                "P1", "reset-pw@example.com", "oldpw", school.getId(), "Correspondent", null));
        String oldHash = userRepository.findByEmail("reset-pw@example.com").orElseThrow().getPassword();
        service.resetPassword(created.getId(), "newpw123");
        String newHash = userRepository.findByEmail("reset-pw@example.com").orElseThrow().getPassword();
        assertThat(newHash).isNotEqualTo(oldHash);
    }

    @Test
    void getPermissionsReturnsAllKeysDefaultingToFalse() {
        School school = schoolRepository.save(School.builder().name("PermGetTestSchool").build());
        ManagementAccountDTO created = service.create(new CreateManagementAccountRequest(
                "PermGet", "perm-get@example.com", "pw", school.getId(), "Owner", null));
        List<ManagementPermissionDTO> perms = service.getPermissions(created.getId());
        assertThat(perms).hasSize(17);
        assertThat(perms).allMatch(p -> !p.isAllowed());
    }

    @Test
    void setPermissionsThenGetReflectsChange() {
        School school = schoolRepository.save(School.builder().name("PermSetTestSchool").build());
        ManagementAccountDTO created = service.create(new CreateManagementAccountRequest(
                "PermSet", "perm-set@example.com", "pw", school.getId(), "Owner", null));
        service.setPermissions(created.getId(), List.of(
                new ManagementPermissionDTO(ManagementPermission.MGMT_STUDENTS, true)));
        List<ManagementPermissionDTO> perms = service.getPermissions(created.getId());
        assertThat(perms).filteredOn(p -> p.getPermissionKey().equals(ManagementPermission.MGMT_STUDENTS))
                .extracting(ManagementPermissionDTO::isAllowed).containsExactly(true);
        assertThat(perms).filteredOn(p -> p.getPermissionKey().equals(ManagementPermission.MGMT_STAFF))
                .extracting(ManagementPermissionDTO::isAllowed).containsExactly(false);
    }

    @Test
    void settingEveryPermissionKeepsAuditDetailsWithinColumnLimit() {
        // Regression: the audit details used to list every KEY=bool pair, which overflowed the
        // VARCHAR(255) audit_log.details column once all 17 keys were sent and made the save 500.
        School school = schoolRepository.save(School.builder().name("PermSetAllTestSchool").build());
        ManagementAccountDTO created = service.create(new CreateManagementAccountRequest(
                "PermSetAll", "perm-set-all@example.com", "pw", school.getId(), "Owner", null));
        List<String> allKeys = List.of(
                ManagementPermission.MGMT_OVERVIEW, ManagementPermission.MGMT_STUDENTS,
                ManagementPermission.MGMT_STAFF, ManagementPermission.MGMT_ATTENDANCE,
                ManagementPermission.MGMT_SCHEDULE, ManagementPermission.MGMT_FINANCE,
                ManagementPermission.MGMT_EXAMINATIONS, ManagementPermission.MGMT_BOARD_RESULTS,
                ManagementPermission.MGMT_NOTIFICATIONS, ManagementPermission.MGMT_SUBSCRIPTION,
                ManagementPermission.REPORT_STUDENTS, ManagementPermission.REPORT_STAFF,
                ManagementPermission.REPORT_ATTENDANCE, ManagementPermission.REPORT_FINANCE,
                ManagementPermission.REPORT_EXAMINATIONS, ManagementPermission.REPORT_BOARD_RESULTS,
                ManagementPermission.SENSITIVE_DATA);
        service.setPermissions(created.getId(),
                allKeys.stream().map(k -> new ManagementPermissionDTO(k, true)).toList());

        assertThat(service.getPermissions(created.getId()))
                .extracting(ManagementPermissionDTO::isAllowed).containsOnly(true);
        assertThat(auditLogRepository.findAll())
                .filteredOn(a -> "perm-set-all@example.com".equals(a.getTargetEmail())
                        && "MANAGEMENT_PERMISSIONS_UPDATED".equals(a.getAction()))
                .hasSize(1)
                .allSatisfy(a -> assertThat(a.getDetails().length()).isLessThanOrEqualTo(255));
    }
}
