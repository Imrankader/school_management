package com.school.notification;

import com.school.notification.entity.Notification;
import com.school.notification.repository.NotificationRepository;
import com.school.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Daily Schedule alerts appear only in the Daily Schedule module, never in the Notifications module. */
class ScheduleNotificationSplitTest {

    private static Notification n(long id, String audience, String message) {
        return Notification.builder().id(id).date(LocalDate.of(2026, 12, 10)).audience(audience)
                .message(message).status("SENT").createdAt(LocalDateTime.now()).schoolId(7L).build();
    }

    @Test
    void recognisesTaggedAndOlderUntaggedScheduleMessages() {
        assertThat(NotificationService.isScheduleMessage("[Schedule] Maths scheduled for Class 10 (A) on 2026-11-27.")).isTrue();
        assertThat(NotificationService.isScheduleMessage(
                "Maths scheduled for Class 10 (A) on 2026-11-27 (Morning Session, A Block).")).isTrue();
        assertThat(NotificationService.isScheduleMessage("Class cancelled for Class 3 on 2026-12-01.")).isTrue();
        assertThat(NotificationService.isScheduleMessage("School reopens on Monday. Annual day scheduled for next week."))
                .isFalse();
        assertThat(NotificationService.isScheduleMessage(null)).isFalse();
    }

    @Test
    void listsAreSplitBetweenNotificationsAndSchedule() {
        NotificationRepository repo = Mockito.mock(NotificationRepository.class);
        Mockito.when(repo.findBySchoolIdOrderByCreatedAtDesc(7L)).thenReturn(List.of(
                n(1, "STAFF", "[Schedule] Maths scheduled for Class 10 (A) on 2026-11-27."),
                n(2, "Class 10", "[Schedule] Maths scheduled for Class 10 (A) on 2026-11-27."),
                n(3, "Class 10", "English updated for Class 10 on 2026-11-28 (A Block)."),
                n(4, "ALL_STUDENTS,STAFF", "Holiday tomorrow."),
                n(5, "STAFF", "Staff meeting at 4 pm."),
                n(6, "STAFF_ID:42", "[Schedule] Maths scheduled for Class 10 (A) on 2026-11-27."),
                n(7, "STAFF_ID:43", "[Schedule] Maths scheduled for Class 9 (B) on 2026-11-27.")));
        NotificationService service = new NotificationService(repo);

        assertThat(service.getAllNotifications(7L)).extracting("id").containsExactly(4L, 5L);
        assertThat(service.getAllNotifications(7L, true)).extracting("id").containsExactly(1L, 2L, 3L, 6L, 7L);
        assertThat(service.getNotificationsForStaffRole(7L)).extracting("id").containsExactly(4L, 5L);
        // each teacher gets only the schedule alerts addressed to them; the old school-wide STAFF alert (1) is nobody's
        assertThat(service.getNotificationsForStaffRole(7L, true, 42L)).extracting("id").containsExactly(6L);
        assertThat(service.getNotificationsForStaffRole(7L, true, 43L)).extracting("id").containsExactly(7L);
        assertThat(service.getNotificationsForStaffRole(7L, true, 99L)).isEmpty();
        assertThat(service.getNotificationsForStaffRole(7L, true, null)).isEmpty();
        assertThat(service.getNotificationsForStaffRole(7L, false, 42L)).extracting("id").containsExactly(4L, 5L);
        assertThat(service.getNotificationsForStudentRole(99L, "Class 10", 7L)).extracting("id").containsExactly(4L);
        assertThat(service.getNotificationsForStudentRole(99L, "Class 10", 7L, true)).extracting("id").containsExactly(2L, 3L);
    }

    @Test
    void automaticLeaveAlertsStayOutOfNotifications() {
        assertThat(NotificationService.isLeaveMessage("Ravi is on leave on 2026-12-10 (Morning): Fever")).isTrue();
        assertThat(NotificationService.isLeaveMessage("Mrs Devi has requested leave on 2026-12-10 to 2026-12-11: Wedding")).isTrue();
        assertThat(NotificationService.isLeaveMessage("Holiday tomorrow. Staff leave is not allowed.")).isFalse();

        NotificationRepository repo = Mockito.mock(NotificationRepository.class);
        Mockito.when(repo.findBySchoolIdOrderByCreatedAtDesc(7L)).thenReturn(List.of(
                n(1, "ADMIN", "Mrs Devi has requested leave on 2026-12-10: Wedding"),
                n(2, "ALL_STUDENTS", "Ravi is on leave on 2026-12-10: Fever"),
                n(3, "ALL_STUDENTS,STAFF", "Holiday tomorrow.")));
        NotificationService service = new NotificationService(repo);
        assertThat(service.getAllNotifications(7L)).extracting("id").containsExactly(3L);
        assertThat(service.getNotificationsForStudentRole(99L, "Class 10", 7L)).extracting("id").containsExactly(3L);
    }
}
