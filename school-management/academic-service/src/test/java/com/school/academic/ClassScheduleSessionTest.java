package com.school.academic;

import com.school.academic.entity.ClassSchedule;
import com.school.academic.repository.ClassScheduleRepository;
import com.school.academic.service.ClassScheduleService;
import com.school.academic.service.NotificationServiceClient;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** A daily schedule entry can carry the session (time slot) it runs in; it is optional. */
public class ClassScheduleSessionTest {

    private ClassScheduleRepository repo;
    private ClassScheduleService service;

    private ClassSchedule entry(String sessionName) {
        ClassSchedule e = new ClassSchedule();
        e.setClassName("Class 1");
        e.setScheduleDate(LocalDate.of(2026, 11, 21));
        e.setBlock("A");
        e.setSubjectName("Maths");
        e.setSessionName(sessionName);
        return e;
    }

    private void setUp() {
        repo = Mockito.mock(ClassScheduleRepository.class);
        Mockito.when(repo.save(Mockito.any(ClassSchedule.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new ClassScheduleService(repo, Mockito.mock(NotificationServiceClient.class));
    }

    @Test
    void createKeepsTheSession() {
        setUp();
        ClassSchedule saved = service.create(entry("9 AM - 12 Noon"), 3L);

        assertEquals("9 AM - 12 Noon", saved.getSessionName());
        assertEquals(3L, saved.getSchoolId());
    }

    @Test
    void updateCopiesTheSessionIncludingClearingIt() {
        setUp();
        ClassSchedule existing = entry("Morning Session");
        existing.setSchoolId(3L);
        Mockito.when(repo.findByIdAndSchoolId(5L, 3L)).thenReturn(Optional.of(existing));

        ClassSchedule moved = service.update(5L, entry("4 PM - 7 PM"), 3L);
        assertEquals("4 PM - 7 PM", moved.getSessionName());

        ClassSchedule cleared = service.update(5L, entry(null), 3L);
        assertNull(cleared.getSessionName());
    }
}
