package com.school.academic.service;

import com.school.common.module.AcademicModuleApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** The academic module's in-process API. */
@Service
@RequiredArgsConstructor
public class AcademicModuleApiImpl implements AcademicModuleApi {

    private final AcademicService academicService;

    @Override
    public void deleteMarksForStudent(Long studentId) {
        // The controller's no-Authorization-header branch: unscoped delete by student id.
        academicService.deleteMarksByStudent(studentId);
    }
}
