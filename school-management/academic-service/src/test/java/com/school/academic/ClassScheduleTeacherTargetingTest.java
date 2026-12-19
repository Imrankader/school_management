package com.school.academic;

import com.school.academic.entity.ClassSchedule;
import com.school.academic.repository.ClassScheduleRepository;
import com.school.academic.service.ClassScheduleService;
import com.school.academic.service.NotificationServiceClient;
import com.school.common.module.UserDirectoryApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A session assigned to a teacher is shown to, and alerted to, that teacher only -- never to a colleague. */
public class ClassScheduleTeacherTargetingTest {

    private NotificationServiceClient notifications;
    private UserDirectoryApi directory;
    private ClassScheduleService service;

    @BeforeEach
    void setUp() {
        ClassScheduleRepository repo = Mockito.mock(ClassScheduleRepository.class);
        when(repo.save(any(ClassSchedule.class))).thenAnswer(inv -> inv.getArgument(0));
        notifications = Mockito.mock(NotificationServiceClient.class);
        directory = Mockito.mock(UserDirectoryApi.class);
        service = new ClassScheduleService(repo, notifications, directory);
    }

    private static ClassSchedule session(String teacherName) {
        ClassSchedule e = new ClassSchedule();
        e.setClassName("Class 10");
        e.setSection("A");
        e.setScheduleDate(LocalDate.of(2026, 12, 25));
        e.setBlock("A");
        e.setSubjectName("Maths");
        e.setTeacherName(teacherName);
        return e;
    }

    @Test
    void onlyTheAssignedTeacherIsAlerted() {
        when(directory.findStaffIdsByName(3L, "Rabiya")).thenReturn(List.of(11L));

        service.create(session("Rabiya"), 3L);

        verify(notifications).notifyClass(any(), anyString(), anyLong());
        verify(notifications).notifyStaffMember(Mockito.eq(11L), anyString(), Mockito.eq(3L));
        verify(notifications, Mockito.times(1)).notifyStaffMember(any(), anyString(), anyLong());
    }

    @Test
    void noTeacherAssignedMeansNoTeacherAlert() {
        service.create(session(null), 3L);
        service.create(session("  "), 3L);

        verify(notifications, never()).notifyStaffMember(any(), anyString(), anyLong());
    }

    @Test
    void aFailedDirectoryLookupNeverBlocksSavingTheSchedule() {
        when(directory.findStaffIdsByName(anyLong(), anyString())).thenThrow(new IllegalStateException("auth down"));

        ClassSchedule saved = service.create(session("Rabiya"), 3L);

        assertEquals("Maths", saved.getSubjectName());
        verify(notifications, never()).notifyStaffMember(any(), anyString(), anyLong());
    }

    @Test
    void aTeacherSeesOwnSessionsAndUnassignedOnesButNeverAColleaguesSession() {
        when(directory.findNameById(11L, 3L)).thenReturn("rabiya ");
        List<ClassSchedule> all = List.of(session("Rabiya"), session("Najima"), session(null));

        List<ClassSchedule> forRabiya = service.visibleToTeacher(all, 11L, 3L);

        assertEquals(2, forRabiya.size());
        assertEquals("Rabiya", forRabiya.get(0).getTeacherName());
        assertEquals(null, forRabiya.get(1).getTeacherName());
    }

    @Test
    void anUnknownTeacherSeesOnlyUnassignedSessions() {
        when(directory.findNameById(99L, 3L)).thenReturn(null);

        List<ClassSchedule> seen = service.visibleToTeacher(List.of(session("Rabiya"), session("Najima"), session(null)), 99L, 3L);

        assertEquals(1, seen.size());
        assertEquals(null, seen.get(0).getTeacherName());
    }
}
