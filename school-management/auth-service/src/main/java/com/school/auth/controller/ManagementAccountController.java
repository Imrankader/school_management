package com.school.auth.controller;

import com.school.auth.dto.CreateManagementAccountRequest;
import com.school.auth.dto.ManagementAccountDTO;
import com.school.auth.service.ManagementAccountService;
import com.school.common.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Super Admin endpoints for managing SCHOOL_MANAGEMENT accounts. All endpoints here are
 * SUPER_ADMIN only (PerimeterSecurityConfig). This is the first of a 4-task sequence
 * (Tasks 5-8): later tasks add sibling endpoints (list/status/edit/password-reset/permissions)
 * onto this same controller, nested under this base path.
 */
@RestController
@RequestMapping("/api/auth/management-accounts")
@RequiredArgsConstructor
public class ManagementAccountController {

    private final ManagementAccountService managementAccountService;

    @PostMapping
    public ResponseEntity<ApiResponse<ManagementAccountDTO>> create(@Valid @RequestBody CreateManagementAccountRequest request) {
        ManagementAccountDTO created = managementAccountService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Management account created", created));
    }
}
