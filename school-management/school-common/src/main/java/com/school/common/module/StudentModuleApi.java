package com.school.common.module;

import java.util.List;
import java.util.Map;

/**
 * In-process API of the student module, used by the other modules instead of the old HTTP calls to
 * student-service. Implemented by the student module.
 *
 * Transitional contract: results are plain Maps/Lists in exactly the JSON shape the REST endpoint put inside
 * {@code ApiResponse.data}, so each caller keeps its own existing mapping code. Each method mirrors the
 * "internal call" branch of the matching controller endpoint (no Authorization header, schoolId supplied by
 * the caller) and throws where that endpoint answered with an error status.
 */
public interface StudentModuleApi {

    /** GET /api/students/classes */
    List<String> distinctClasses(Long schoolId);

    /** GET /api/students/active-by-class */
    Map<String, List<Map<String, Object>>> activeStudentsGroupedByClass(Long schoolId);

    /** GET /api/students/class/{className}/active */
    List<Map<String, Object>> activeStudentsByClass(String className, Long schoolId);

    /** GET /api/students?page=1&amp;pageSize=10000 (status All, sorted by name) -- the "data" list */
    List<Map<String, Object>> allStudents(Long schoolId);

    /** GET /api/students/{id} */
    Map<String, Object> studentById(Long studentId, Long schoolId);

    /** POST /api/students/verify-parent-credentials */
    Map<String, Object> verifyParentCredentials(String phoneNumber, String password);
}
