package com.school.academic.service;

import com.school.common.module.NotificationModuleApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Map;

/**
 * Fire-and-forget call into the notification module so a class-schedule change also shows up as a
 * school alert in that class's parent/student portals. Same in-process pattern as
 * attendance-service's NotificationServiceClient — it cannot be reached from outside: the gateway
 * requires a valid token for every external /api/** request, so an internal call with no
 * Authorization header only ever reaches this service from inside the backend's own network.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationServiceClient {

    private final NotificationModuleApi notificationModule;

    /** Broadcasts to everyone in one class (audience = the class name token the student portal matches on). */
    public void notifyClass(String className, String message, Long schoolId) {
        if (className == null || className.isBlank()) return;
        send(className, message, schoolId);
    }

    /**
     * Alerts ONE staff member (audience = STAFF_ID:<user id>): the teacher a session is assigned to. Other
     * teachers never see it. (The notification module matches this token against the caller's own user id.)
     */
    public void notifyStaffMember(Long userId, String message, Long schoolId) {
        if (userId == null) return;
        send(STAFF_ID_PREFIX + userId, message, schoolId);
    }

    /** Audience token of a single-staff-member alert; must match NotificationService.STAFF_ID_PREFIX. */
    public static final String STAFF_ID_PREFIX = "STAFF_ID:";

    private void send(String audience, String message, Long schoolId) {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("date", LocalDate.now().toString());
        body.put("audience", audience);
        body.put("message", message);
        body.put("schoolId", schoolId);
        try {
            notificationModule.create(body);
        } catch (Exception e) {
            log.warn("Could not create notification (audience={}): {}", audience, e.getMessage());
        }
    }
}
