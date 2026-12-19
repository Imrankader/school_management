package com.school.auth.controller;

import com.school.auth.dto.AuditLogDTO;
import com.school.auth.dto.AuthResponse;
import com.school.auth.dto.LoginRequest;
import com.school.auth.dto.RegisterRequest;
import com.school.auth.dto.UserSummaryDTO;
import com.school.auth.service.UserService;
import com.school.common.dto.ApiResponse;
import com.school.common.enums.Role;
import com.school.common.exception.BadRequestException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller exposing authentication endpoints.
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final ApplicationEventPublisher events;

    /**
     * POST /api/auth/register — Create a user.
     * Public callers may only create PARENT accounts, and those are never linked to a student here
     * (an administrator links them). An authenticated ADMIN may create any role.
     */
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthResponse>> register(@Valid @RequestBody RegisterRequest request) {
        if (!isAdminCaller()) {
            if (request.getRole() != Role.PARENT) {
                throw new BadRequestException("Only PARENT accounts can be self-registered. An administrator must create other accounts.");
            }
            request.setStudentId(null);
        }
        AuthResponse authResponse = userService.register(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("User registered successfully", authResponse));
    }

    /**
     * POST /api/auth/login — Authenticate user and return JWT.
     */
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse authResponse = userService.login(request);
        publishLogin(authResponse);
        return ResponseEntity.ok(ApiResponse.success("Login successful", authResponse));
    }

    /**
     * POST /api/auth/parent-login — Authenticate parent via phone number + password.
     */
    @PostMapping("/parent-login")
    public ResponseEntity<ApiResponse<AuthResponse>> parentLogin(@Valid @RequestBody com.school.auth.dto.ParentLoginRequest request) {
        AuthResponse authResponse = userService.parentLogin(request);
        publishLogin(authResponse);
        return ResponseEntity.ok(ApiResponse.success("Login successful", authResponse));
    }

    /**
     * GET /api/auth/parents — Fetch all users with role PARENT (for Admin dropdown).
     */
    @GetMapping("/parents")
    public ResponseEntity<ApiResponse<List<UserSummaryDTO>>> getParents() {
        List<UserSummaryDTO> parents = userService.getUsersByRole("PARENT");
        return ResponseEntity.ok(ApiResponse.success(parents));
    }

    /**
     * POST /api/auth/parents — Admin creates a parent account linked to a student.
     * Request body: { name, email, password, studentId }
     * Returns 409 Conflict if email already exists.
     * Returns 400 Bad Request if studentId is missing.
     */
    @PostMapping("/parents")
    public ResponseEntity<ApiResponse<AuthResponse>> createParent(@Valid @RequestBody RegisterRequest request) {
        AuthResponse authResponse = userService.createParent(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Parent account created and linked to student", authResponse));
    }

    /**
     * GET /api/auth/staff — Every Admin and Teacher account. ADMIN only (enforced by SecurityConfig).
     */
    @GetMapping("/staff")
    public ResponseEntity<ApiResponse<List<UserSummaryDTO>>> getStaff() {
        return ResponseEntity.ok(ApiResponse.success(userService.getStaffUsers()));
    }

    /**
     * PUT /api/auth/users/{id}/password — Admin resets any user's password (staff or a parent
     * account created via POST /api/auth/parents). ADMIN only (enforced by SecurityConfig).
     * Request body: { newPassword }
     */
    @PutMapping("/users/{id}/password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @PathVariable("id") Long id,
            @RequestBody java.util.Map<String, String> body) {
        userService.resetPassword(id, body.get("newPassword"));
        return ResponseEntity.ok(ApiResponse.success("Password updated", null));
    }

    /**
     * GET /api/auth/staff-birthdays — upcoming (next 7 days) teacher/admin birthdays of the caller's school,
     * name + role + day/month only. ADMIN and TEACHER (enforced by the perimeter security config); the teacher
     * portal shows it when the Birthdays module is on.
     */
    @GetMapping("/staff-birthdays")
    public ResponseEntity<ApiResponse<List<java.util.Map<String, Object>>>> getStaffBirthdays() {
        return ResponseEntity.ok(ApiResponse.success(userService.getStaffBirthdays()));
    }

    /**
     * PUT /api/auth/staff/{id}/date-of-birth — Admin sets or clears a Teacher/Admin's date of birth.
     * ADMIN only (enforced by SecurityConfig). Request body: { dateOfBirth: "yyyy-MM-dd" } (blank clears it).
     */
    @PutMapping("/staff/{id}/date-of-birth")
    public ResponseEntity<ApiResponse<Void>> updateStaffDateOfBirth(
            @PathVariable("id") Long id,
            @RequestBody java.util.Map<String, String> body) {
        String raw = body.get("dateOfBirth");
        java.time.LocalDate dob;
        try {
            dob = raw == null || raw.isBlank() ? null : java.time.LocalDate.parse(raw.trim());
        } catch (java.time.format.DateTimeParseException e) {
            throw new BadRequestException("Please enter a valid date of birth.");
        }
        userService.updateStaffDateOfBirth(id, dob);
        return ResponseEntity.ok(ApiResponse.success("Date of birth updated", null));
    }

    /**
     * PUT /api/auth/staff/{id}/class — Admin assigns or changes a Teacher's homeroom
     * class/section. ADMIN only (enforced by SecurityConfig). Either field may be omitted/blank
     * to clear it. The teacher must log in again for the change to take effect.
     * Request body: { assignedClass, assignedSection }
     */
    @PutMapping("/staff/{id}/class")
    public ResponseEntity<ApiResponse<Void>> updateAssignedClass(
            @PathVariable("id") Long id,
            @RequestBody java.util.Map<String, String> body) {
        userService.updateAssignedClass(id, body.get("assignedClass"), body.get("assignedSection"));
        return ResponseEntity.ok(ApiResponse.success("Assigned class updated", null));
    }

    /**
     * DELETE /api/auth/staff/{id} — Admin deletes a Teacher or Admin account. ADMIN only
     * (enforced by SecurityConfig). Refuses to delete your own account or the last admin.
     */
    @DeleteMapping("/staff/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteStaff(@PathVariable("id") Long id) {
        userService.deleteStaff(id);
        return ResponseEntity.ok(ApiResponse.success("Staff account deleted", null));
    }

    /**
     * GET /api/auth/audit-log — Recent account-management actions (staff created/deleted,
     * password resets), newest first. ADMIN only (enforced by SecurityConfig).
     */
    @GetMapping("/audit-log")
    public ResponseEntity<ApiResponse<List<AuditLogDTO>>> getAuditLog() {
        return ResponseEntity.ok(ApiResponse.success(userService.getRecentAuditLog()));
    }

    /** Tells the usage counter about a school login. Counting must never break a login. */
    private void publishLogin(AuthResponse response) {
        try {
            if (response.getSchoolId() != null) {
                events.publishEvent(new com.school.common.module.LoginEvent(response.getUserId(), response.getSchoolId()));
            }
        } catch (RuntimeException ignored) {
            // best effort
        }
    }

    private boolean isAdminCaller() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.getAuthorities().stream()
                        .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
