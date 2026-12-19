package com.school.auth.controller;

import com.school.auth.dto.CreateOwnerAccountRequest;
import com.school.auth.dto.OwnerAccountDTO;
import com.school.auth.service.OwnerAccountService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Super Admin endpoints for BUSINESS_OWNER accounts. SUPER_ADMIN only (PerimeterSecurityConfig). */
@RestController
@RequestMapping("/api/auth/owner-accounts")
@RequiredArgsConstructor
public class OwnerAccountController {

    private final OwnerAccountService ownerAccountService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<OwnerAccountDTO>>> list() {
        return ResponseEntity.ok(ApiResponse.success(ownerAccountService.list()));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<OwnerAccountDTO>> create(@Valid @RequestBody CreateOwnerAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Owner account created", ownerAccountService.create(request)));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<ApiResponse<OwnerAccountDTO>> setStatus(
            @PathVariable("id") Long id, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.success("Owner account status updated",
                ownerAccountService.setStatus(id, body.get("status"))));
    }

    // Body: {"newPassword": "..."}
    @PutMapping("/{id}/password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @PathVariable("id") Long id, @RequestBody Map<String, String> body) {
        ownerAccountService.resetPassword(id, body.get("newPassword"));
        return ResponseEntity.ok(ApiResponse.success("Password reset", null));
    }
}
