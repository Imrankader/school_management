package com.school.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A single permission grant/denial for a SCHOOL_MANAGEMENT account, as shown to the Super Admin.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ManagementPermissionDTO {
    private String permissionKey;
    private boolean allowed;
}
