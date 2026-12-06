package com.school.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Super Admin creates a SCHOOL_MANAGEMENT account (Owner/Director/etc.) for a school.
 * When designation is "Other", customDesignation carries the free-text title to use instead.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateManagementAccountRequest {

    @NotBlank(message = "Name is required")
    private String name;

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be valid")
    private String email;

    @NotBlank(message = "Password is required")
    private String password;

    @NotNull(message = "School is required")
    private Long schoolId;

    @NotBlank(message = "Designation is required")
    private String designation;

    private String customDesignation;
}
