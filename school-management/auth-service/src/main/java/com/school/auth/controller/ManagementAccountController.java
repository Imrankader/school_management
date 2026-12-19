package com.school.auth.controller;

import com.school.auth.dto.CreateManagementAccountRequest;
import com.school.auth.dto.ManagementAccountDTO;
import com.school.auth.dto.ManagementPermissionDTO;
import com.school.auth.dto.UpdateManagementAccountRequest;
import com.school.auth.service.ManagementAccountService;
import com.school.common.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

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

    @GetMapping
    public ResponseEntity<ApiResponse<List<ManagementAccountDTO>>> list(
            @RequestParam(value = "schoolId", required = false) Long schoolId) {
        return ResponseEntity.ok(ApiResponse.success(managementAccountService.list(schoolId)));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<ApiResponse<ManagementAccountDTO>> setStatus(
            @PathVariable("id") Long id, @RequestBody Map<String, String> body) {
        ManagementAccountDTO updated = managementAccountService.setStatus(id, body.get("status"));
        return ResponseEntity.ok(ApiResponse.success("Management account status updated", updated));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ManagementAccountDTO>> update(
            @PathVariable("id") Long id, @Valid @RequestBody UpdateManagementAccountRequest request) {
        ManagementAccountDTO updated = managementAccountService.update(id, request);
        return ResponseEntity.ok(ApiResponse.success("Management account updated", updated));
    }

    // Body: {"newPassword": "..."}
    @PutMapping("/{id}/password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @PathVariable("id") Long id, @RequestBody Map<String, String> body) {
        managementAccountService.resetPassword(id, body.get("newPassword"));
        return ResponseEntity.ok(ApiResponse.success("Password reset", null));
    }

    @GetMapping("/{id}/permissions")
    public ResponseEntity<ApiResponse<List<ManagementPermissionDTO>>> getPermissions(
            @PathVariable("id") Long id) {
        return ResponseEntity.ok(ApiResponse.success(managementAccountService.getPermissions(id)));
    }

    @PutMapping("/{id}/permissions")
    public ResponseEntity<ApiResponse<Void>> setPermissions(
            @PathVariable("id") Long id, @RequestBody List<ManagementPermissionDTO> permissions) {
        managementAccountService.setPermissions(id, permissions);
        return ResponseEntity.ok(ApiResponse.success("Permissions updated", null));
    }
}
