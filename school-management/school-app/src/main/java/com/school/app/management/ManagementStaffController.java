package com.school.app.management;

import com.school.auth.dto.UserSummaryDTO;
import com.school.auth.entity.ManagementPermission;
import com.school.auth.security.ManagementAccessGuard;
import com.school.auth.service.UserService;
import com.school.common.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Read-only Staff page for the School Management Portal (business-modules plan, Task 2). See
 * ManagementStudentsController's Javadoc for why this lives in school-app rather than
 * auth-service's own controller package: here it would have worked (UserService is already in
 * auth-service alongside the guard), but every task in this plan follows the same placement for
 * consistency.
 */
@RestController
@RequestMapping("/api/management/staff")
public class ManagementStaffController {

    private final ManagementAccessGuard guard;
    private final UserService userService;

    public ManagementStaffController(ManagementAccessGuard guard, UserService userService) {
        this.guard = guard;
        this.userService = userService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<UserSummaryDTO>>> staff() {
        guard.requirePermission(ManagementPermission.MGMT_STAFF);
        // getStaffUsers() resolves schoolId itself from the authenticated principal (set by the
        // guard check above) -- no schoolId parameter to thread through or tamper with.
        return ResponseEntity.ok(ApiResponse.success(userService.getStaffUsers()));
    }
}
