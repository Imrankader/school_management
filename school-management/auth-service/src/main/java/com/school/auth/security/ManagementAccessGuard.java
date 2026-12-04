package com.school.auth.security;

import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.User;
import com.school.auth.repository.ManagementPermissionRepository;
import com.school.auth.repository.UserRepository;
import com.school.common.enums.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Access-control gate for the School Management Portal. Every management controller calls
 * {@link #requireActiveManagementAccount()} or {@link #requirePermission(String)} first, before
 * touching any data, to confirm the current principal is an active SCHOOL_MANAGEMENT account
 * (and, for {@link #requirePermission(String)}, that it has been granted the given permission key).
 */
@Component
@RequiredArgsConstructor
public class ManagementAccessGuard {

    private final UserRepository userRepository;
    private final ManagementPermissionRepository permissionRepository;

    /**
     * Resolves the current principal (by email, from the security context) to its {@code User}
     * row, and confirms it is an active SCHOOL_MANAGEMENT account. Returns that {@code User} on
     * success, so callers get {@code schoolId} etc. without a second lookup. Throws a 403 if
     * there is no current principal, no matching user, the role isn't SCHOOL_MANAGEMENT, or the
     * account's status isn't "ACTIVE".
     */
    public User requireActiveManagementAccount() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        String email = authentication != null ? authentication.getName() : null;
        if (email == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not authenticated.");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Not authenticated."));

        if (user.getRole() != Role.SCHOOL_MANAGEMENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not a School Management account.");
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is not active.");
        }
        return user;
    }

    /**
     * {@link #requireActiveManagementAccount()}, then confirms the resolved user has been
     * granted {@code permissionKey} (a {@code ManagementPermission} row with
     * {@code allowed == true}). Throws the same 403 if the account isn't an active
     * SCHOOL_MANAGEMENT account, or if the permission isn't granted.
     */
    public void requirePermission(String permissionKey) {
        User user = requireActiveManagementAccount();
        boolean granted = permissionRepository.findByUserIdAndPermissionKey(user.getId(), permissionKey)
                .map(ManagementPermission::isAllowed)
                .orElse(false);
        if (!granted) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Missing permission: " + permissionKey);
        }
    }
}
