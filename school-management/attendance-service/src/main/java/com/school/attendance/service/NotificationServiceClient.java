package com.school.attendance.service;

import com.school.common.module.NotificationModuleApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Map;

/**
 * Fire-and-forget call into the notification module so a teacher leave submission also shows up
 * as a notification. It is an in-process call that supplies schoolId itself, never an HTTP request, so it cannot
 * be reached from outside: the security perimeter in school-app rejects every HTTP request without a valid token.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationServiceClient {

    private final NotificationModuleApi notificationModule;

    public void notify(String audience, String message, Long schoolId) {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("date", LocalDate.now().toString());
        body.put("audience", audience);
        body.put("message", message);
        body.put("schoolId", schoolId);
        send(body);
    }

    /** Targets a single student's parent portal (and the admin-wide STUDENTS feed) via targetStudentId. */
    public void notifyStudent(Long studentId, String message, Long schoolId) {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("date", LocalDate.now().toString());
        body.put("audience", "STUDENTS");
        body.put("message", message);
        body.put("targetStudentId", studentId);
        body.put("schoolId", schoolId);
        send(body);
    }

    private void send(Map<String, Object> body) {
        try {
            notificationModule.create(body);
        } catch (Exception e) {
            // Notification is a courtesy, not the source of truth -- never fail the caller's request over it.
            log.warn("Could not create notification: {}", e.getMessage());
        }
    }
}
