package com.school.app.management;

import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.User;
import com.school.auth.security.ManagementAccessGuard;
import com.school.common.dto.ApiResponse;
import com.school.notification.dto.NotificationDTO;
import com.school.notification.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Read-only Notifications page for the School Management Portal (business-modules plan, Task 8).
 */
@RestController
@RequestMapping("/api/management/notifications")
public class ManagementNotificationsController {

    private final ManagementAccessGuard guard;
    private final NotificationService notificationService;

    public ManagementNotificationsController(ManagementAccessGuard guard, NotificationService notificationService) {
        this.guard = guard;
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<NotificationDTO>>> notifications() {
        guard.requirePermission(ManagementPermission.MGMT_NOTIFICATIONS);
        User user = guard.requireActiveManagementAccount();
        return ResponseEntity.ok(ApiResponse.success(notificationService.getAllNotifications(user.getSchoolId())));
    }
}
