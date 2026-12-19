package com.school.student.service;

import com.school.common.module.AcademicModuleApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Best-effort client used to clean up a deleted student's records in other
 * modules that cache student-specific data locally (e.g. marks). A failure
 * here must never block the student deletion itself.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AcademicServiceClient {

    private final AcademicModuleApi academicModule;

    public void deleteMarksForStudent(Long studentId) {
        try {
            academicModule.deleteMarksForStudent(studentId);
        } catch (Exception e) {
            log.warn("Failed to delete marks for deleted student id {}: {}", studentId, e.getMessage());
        }
    }
}
