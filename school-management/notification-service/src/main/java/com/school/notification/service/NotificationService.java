package com.school.notification.service;

import com.school.common.exception.ResourceNotFoundException;
import com.school.notification.dto.NotificationDTO;
import com.school.notification.entity.Notification;
import com.school.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

/**
 * Business logic for Notification management.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final NotificationRepository notificationRepository;

    /** Every Daily Schedule alert starts with this tag (ClassScheduleService adds it). */
    public static final String SCHEDULE_TAG = "[Schedule]";

    /**
     * Older class-audience schedule alerts were saved without the tag, in ClassScheduleService#describe's
     * fixed shape: "Maths scheduled for Class 10 (A) on 2026-11-27 (Morning Session, A Block)."
     */
    private static final java.util.regex.Pattern UNTAGGED_SCHEDULE_MESSAGE = java.util.regex.Pattern.compile(
            "^.+ (scheduled|updated|cancelled) for .+ on \\d{4}-\\d{2}-\\d{2}( \\(.*\\))?\\.$");

    /** Daily Schedule alerts belong to the Daily Schedule module only, never the Notifications module. */
    public static boolean isScheduleMessage(String message) {
        if (message == null) return false;
        String m = message.trim();
        return m.startsWith(SCHEDULE_TAG) || UNTAGGED_SCHEDULE_MESSAGE.matcher(m).matches();
    }

    /** Automatic leave alerts ("X is on leave on ...", "X has requested leave on ...") live in Leave Records only. */
    private static final java.util.regex.Pattern LEAVE_MESSAGE = java.util.regex.Pattern.compile(
            "^.+ (is on leave on|has requested leave on) \\d{4}-\\d{2}-\\d{2}.*$", java.util.regex.Pattern.DOTALL);

    public static boolean isLeaveMessage(String message) {
        return message != null && LEAVE_MESSAGE.matcher(message.trim()).matches();
    }

    /** scheduleOnly: Daily Schedule alerts only. Otherwise the Notifications module: what the school sent,
     *  without the automatic Daily Schedule or leave alerts. */
    private static boolean inModule(Notification n, boolean scheduleOnly) {
        String m = n.getMessage();
        return scheduleOnly ? isScheduleMessage(m) : !isScheduleMessage(m) && !isLeaveMessage(m);
    }

    public static String normalizeAudience(String audience) {
        if (audience == null || audience.trim().isEmpty()) {
            return "BOTH";
        }
        String upper = audience.trim().toUpperCase();
        if (upper.startsWith("STUDENT")) {
            return "STUDENTS";
        }
        if (upper.startsWith("TEACHER")) {
            return "TEACHERS";
        }
        if ("BOTH".equals(upper)) {
            return "BOTH";
        }
        return upper;
    }

    /** Admin (or an internal caller with an already-resolved schoolId) sends a notification. */
    public NotificationDTO sendNotification(NotificationDTO dto, Long schoolId) {
        String normalizedAudience = normalizeAudience(dto.getAudience());
        Notification notification = Notification.builder()
                .date(dto.getDate())
                .audience(normalizedAudience)
                .message(dto.getMessage())
                .status("SENT")
                .targetStudentId(dto.getTargetStudentId())
                .schoolId(schoolId)
                .build();

        Notification saved = notificationRepository.save(notification);
        log.info("Notification sent to {}: {}", normalizedAudience, dto.getMessage());
        return toDTO(saved);
    }

    /** Admin edits the message of a previously sent notification. */
    public NotificationDTO updateMessage(Long id, String newMessage, Long schoolId) {
        Notification notification = notificationRepository.findBySchoolIdOrderByCreatedAtDesc(schoolId).stream()
                .filter(n -> n.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Notification", "id", id));
        notification.setMessage(newMessage);
        Notification saved = notificationRepository.save(notification);
        log.info("Notification {} message edited", id);
        return toDTO(saved);
    }

    /** Admin views all notification history for their own school */
    public List<NotificationDTO> getAllNotifications(Long schoolId) {
        return getAllNotifications(schoolId, false);
    }

    /** scheduleOnly = true: only Daily Schedule alerts; false: everything except them. */
    public List<NotificationDTO> getAllNotifications(Long schoolId, boolean scheduleOnly) {
        return notificationRepository.findBySchoolIdOrderByCreatedAtDesc(schoolId).stream()
                .filter(n -> inModule(n, scheduleOnly))
                .map(this::toDTO)
                .toList();
    }

    /** Teachers/staff fetch notifications targeted at STAFF (or the legacy TEACHERS/BOTH values). */
    public List<NotificationDTO> getNotificationsForStaffRole(Long schoolId) {
        return getNotificationsForStaffRole(schoolId, false, null);
    }

    /** Audience token of an alert for ONE staff member ("STAFF_ID:42"); ClassScheduleService sends these. */
    public static final String STAFF_ID_PREFIX = "STAFF_ID:";

    /**
     * scheduleOnly = false: the staff notices of the Notifications module.
     * scheduleOnly = true: the Daily Schedule alerts addressed to THIS teacher (STAFF_ID:{userId}) and nobody else's;
     * the older school-wide STAFF schedule alerts cannot be attributed to a teacher, so they are not shown.
     */
    public List<NotificationDTO> getNotificationsForStaffRole(Long schoolId, boolean scheduleOnly, Long userId) {
        return notificationRepository.findBySchoolIdOrderByCreatedAtDesc(schoolId).stream()
                .filter(n -> inModule(n, scheduleOnly))
                .filter(n -> scheduleOnly ? matchesStaffMember(n.getAudience(), userId) : matchesStaffAudience(n.getAudience()))
                .map(this::toDTO)
                .toList();
    }

    private boolean matchesStaffMember(String audience, Long userId) {
        if (audience == null || audience.isBlank() || userId == null) return false;
        String mine = STAFF_ID_PREFIX + userId;
        return Arrays.stream(audience.split(",")).map(String::trim).anyMatch(t -> t.equalsIgnoreCase(mine));
    }

    /**
     * Parent/Student fetch: broadcasts targeted at ALL_STUDENTS, at the student's own class
     * (or the legacy STUDENTS/BOTH values), additionally filtered to notices targeted at their
     * own child when a notification carries a specific targetStudentId.
     */
    public List<NotificationDTO> getNotificationsForStudentRole(Long studentId, String className, Long schoolId) {
        return getNotificationsForStudentRole(studentId, className, schoolId, false);
    }

    public List<NotificationDTO> getNotificationsForStudentRole(Long studentId, String className, Long schoolId,
                                                                boolean scheduleOnly) {
        return notificationRepository.findBySchoolIdOrderByCreatedAtDesc(schoolId).stream()
                .filter(n -> inModule(n, scheduleOnly))
                .filter(n -> matchesStudentAudience(n.getAudience(), className))
                .filter(n -> n.getTargetStudentId() == null || n.getTargetStudentId().equals(studentId))
                .map(this::toDTO)
                .toList();
    }

    /**
     * Matches the new comma-separated token format (class internal values like "Class 1", plus
     * ALL_STUDENTS/STAFF) as well as the legacy single-value STUDENTS/STUDENT/BOTH audience rows
     * from before per-class targeting existed.
     */
    private boolean matchesStudentAudience(String audience, String className) {
        if (audience == null || audience.isBlank()) return false;
        String upper = audience.trim().toUpperCase();
        if (upper.equals("STUDENTS") || upper.equals("STUDENT") || upper.equals("BOTH")) {
            return true;
        }
        List<String> tokens = Arrays.stream(audience.split(",")).map(String::trim).toList();
        if (tokens.stream().anyMatch(t -> t.equalsIgnoreCase("ALL_STUDENTS"))) {
            return true;
        }
        return className != null && tokens.stream().anyMatch(t -> t.equalsIgnoreCase(className));
    }

    /** Same idea as matchesStudentAudience, for the STAFF token / legacy TEACHERS/TEACHER/BOTH. */
    private boolean matchesStaffAudience(String audience) {
        if (audience == null || audience.isBlank()) return false;
        String upper = audience.trim().toUpperCase();
        if (upper.equals("TEACHERS") || upper.equals("TEACHER") || upper.equals("BOTH")) {
            return true;
        }
        List<String> tokens = Arrays.stream(audience.split(",")).map(String::trim).toList();
        return tokens.stream().anyMatch(t -> t.equalsIgnoreCase("STAFF"));
    }

    private NotificationDTO toDTO(Notification notification) {
        return NotificationDTO.builder()
                .id(notification.getId())
                .date(notification.getDate())
                .audience(notification.getAudience())
                .message(notification.getMessage())
                .status(notification.getStatus())
                .targetStudentId(notification.getTargetStudentId())
                .createdAt(notification.getCreatedAt())
                .build();
    }
}
