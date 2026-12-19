package com.school.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * The logged-in SCHOOL_MANAGEMENT account's own profile plus its effective permissions, as
 * returned by {@code GET /api/management/me}. {@code permissions} always has exactly the 17
 * keys from {@code ManagementPermission} (Task 3), {@code true}/{@code false} each -- never a
 * partial map (Review Focus item 3).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ManagementProfileDTO {
    private String name;
    private String designation;
    private Long schoolId;
    private String schoolName;
    private Map<String, Boolean> permissions;
}
