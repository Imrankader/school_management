package com.school.student;

import com.school.student.entity.Student;
import com.school.student.repository.StudentRepository;
import com.school.student.service.AcademicServiceClient;
import com.school.student.service.StudentService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Parent portal class birthdays: own class + section only, next 7 days, name and day/month only. */
public class ClassBirthdaysTest {

    private static Student s(long id, String name, String section, LocalDate dob) {
        return Student.builder().id(id).name(name).admissionNumber("A" + id).className("Class 3")
                .section(section).dateOfBirth(dob).isActive(true).schoolId(7L).build();
    }

    @Test
    void listsUpcomingBirthdaysInOwnClassAndSectionOnly() {
        StudentRepository repo = Mockito.mock(StudentRepository.class);
        StudentService service = new StudentService(repo, Mockito.mock(AcademicServiceClient.class));
        LocalDate today = LocalDate.of(2026, 12, 10);

        Student me = s(1, "Own Child", "A", LocalDate.of(2017, 12, 10));     // today
        Student soon = s(2, "Classmate Soon", "A", LocalDate.of(2017, 12, 15)); // in 5 days
        Student later = s(3, "Classmate Later", "A", LocalDate.of(2017, 12, 30)); // outside window
        Student other = s(4, "Other Section", "B", LocalDate.of(2017, 12, 11));  // other section
        Student noDob = s(5, "No Dob", "A", null);
        Mockito.when(repo.findByIdAndSchoolId(1L, 7L)).thenReturn(Optional.of(me));
        Mockito.when(repo.findByClassNameAndIsActiveTrueAndSchoolId("Class 3", 7L))
                .thenReturn(List.of(me, soon, later, other, noDob));

        List<Map<String, Object>> rows = service.getClassBirthdays(1L, 7L, today);

        assertEquals(2, rows.size());
        assertEquals("Own Child", rows.get(0).get("name"));
        assertEquals(0, rows.get(0).get("daysUntil"));
        assertTrue((Boolean) rows.get(0).get("self"));
        assertEquals("Classmate Soon", rows.get(1).get("name"));
        assertEquals(5, rows.get(1).get("daysUntil"));
        assertFalse((Boolean) rows.get(1).get("self"));
        assertFalse(rows.get(1).containsKey("dateOfBirth"), "the birth year must never be sent");
    }

    @Test
    void windowWrapsAcrossTheNewYear() {
        StudentRepository repo = Mockito.mock(StudentRepository.class);
        StudentService service = new StudentService(repo, Mockito.mock(AcademicServiceClient.class));
        Student me = s(1, "Own Child", "A", LocalDate.of(2017, 6, 1));
        Student jan = s(2, "New Year Kid", "A", LocalDate.of(2016, 1, 2));
        Mockito.when(repo.findByIdAndSchoolId(1L, 7L)).thenReturn(Optional.of(me));
        Mockito.when(repo.findByClassNameAndIsActiveTrueAndSchoolId("Class 3", 7L)).thenReturn(List.of(me, jan));

        List<Map<String, Object>> rows = service.getClassBirthdays(1L, 7L, LocalDate.of(2026, 12, 30));

        assertEquals(1, rows.size());
        assertEquals(3, rows.get(0).get("daysUntil"));
    }

    @Test
    void teacherListCoversTheWholeSchoolWithinSevenDays() {
        StudentRepository repo = Mockito.mock(StudentRepository.class);
        StudentService service = new StudentService(repo, Mockito.mock(AcademicServiceClient.class));
        Student a = s(1, "Today Kid", "A", LocalDate.of(2017, 12, 10));
        Student b = s(2, "Soon Kid", "B", LocalDate.of(2015, 12, 14));
        Student far = s(3, "Far Kid", "A", LocalDate.of(2015, 12, 31));
        Student noDob = s(4, "No Dob", "A", null);
        Mockito.when(repo.findByIsActiveTrueAndSchoolId(7L)).thenReturn(List.of(far, b, a, noDob));

        List<Map<String, Object>> rows = service.getSchoolBirthdays(7L, LocalDate.of(2026, 12, 10));

        assertEquals(2, rows.size());
        assertEquals("Today Kid", rows.get(0).get("name"));
        assertEquals("Class 3", rows.get(0).get("className"));
        assertEquals("Soon Kid", rows.get(1).get("name"));
        assertEquals(4, rows.get(1).get("daysUntil"));
        assertFalse(rows.get(1).containsKey("dateOfBirth"), "the birth year must never be sent");
    }
}
