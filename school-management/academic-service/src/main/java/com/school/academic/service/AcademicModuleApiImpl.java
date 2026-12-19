package com.school.academic.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.school.common.module.AcademicModuleApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/** The academic module's in-process API. */
@Service
@RequiredArgsConstructor
public class AcademicModuleApiImpl implements AcademicModuleApi {

    private final AcademicService academicService;
    private final ObjectMapper objectMapper;

    @Override
    public void deleteMarksForStudent(Long studentId) {
        // The controller's no-Authorization-header branch: unscoped delete by student id.
        academicService.deleteMarksByStudent(studentId);
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> allExams(Long schoolId) {
        return academicService.getAllExams(schoolId).stream()
                .map(exam -> (Map<String, Object>) objectMapper.convertValue(exam, new TypeReference<Map<String, Object>>(){}))
                .toList();
    }
}
