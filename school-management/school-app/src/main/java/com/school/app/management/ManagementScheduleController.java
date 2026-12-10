package com.school.app.management;

import com.school.academic.entity.ClassSchedule;
import com.school.academic.service.ClassScheduleService;
import com.school.auth.entity.ManagementPermission;
import com.school.auth.entity.User;
import com.school.auth.security.ManagementAccessGuard;
import com.school.common.dto.ApiResponse;
import com.school.notification.dto.NotificationDTO;
import com.school.notification.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * Read-only Daily Schedule page for the School Management Portal (business-modules plan, Task 4).
 * {@code ClassScheduleService#getForClass(null, null, date, schoolId)} already returns every
 * class's schedule for that date in one query (see its own className==null branch) -- no
 * class-names-then-per-class fan-out is needed, unlike the plan's description; the Admin
 * DailySchedulePage.jsx only ever queries one selected class at a time, so this single call is
 * genuinely new behaviour (a whole-school day view), not a copy of an existing sequence.
 */
@RestController
@RequestMapping("/api/management/schedule")
public class ManagementScheduleController {

    private final ManagementAccessGuard guard;
    private final ClassScheduleService scheduleService;
    private final NotificationService notificationService;

    public ManagementScheduleController(ManagementAccessGuard guard, ClassScheduleService scheduleService,
                                        NotificationService notificationService) {
        this.guard = guard;
        this.scheduleService = scheduleService;
        this.notificationService = notificationService;
    }

    /** Daily Schedule alerts (scheduled/updated/cancelled) -- shown on this page, not on Notifications. */
    @GetMapping("/updates")
    public ResponseEntity<ApiResponse<List<NotificationDTO>>> updates() {
        guard.requirePermission(ManagementPermission.MGMT_SCHEDULE);
        User user = guard.requireActiveManagementAccount();
        return ResponseEntity.ok(ApiResponse.success(notificationService.getAllNotifications(user.getSchoolId(), true)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ClassSchedule>>> schedule(
            @RequestParam(value = "date", required = false) LocalDate date) {
        guard.requirePermission(ManagementPermission.MGMT_SCHEDULE);
        User user = guard.requireActiveManagementAccount();

        LocalDate effectiveDate = date != null ? date : LocalDate.now();
        List<ClassSchedule> entries = scheduleService.getForClass(null, null, effectiveDate, user.getSchoolId());
        return ResponseEntity.ok(ApiResponse.success(entries));
    }
}
