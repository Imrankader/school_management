package com.school.common.module;

import java.util.List;
import java.util.Map;

/**
 * In-process API of the attendance module, used by other modules instead of an HTTP call to
 * attendance-service. Implemented by the attendance module.
 */
public interface AttendanceModuleApi {

    /** GET /api/attendance/leave, unscoped (internal call, caller supplies schoolId): every
     *  school leave record, enriched with student details. */
    List<Map<String, Object>> allLeaveRecords(Long schoolId);

    /** GET /api/attendance/teacher-leave, unscoped (internal call, caller supplies schoolId). */
    List<Map<String, Object>> allTeacherLeave(Long schoolId);
}
