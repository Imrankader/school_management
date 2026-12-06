package com.school.auth.service;

import com.school.auth.dto.CreateManagementAccountRequest;
import com.school.auth.dto.ManagementAccountDTO;
import com.school.auth.entity.AuditLogEntry;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.AuditLogRepository;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.common.enums.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * Super Admin management of SCHOOL_MANAGEMENT accounts (School Owners/Directors/etc.).
 * This is the first of a 4-task sequence (Tasks 5-8): sibling methods (list/status/edit/
 * password-reset/permissions) are added by later tasks onto this same service.
 */
@Service
@RequiredArgsConstructor
public class ManagementAccountService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogRepository auditLogRepository;
    private final SchoolRepository schoolRepository;

    /** The email of whoever's JWT is driving the current request, or "system" outside a request. */
    private String currentActorEmail() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return (authentication != null && authentication.getName() != null) ? authentication.getName() : "system";
    }

    /**
     * Super Admin creates a new SCHOOL_MANAGEMENT account for the given school. The actor here
     * is always SUPER_ADMIN, who has no school of their own, so the audit row's schoolId is the
     * *target* account's school (not the actor's), matching the existing nullable-for-SUPER_ADMIN
     * convention used elsewhere.
     */
    public ManagementAccountDTO create(CreateManagementAccountRequest request) {
        String designation = "Other".equals(request.getDesignation())
                ? request.getCustomDesignation()
                : request.getDesignation();

        User user = User.builder()
                .name(request.getName())
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.SCHOOL_MANAGEMENT)
                .status("ACTIVE")
                .schoolId(request.getSchoolId())
                .designation(designation)
                .build();
        User saved = userRepository.save(user);

        LocalDateTime now = LocalDateTime.now();
        auditLogRepository.save(AuditLogEntry.builder()
                .actorEmail(currentActorEmail())
                .action("MANAGEMENT_ACCOUNT_CREATED")
                .targetEmail(saved.getEmail())
                .targetRole(Role.SCHOOL_MANAGEMENT.name())
                .createdAt(now)
                .schoolId(request.getSchoolId())
                .build());

        String schoolName = schoolRepository.findById(request.getSchoolId())
                .map(School::getName)
                .orElse(null);

        return ManagementAccountDTO.builder()
                .id(saved.getId())
                .name(saved.getName())
                .email(saved.getEmail())
                .schoolId(saved.getSchoolId())
                .schoolName(schoolName)
                .designation(saved.getDesignation())
                .status(saved.getStatus())
                .createdAt(now)
                .build();
    }
}
