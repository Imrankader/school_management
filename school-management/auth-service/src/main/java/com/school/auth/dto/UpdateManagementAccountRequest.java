package com.school.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Super Admin edits a SCHOOL_MANAGEMENT account's name/email/designation. Works regardless of
 * the account's current status (Review Focus item 4) — no status check, unlike {@code setStatus}.
 * When designation is "Other", customDesignation carries the free-text title to use instead.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UpdateManagementAccountRequest {

    @NotBlank(message = "Name is required")
    private String name;

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be valid")
    private String email;

    @NotBlank(message = "Designation is required")
    private String designation;

    private String customDesignation;
}
