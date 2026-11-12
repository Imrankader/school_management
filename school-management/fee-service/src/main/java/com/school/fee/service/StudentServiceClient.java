package com.school.fee.service;

import com.school.common.module.StudentModuleApi;
import com.school.fee.dto.StudentInfoDTO;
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

    public List<String> getDistinctClasses(Long schoolId) {
        try {
            return studentModule.distinctClasses(schoolId);
        } catch (Exception e) {
            log.error("Failed to fetch classes: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    public Map<String, List<StudentInfoDTO>> getActiveStudentsGroupedByClass(Long schoolId) {
        try {
            Map<String, List<StudentInfoDTO>> result = new LinkedHashMap<>();
            for (Map.Entry<String, List<Map<String, Object>>> entry : studentModule.activeStudentsGroupedByClass(schoolId).entrySet()) {
                result.put(entry.getKey(), mapToStudentInfoList(entry.getValue()));
            }
            return result;
        } catch (Exception e) {
            log.error("Failed to fetch grouped active students: {}", e.getMessage());
            return Collections.emptyMap();
        }
    }

    public List<StudentInfoDTO> getActiveStudentsByClass(String className, Long schoolId) {
        try {
            return mapToStudentInfoList(studentModule.activeStudentsByClass(className, schoolId));
        } catch (Exception e) {
            log.error("Failed to fetch active students for {}: {}", className, e.getMessage());
            return Collections.emptyList();
        }
    }

    public List<StudentInfoDTO> getAllStudents(Long schoolId) {
        try {
            return mapToStudentInfoList(studentModule.allStudents(schoolId));
        } catch (Exception e) {
            log.error("Failed to fetch all students: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private List<StudentInfoDTO> mapToStudentInfoList(List<Map<String, Object>> list) {
        List<StudentInfoDTO> result = new ArrayList<>();
        for (Map<String, Object> item : list) {
            Long id = null;
            if (item.get("id") != null) {
                id = Long.valueOf(item.get("id").toString());
            }
            Boolean isActive = Boolean.TRUE;
            if (item.get("isActive") != null) {
                isActive = Boolean.valueOf(item.get("isActive").toString());
            }
            result.add(StudentInfoDTO.builder()
                    .id(id)
                    .admissionNumber((String) item.get("admissionNumber"))
                    .name((String) item.get("name"))
                    .className((String) item.get("className"))
                    .section((String) item.get("section"))
                    .isActive(isActive)
                    .build());
        }
        return result;
    }
}
