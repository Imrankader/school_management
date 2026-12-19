package com.school.auth.service;

import com.school.auth.dto.CreateManagementAccountRequest;
import com.school.auth.dto.ManagementAccountDTO;
import com.school.auth.dto.ManagementPermissionDTO;
import com.school.auth.dto.UpdateManagementAccountRequest;
import com.school.auth.entity.AuditLogEntry;
import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.School;
import com.school.auth.entity.User;
import com.school.auth.repository.AuditLogRepository;
import com.school.auth.repository.ManagementPermissionRepository;
import com.school.auth.repository.SchoolRepository;
import com.school.auth.repository.UserRepository;
import com.school.common.enums.Role;
import com.school.common.exception.BadRequestException;
import com.school.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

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
    private final ManagementPermissionRepository permissionRepository;

    private static final Set<String> VALID_STATUSES = Set.of("ACTIVE", "SUSPENDED", "REVOKED");
    private static final int AUDIT_DETAILS_MAX_LENGTH = 255;

    /** All 17 permission keys a SCHOOL_MANAGEMENT account can be granted (Task 3). */
    private static final List<String> ALL_PERMISSION_KEYS = List.of(
            ManagementPermission.MGMT_OVERVIEW,
            ManagementPermission.MGMT_STUDENTS,
            ManagementPermission.MGMT_STAFF,
            ManagementPermission.MGMT_ATTENDANCE,
            ManagementPermission.MGMT_SCHEDULE,
            ManagementPermission.MGMT_FINANCE,
            ManagementPermission.MGMT_EXAMINATIONS,
            ManagementPermission.MGMT_BOARD_RESULTS,
            ManagementPermission.MGMT_NOTIFICATIONS,
            ManagementPermission.MGMT_SUBSCRIPTION,
            ManagementPermission.REPORT_STUDENTS,
            ManagementPermission.REPORT_STAFF,
            ManagementPermission.REPORT_ATTENDANCE,
            ManagementPermission.REPORT_FINANCE,
            ManagementPermission.REPORT_EXAMINATIONS,
            ManagementPermission.REPORT_BOARD_RESULTS,
            ManagementPermission.SENSITIVE_DATA);

    /** The email of whoever's JWT is driving the current request, or "system" outside a request. */
    private String currentActorEmail() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return (authentication != null && authentication.getName() != null) ? authentication.getName() : "system";
    }

    /**
     * Maps a SCHOOL_MANAGEMENT user row to its DTO. There is no stored creation timestamp on
     * {@code User} (see Ruling B, Task 5), so {@code createdAt} is left null here; only
     * {@code create()}'s own response has a real "just now" timestamp to report.
     */
    private ManagementAccountDTO toDTO(User user) {
        String schoolName = schoolRepository.findById(user.getSchoolId())
                .map(School::getName)
                .orElse(null);
        return ManagementAccountDTO.builder()
                .id(user.getId())
                .name(user.getName())
                .email(user.getEmail())
                .schoolId(user.getSchoolId())
                .schoolName(schoolName)
                .designation(user.getDesignation())
                .status(user.getStatus())
                .createdAt(null)
                .build();
    }

    /**
     * Super Admin creates a new SCHOOL_MANAGEMENT account for the given school. The actor here
     * is always SUPER_ADMIN, who has no school of their own, so the audit row's schoolId is the
     * *target* account's school (not the actor's), matching the existing nullable-for-SUPER_ADMIN
     * convention used elsewhere.
     */
    public ManagementAccountDTO create(CreateManagementAccountRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new BadRequestException("A user with this email already exists.");
        }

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

        ManagementAccountDTO dto = toDTO(saved);
        dto.setCreatedAt(now);
        return dto;
    }

    /**
     * Lists SCHOOL_MANAGEMENT accounts, optionally filtered to a single school. Both finder
     * methods already exist on {@code UserRepository} and are used elsewhere for TEACHER/ADMIN.
     */
    public List<ManagementAccountDTO> list(Long schoolId) {
        List<User> users = schoolId == null
                ? userRepository.findByRole(Role.SCHOOL_MANAGEMENT)
                : userRepository.findByRoleAndSchoolId(Role.SCHOOL_MANAGEMENT, schoolId);
        return users.stream().map(this::toDTO).collect(Collectors.toList());
    }

    /**
     * Super Admin suspends/reactivates/revokes a SCHOOL_MANAGEMENT account. The audit row's
     * schoolId is the *target* account's school (Ruling 1, Task 5), read from the row just
     * loaded, since there's no request parameter carrying it here.
     */
    public ManagementAccountDTO setStatus(Long id, String newStatus) {
        if (!VALID_STATUSES.contains(newStatus)) {
            throw new BadRequestException("Invalid status: " + newStatus);
        }

        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
        if (user.getRole() != Role.SCHOOL_MANAGEMENT) {
            throw new BadRequestException("Only SCHOOL_MANAGEMENT accounts can be managed here.");
        }
        if ("REVOKED".equals(user.getStatus())) {
            throw new BadRequestException("A revoked account cannot be reactivated or suspended.");
        }

        user.setStatus(newStatus);
        User saved = userRepository.save(user);

        String action = switch (newStatus) {
            case "SUSPENDED" -> "MANAGEMENT_ACCOUNT_SUSPENDED";
            case "ACTIVE" -> "MANAGEMENT_ACCOUNT_REACTIVATED";
            case "REVOKED" -> "MANAGEMENT_ACCOUNT_REVOKED";
            default -> throw new BadRequestException("Invalid status: " + newStatus);
        };
        auditLogRepository.save(AuditLogEntry.builder()
                .actorEmail(currentActorEmail())
                .action(action)
                .targetEmail(saved.getEmail())
                .targetRole(Role.SCHOOL_MANAGEMENT.name())
                .createdAt(LocalDateTime.now())
                .schoolId(saved.getSchoolId())
                .build());

        return toDTO(saved);
    }

    /**
     * Super Admin edits a SCHOOL_MANAGEMENT account's name/email/designation. Works regardless
     * of the account's current status (Review Focus item 4) — no status check, unlike
     * {@code setStatus}. The audit row's targetEmail/targetRole reflect the SAVED entity's
     * current values (i.e. after the update), not the pre-update values.
     */
    public ManagementAccountDTO update(Long id, UpdateManagementAccountRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
        if (user.getRole() != Role.SCHOOL_MANAGEMENT) {
            throw new BadRequestException("Only SCHOOL_MANAGEMENT accounts can be managed here.");
        }
        if (!user.getEmail().equalsIgnoreCase(request.getEmail()) && userRepository.existsByEmail(request.getEmail())) {
            throw new BadRequestException("A user with this email already exists.");
        }

        String designation = "Other".equals(request.getDesignation())
                ? request.getCustomDesignation()
                : request.getDesignation();

        user.setName(request.getName());
        user.setEmail(request.getEmail());
        user.setDesignation(designation);
        User saved = userRepository.save(user);

        auditLogRepository.save(AuditLogEntry.builder()
                .actorEmail(currentActorEmail())
                .action("MANAGEMENT_ACCOUNT_UPDATED")
                .targetEmail(saved.getEmail())
                .targetRole(Role.SCHOOL_MANAGEMENT.name())
                .createdAt(LocalDateTime.now())
                .schoolId(saved.getSchoolId())
                .build());

        return toDTO(saved);
    }

    /**
     * Super Admin resets a SCHOOL_MANAGEMENT account's password. Works regardless of the
     * account's current status (Review Focus item 4) — no status check, unlike {@code setStatus}.
     */
    public void resetPassword(Long id, String newPassword) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
        if (user.getRole() != Role.SCHOOL_MANAGEMENT) {
            throw new BadRequestException("Only SCHOOL_MANAGEMENT accounts can be managed here.");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        User saved = userRepository.save(user);

        auditLogRepository.save(AuditLogEntry.builder()
                .actorEmail(currentActorEmail())
                .action("MANAGEMENT_ACCOUNT_UPDATED")
                .targetEmail(saved.getEmail())
                .targetRole(Role.SCHOOL_MANAGEMENT.name())
                .details("password reset")
                .createdAt(LocalDateTime.now())
                .schoolId(saved.getSchoolId())
                .build());
    }

    /**
     * Super Admin reads a SCHOOL_MANAGEMENT account's permissions. Always returns exactly one
     * DTO per one of the 17 keys (Task 3), defaulting {@code allowed = false} for any key with
     * no stored row — never omits a key.
     */
    public List<ManagementPermissionDTO> getPermissions(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
        if (user.getRole() != Role.SCHOOL_MANAGEMENT) {
            throw new BadRequestException("Only SCHOOL_MANAGEMENT accounts can be managed here.");
        }

        return ALL_PERMISSION_KEYS.stream()
                .map(key -> ManagementPermissionDTO.builder()
                        .permissionKey(key)
                        .allowed(permissionRepository.findByUserIdAndPermissionKey(userId, key)
                                .map(ManagementPermission::isAllowed)
                                .orElse(false))
                        .build())
                .collect(Collectors.toList());
    }

    /**
     * Super Admin upserts a SCHOOL_MANAGEMENT account's permissions. Only the keys present in
     * {@code permissions} are touched (find-or-create by (userId, permissionKey), set allowed,
     * save) — keys absent from the incoming list are left alone, not deleted. One audit entry
     * per call, not per key.
     */
    public void setPermissions(Long userId, List<ManagementPermissionDTO> permissions) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
        if (user.getRole() != Role.SCHOOL_MANAGEMENT) {
            throw new BadRequestException("Only SCHOOL_MANAGEMENT accounts can be managed here.");
        }

        for (ManagementPermissionDTO permission : permissions) {
            ManagementPermission row = permissionRepository
                    .findByUserIdAndPermissionKey(userId, permission.getPermissionKey())
                    .orElseGet(() -> ManagementPermission.builder()
                            .userId(userId)
                            .permissionKey(permission.getPermissionKey())
                            .build());
            row.setAllowed(permission.isAllowed());
            permissionRepository.save(row);
        }

        String details = permissions.stream()
                .map(p -> p.getPermissionKey() + "=" + p.isAllowed())
                .collect(Collectors.joining(", "));
        if (details.length() > AUDIT_DETAILS_MAX_LENGTH) {
            // audit_log.details is VARCHAR(255); a full set of 17 keys overflows it, which would 500 the whole save.
            long granted = permissions.stream().filter(ManagementPermissionDTO::isAllowed).count();
            details = permissions.size() + " permissions set: " + granted + " granted, "
                    + (permissions.size() - granted) + " not granted";
        }
        auditLogRepository.save(AuditLogEntry.builder()
                .actorEmail(currentActorEmail())
                .action("MANAGEMENT_PERMISSIONS_UPDATED")
                .targetEmail(user.getEmail())
                .targetRole(Role.SCHOOL_MANAGEMENT.name())
                .details(details)
                .createdAt(LocalDateTime.now())
                .schoolId(user.getSchoolId())
                .build());
    }
}
