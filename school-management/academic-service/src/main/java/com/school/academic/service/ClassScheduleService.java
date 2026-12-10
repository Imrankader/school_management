package com.school.academic.service;

import com.school.academic.entity.ClassSchedule;
import com.school.academic.repository.ClassScheduleRepository;
import com.school.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ClassScheduleService {

    private final ClassScheduleRepository scheduleRepository;
    private final NotificationServiceClient notificationServiceClient;

    public List<ClassSchedule> getForClass(String className, String section, LocalDate date, Long schoolId) {
        if (className == null || className.isBlank()) {
            return date != null
                    ? scheduleRepository.findByScheduleDateAndSchoolIdOrderByClassNameAscBlockAsc(date, schoolId)
                    : scheduleRepository.findBySchoolIdOrderByScheduleDateDescClassNameAscBlockAsc(schoolId);
        }
        boolean hasSection = section != null && !section.isBlank();
        if (date != null) {
            return hasSection
                    ? scheduleRepository.findByClassNameAndSectionAndScheduleDateAndSchoolIdOrderByBlockAsc(className, section, date, schoolId)
                    : scheduleRepository.findByClassNameAndScheduleDateAndSchoolIdOrderByBlockAsc(className, date, schoolId);
        }
        return hasSection
                ? scheduleRepository.findByClassNameAndSectionAndSchoolIdOrderByScheduleDateDescBlockAsc(className, section, schoolId)
                : scheduleRepository.findByClassNameAndSchoolIdOrderByScheduleDateDescBlockAsc(className, schoolId);
    }

    /** Class names this school has already scheduled — keeps manually-typed classes in the dropdown. */
    public List<String> getScheduledClassNames(Long schoolId) {
        return scheduleRepository.findDistinctClassNamesBySchoolId(schoolId);
    }

    public ClassSchedule create(ClassSchedule entry, Long schoolId) {
        com.school.academic.service.AcademicService.requireSchoolId(schoolId);
        entry.setSchoolId(schoolId);
        ClassSchedule saved = scheduleRepository.save(entry);
        String msg = describe(saved, "scheduled") + ".";
        notificationServiceClient.notifyClass(saved.getClassName(), "[Schedule] " + msg, schoolId);
        if (saved.getTeacherName() != null && !saved.getTeacherName().isBlank()) {
            notificationServiceClient.notifyStaff("[Schedule] " + msg, schoolId);
        }
        return saved;
    }

    public ClassSchedule update(Long id, ClassSchedule updated, Long schoolId) {
        ClassSchedule existing = scheduleRepository.findByIdAndSchoolId(id, schoolId)
                .orElseThrow(() -> new ResourceNotFoundException("ClassSchedule", "id", id));
        existing.setClassName(updated.getClassName());
        existing.setSection(updated.getSection());
        existing.setScheduleDate(updated.getScheduleDate());
        existing.setBlock(updated.getBlock());
        existing.setSessionName(updated.getSessionName());
        existing.setSubjectName(updated.getSubjectName());
        existing.setTeacherName(updated.getTeacherName());
        ClassSchedule saved = scheduleRepository.save(existing);
        String msg = describe(saved, "updated") + ".";
        notificationServiceClient.notifyClass(saved.getClassName(), "[Schedule] " + msg, schoolId);
        if (saved.getTeacherName() != null && !saved.getTeacherName().isBlank()) {
            notificationServiceClient.notifyStaff("[Schedule] " + msg, schoolId);
        }
        return saved;
    }

    public void delete(Long id, Long schoolId) {
        ClassSchedule existing = scheduleRepository.findByIdAndSchoolId(id, schoolId)
                .orElseThrow(() -> new ResourceNotFoundException("ClassSchedule", "id", id));
        scheduleRepository.deleteById(id);
        String msg = describe(existing, "cancelled") + ".";
        notificationServiceClient.notifyClass(existing.getClassName(), "[Schedule] " + msg, schoolId);
        if (existing.getTeacherName() != null && !existing.getTeacherName().isBlank()) {
            notificationServiceClient.notifyStaff("[Schedule] " + msg, schoolId);
        }
    }

    /** "Maths scheduled for Class 10 (A) on 2026-11-27 (Morning Session, A Block)" */
    private String describe(ClassSchedule e, String verb) {
        StringBuilder sb = new StringBuilder();
        sb.append(e.getSubjectName() != null ? e.getSubjectName() : "Class")
                .append(' ').append(verb)
                .append(" for ").append(e.getClassName());
        if (e.getSection() != null && !e.getSection().isBlank()) {
            sb.append(" (").append(e.getSection()).append(')');
        }
        if (e.getScheduleDate() != null) {
            sb.append(" on ").append(e.getScheduleDate());
        }
        java.util.List<String> extras = new java.util.ArrayList<>();
        if (e.getSessionName() != null && !e.getSessionName().isBlank()) extras.add(e.getSessionName());
        if (e.getBlock() != null && !e.getBlock().isBlank()) extras.add(e.getBlock() + " Block");
        if (!extras.isEmpty()) {
            sb.append(" (").append(String.join(", ", extras)).append(')');
        }
        return sb.toString();
    }
}
