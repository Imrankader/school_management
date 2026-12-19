package com.school.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * A SCHOOL_MANAGEMENT account as shown to the Super Admin.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ManagementAccountDTO {
    private Long id;
    private String name;
    private String email;
    private Long schoolId;
    private String schoolName;
    private String designation;
    private String status;
    private LocalDateTime createdAt;
}
