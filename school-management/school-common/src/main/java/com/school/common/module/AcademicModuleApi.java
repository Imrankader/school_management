package com.school.common.module;

/**
 * In-process API of the academic module, used by the student module instead of the old HTTP call to
 * academic-service. Implemented by the academic module.
 */
public interface AcademicModuleApi {

    /** DELETE /api/academic/marks/student/{studentId} without an Authorization header (unscoped internal clean-up). */
    void deleteMarksForStudent(Long studentId);
}
