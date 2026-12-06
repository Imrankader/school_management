package com.school.attendance.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.school.common.module.AttendanceModuleApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * The attendance module's in-process API. Each method does what the matching AttendanceController
 * endpoint does for an internal call (no Authorization header), then converts the result to the
 * same JSON-shaped Map/List the endpoint would have serialised, so callers in other modules keep
 * their existing mapping code unchanged.
 */
@Service
@RequiredArgsConstructor
public class AttendanceModuleApiImpl implements AttendanceModuleApi {

    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

    private final AttendanceService attendanceService;
    private final ObjectMapper objectMapper;

    @Override
    public List<Map<String, Object>> allLeaveRecords(Long schoolId) {
        return toMaps(attendanceService.getAllLeaveRecordsEnriched(schoolId));
    }

    @Override
    public List<Map<String, Object>> allTeacherLeave(Long schoolId) {
        return toMaps(attendanceService.getAllTeacherLeave(schoolId));
    }

    private Map<String, Object> toMap(Object value) {
        return objectMapper.convertValue(value, MAP);
    }

    private List<Map<String, Object>> toMaps(List<?> values) {
        return values.stream().map(this::toMap).toList();
    }
}
