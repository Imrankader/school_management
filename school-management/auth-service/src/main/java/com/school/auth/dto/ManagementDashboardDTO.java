package com.school.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Aggregate stats for the management portal's own dashboard, as returned by
 * {@code GET /api/management/dashboard}. Each field is {@code null} whenever its gating
 * permission (named per-field below) isn't granted to the calling account -- never a fabricated
 * zero or an empty collection standing in for "not allowed to see this".
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ManagementDashboardDTO {

    /** requires ManagementPermission.MGMT_STUDENTS */
    private Integer totalStudents;

    /** requires ManagementPermission.MGMT_STAFF */
    private Integer totalStaff;

    /** requires ManagementPermission.MGMT_ATTENDANCE */
    private Integer studentsOnLeaveToday;

    /** requires ManagementPermission.MGMT_ATTENDANCE */
    private Integer staffOnLeaveToday;

    /** requires ManagementPermission.MGMT_EXAMINATIONS; the nearest exam with examDate >= today,
     *  as the raw Map from AcademicModuleApi.allExams(...), or null if none qualifies or the
     *  permission isn't granted */
    private Map<String, Object> upcomingExam;

    /** not a single gate -- student entries require MGMT_STUDENTS, staff entries require
     *  MGMT_STAFF; null only when neither is granted, otherwise the (possibly empty) filtered list */
    private List<BirthdayDTO> upcomingBirthdays;
}
