package com.school.app.management;

import com.school.auth.entity.AuditLogEntry;
import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.User;
import com.school.auth.repository.AuditLogRepository;
import com.school.auth.repository.ManagementPermissionRepository;
import com.school.common.enums.Role;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * The single SENSITIVE_DATA switch (contact details, home addresses, individual fee figures) for
 * every Management endpoint, JSON and report alike. It is independent of the module and report
 * permissions: lacking it blanks specific fields, it never denies the whole page or report.
 */
@Component
public class ManagementSensitiveData {

    static final String VIEWED_ACTION = "MANAGEMENT_SENSITIVE_DATA_VIEWED";

    private final ManagementPermissionRepository permissionRepository;
    private final AuditLogRepository auditLogRepository;

    public ManagementSensitiveData(ManagementPermissionRepository permissionRepository,
                                   AuditLogRepository auditLogRepository) {
        this.permissionRepository = permissionRepository;
        this.auditLogRepository = auditLogRepository;
    }

    public boolean isGranted(User user) {
        return permissionRepository
                .findByUserIdAndPermissionKey(user.getId(), ManagementPermission.SENSITIVE_DATA)
                .map(ManagementPermission::isAllowed)
                .orElse(false);
    }

    /** Call only when unmasked sensitive values were actually returned, so the trail records exposure, not entitlement. */
    public void logView(User user, String what) {
        auditLogRepository.save(AuditLogEntry.builder()
                .actorEmail(user.getEmail())
                .action(VIEWED_ACTION)
                .targetRole(Role.SCHOOL_MANAGEMENT.name())
                .details(what)
                .createdAt(LocalDateTime.now())
                .schoolId(user.getSchoolId())
                .build());
    }
}
