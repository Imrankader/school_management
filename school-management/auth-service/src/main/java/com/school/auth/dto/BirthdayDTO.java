package com.school.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One person (student or staff) with an upcoming birthday, as surfaced in
 * {@code ManagementDashboardDTO.upcomingBirthdays}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BirthdayDTO {
    private String name;
    private String kind;       // "STUDENT", "TEACHER", or "ADMIN"
    private Integer daysUntil; // 0 = today, 1 = tomorrow
}
