package com.school.student.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.school.common.exception.BadRequestException;
import com.school.common.module.StudentModuleApi;
import com.school.student.dto.StudentDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The student module's in-process API. Each method does what the matching StudentController endpoint does for an
 * internal call (no Authorization header), then converts the result to the same JSON-shaped Map/List the endpoint
 * would have serialised, so callers in other modules keep their existing mapping code unchanged.
 */
@Service
@RequiredArgsConstructor
public class StudentModuleApiImpl implements StudentModuleApi {

    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

    private final StudentService studentService;
    private final ObjectMapper objectMapper;

    @Override
    public List<String> distinctClasses(Long schoolId) {
        return studentService.getDistinctClasses(requireSchoolId(schoolId));
    }

    @Override
    public Map<String, List<Map<String, Object>>> activeStudentsGroupedByClass(Long schoolId) {
        Map<String, List<StudentDTO>> grouped = studentService.getActiveStudentsGroupedByClass(requireSchoolId(schoolId));
        Map<String, List<Map<String, Object>>> result = new LinkedHashMap<>();
        grouped.forEach((className, students) -> result.put(className, toMaps(students)));
        return result;
    }

    @Override
    public List<Map<String, Object>> activeStudentsByClass(String className, Long schoolId) {
        return toMaps(studentService.getActiveStudentsByClass(className, requireSchoolId(schoolId)));
    }

    @Override
    public List<Map<String, Object>> allStudents(Long schoolId) {
        // Same arguments the REST endpoint built from ?page=1&pageSize=10000 with no search / class / status filter.
        PageRequest firstPage = PageRequest.of(0, 10000, Sort.by("name").ascending());
        return toMaps(studentService.searchStudents(null, null, "All", firstPage, requireSchoolId(schoolId)).getContent());
    }

    @Override
    public Map<String, Object> studentById(Long studentId, Long schoolId) {
        return toMap(studentService.getStudentById(studentId, schoolId));
    }

    @Override
    public Map<String, Object> verifyParentCredentials(String phoneNumber, String password) {
        return toMap(studentService.verifyParentCredentials(phoneNumber, password));
    }

    private Long requireSchoolId(Long schoolId) {
        if (schoolId == null) {
            throw new BadRequestException("schoolId could not be resolved.");
        }
        return schoolId;
    }

    private Map<String, Object> toMap(Object value) {
        return objectMapper.convertValue(value, MAP);
    }

    private List<Map<String, Object>> toMaps(List<?> values) {
        return values.stream().map(this::toMap).toList();
    }
}
