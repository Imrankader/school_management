package com.school.attendance.service;

import com.school.attendance.dto.StudentInfoDTO;
import com.school.common.module.StudentModuleApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Reads student data from the student module. This used to be an HTTP client of student-service; it now calls the
 * student module in-process but keeps the same public methods, the same mapping and the same
 * "log and return empty" fallbacks.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StudentServiceClient {

    private final StudentModuleApi studentModule;

    public List<StudentInfoDTO> getAllStudents(Long schoolId) {
        try {
            List<StudentInfoDTO> result = new ArrayList<>();
            for (Map<String, Object> item : studentModule.allStudents(schoolId)) {
                StudentInfoDTO dto = mapToStudentInfo(item);
                if (dto != null) result.add(dto);
            }
            return result;
        } catch (Exception e) {
            log.error("Failed to fetch all students: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    public StudentInfoDTO getStudentById(Long id, Long schoolId) {
        if (id == null) return null;
        try {
            return mapToStudentInfo(studentModule.studentById(id, schoolId));
        } catch (Exception e) {
            log.error("Failed to fetch student by id {}: {}", id, e.getMessage());
            return null;
        }
    }

    private StudentInfoDTO mapToStudentInfo(Map<String, Object> item) {
        if (item == null) return null;
        Long id = null;
        if (item.get("id") != null) {
            id = Long.valueOf(item.get("id").toString());
        }
        return StudentInfoDTO.builder()
                .id(id)
                .admissionNumber((String) item.get("admissionNumber"))
                .name((String) item.get("name"))
                .className((String) item.get("className"))
                .section((String) item.get("section"))
                .build();
    }
}
