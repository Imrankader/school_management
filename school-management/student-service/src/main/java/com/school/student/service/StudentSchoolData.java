package com.school.student.service;

import com.school.common.module.SchoolDataModule;
import com.school.common.module.SchoolDataRows;
import com.school.student.repository.StudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Students (and the parent logins, which live on the student record) for the school-wide
 * "back up, then clear all data" action. Password hashes and photos are never exported.
 */
@Component
@Order(10)
@RequiredArgsConstructor
public class StudentSchoolData implements SchoolDataModule {

    static final String STUDENTS = "Students";

    private final StudentRepository studentRepository;

    @Override
    public Map<String, Long> countSchoolData(Long schoolId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put(STUDENTS, studentRepository.countBySchoolId(schoolId));
        return counts;
    }

    @Override
    public Map<String, List<Map<String, Object>>> exportSchoolData(Long schoolId) {
        Map<String, List<Map<String, Object>>> data = new LinkedHashMap<>();
        data.put(STUDENTS, SchoolDataRows.toRows(studentRepository.findBySchoolId(schoolId), "passwordHash", "photo"));
        return data;
    }

    @Override
    @Transactional(transactionManager = "studentTransactionManager")
    public Map<String, Long> clearSchoolData(Long schoolId) {
        Map<String, Long> deleted = new LinkedHashMap<>();
        deleted.put(STUDENTS, studentRepository.deleteBySchoolId(schoolId));
        return deleted;
    }
}
